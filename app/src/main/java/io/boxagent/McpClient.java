package io.boxagent;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Streamable HTTP, with JSON responses or SSE carrying a JSON-RPC result. */
final class McpClient {
 private final Vault vault;
 McpClient(Vault v){vault=v;}
 synchronized void save(JSONObject b)throws Exception{
  String url=b.getString("url").trim();Agent.endpoint(url);
  synchronized(vault){JSONObject config=vault.load();config.put("$remote",BoxApi.obj("url",url).put("bearer",b.optString("bearer")));vault.save(config);}
 }
 private static final class Session {
  final String url,token;String id;int serial;
  Session(JSONObject c)throws JSONException{url=c.getString("url");token=c.optString("bearer");}
  JSONObject send(String method,JSONObject params,boolean notify)throws Exception{
   JSONObject body=BoxApi.obj("jsonrpc","2.0").put("method",method).put("params",params);int req=++serial;if(!notify)body.put("id",req);
   HttpsURLConnection conn=(HttpsURLConnection)new URL(url).openConnection();
   try{conn.setConnectTimeout(6000);conn.setReadTimeout(9000);conn.setInstanceFollowRedirects(false);conn.setDoOutput(true);conn.setRequestMethod("POST");
    conn.setRequestProperty("Content-Type","application/json");conn.setRequestProperty("Accept","application/json, text/event-stream");
    if(!token.isEmpty())conn.setRequestProperty("Authorization","Bearer "+token);if(id!=null)conn.setRequestProperty("Mcp-Session-Id",id);
    try(OutputStream out=conn.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
    int code=conn.getResponseCode();if(code<200||code>=300)throw new LanHttp.Failure(502,"远端 MCP 返回 HTTP "+code);
    String issued=conn.getHeaderField("Mcp-Session-Id");if(issued!=null)id=issued;if(notify)return new JSONObject();
    JSONObject rpc;
    if(conn.getContentType()!=null&&conn.getContentType().startsWith("text/event-stream")){
     try(BufferedReader r=new BufferedReader(new InputStreamReader(conn.getInputStream(),StandardCharsets.UTF_8))){
      StringBuilder data=new StringBuilder();int size=0;long end=System.nanoTime()+12000000000L;StringBuilder line=new StringBuilder();int ch;rpc=null;
      while((ch=r.read())!=-1){if(++size>524288||System.nanoTime()>end)throw new IOException("MCP 响应超限");if(ch=='\r')continue;if(ch!='\n'){line.append((char)ch);continue;}
       String s=line.toString();line.setLength(0);if(s.startsWith("data:"))data.append(s.substring(5).trim()).append('\n');
       if(s.isEmpty()&&data.length()>0){JSONObject event=new JSONObject(data.toString());data.setLength(0);if(event.optInt("id",-1)==req){rpc=event;break;}}
      }if(rpc==null)throw new IOException("MCP 响应中断");
     }
    }else rpc=new JSONObject(new String(BoxApi.limited(conn.getInputStream(),524288),StandardCharsets.UTF_8));
    if(rpc.optInt("id",-1)!=req||rpc.has("error"))throw new LanHttp.Failure(502,"远端 MCP 拒绝请求或响应标识错误");
    return rpc.getJSONObject("result");
   }finally{conn.disconnect();}
  }
  void finish(){if(id==null)return;HttpsURLConnection conn=null;try{
   conn=(HttpsURLConnection)new URL(url).openConnection();conn.setRequestMethod("DELETE");conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(2000);conn.setReadTimeout(2000);conn.setRequestProperty("Mcp-Session-Id",id);if(!token.isEmpty())conn.setRequestProperty("Authorization","Bearer "+token);conn.getResponseCode();
  }catch(Exception ignored){}finally{if(conn!=null)conn.disconnect();}}
 }
 Object invoke(JSONObject b,boolean call)throws Exception{
  JSONObject config=vault.load().optJSONObject("$remote");if(config==null)throw new LanHttp.Failure(400,"请先配置远端 MCP");
  Session s=new Session(config);try{
   JSONObject hello=s.send("initialize",BoxApi.obj("protocolVersion","2025-03-26").put("capabilities",new JSONObject()).put("clientInfo",BoxApi.obj("name","BoxAgent").put("version","0.1.0")),false);
   if(!"2025-03-26".equals(hello.optString("protocolVersion")))throw new LanHttp.Failure(502,"远端 MCP 协议版本不兼容");
   s.send("notifications/initialized",new JSONObject(),true);
   if(call){if(!b.optBoolean("confirm"))throw new LanHttp.Failure(409,"调用外部工具前需要确认");
    return s.send("tools/call",BoxApi.obj("name",b.getString("name")).put("arguments",b.getJSONObject("arguments")),false);}
   JSONArray tools=new JSONArray();JSONObject page=new JSONObject();for(int i=0;i<8;i++){JSONObject result=s.send("tools/list",page,false);JSONArray items=result.getJSONArray("tools");
    for(int j=0;j<items.length();j++){if(tools.length()>=256)throw new LanHttp.Failure(413,"工具列表超限");tools.put(items.getJSONObject(j));}
    String cursor=result.optString("nextCursor","");if(cursor.isEmpty())return tools;page=BoxApi.obj("cursor",cursor);}
   throw new LanHttp.Failure(413,"工具分页超限");
  }finally{s.finish();}
 }
}
