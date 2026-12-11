package io.boxagent;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
final class ChatStream {
 interface Progress{void update(String text);}
 static JSONObject read(InputStream in,Progress progress)throws Exception{
  StringBuilder text=new StringBuilder(),line=new StringBuilder();
  TreeMap<Integer,JSONObject> calls=new TreeMap<>();JSONObject usage=null;boolean finished=false;
  long last=0;int size=0,ch;
  try(Reader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.UTF_8))){
   while((ch=r.read())!=-1){if(++size>1048576)throw new IOException("模型输出过大");if(ch=='\r')continue;if(ch!='\n'){line.append((char)ch);continue;}
    String s=line.toString();line.setLength(0);if(!s.startsWith("data:"))continue;s=s.substring(5).trim();if(s.equals("[DONE]")){finished=true;break;}if(s.isEmpty())continue;
    JSONObject part=new JSONObject(s);if(part.has("usage")&&!part.isNull("usage"))usage=part.getJSONObject("usage");
    JSONArray choices=part.optJSONArray("choices");if(choices==null||choices.length()==0)continue;JSONObject choice=choices.getJSONObject(0),d=choice.optJSONObject("delta");
    if(!choice.isNull("finish_reason"))finished=true;if(d==null)continue;if(!d.isNull("content"))text.append(d.optString("content"));
    JSONArray chunks=d.optJSONArray("tool_calls");if(chunks!=null)for(int i=0;i<chunks.length();i++){
     JSONObject piece=chunks.getJSONObject(i);int index=piece.getInt("index");if(index<0||index>3)throw new IOException("工具数量超限");
     JSONObject call=calls.get(index);if(call==null){call=BoxApi.obj("id","").put("type","function").put("function",BoxApi.obj("name","").put("arguments",""));calls.put(index,call);}
     if(!piece.isNull("id"))call.put("id",piece.getString("id"));JSONObject f=piece.optJSONObject("function"),full=call.getJSONObject("function");
     if(f!=null)for(String k:new String[]{"name","arguments"})if(!f.isNull(k))full.put(k,full.getString(k)+f.getString(k));
    }
    long now=System.nanoTime();if(text.length()>0&&now-last>800000000){progress.update(text.toString());last=now;}
   }
  }if(!finished)throw new IOException("模型流意外中断");
  JSONObject message=BoxApi.obj("role","assistant").put("content",text.toString());if(!calls.isEmpty())message.put("tool_calls",new JSONArray(calls.values()));
  JSONObject out=BoxApi.obj("choices",new JSONArray().put(BoxApi.obj("message",message)));if(usage!=null)out.put("usage",usage);return out;
 }
}
