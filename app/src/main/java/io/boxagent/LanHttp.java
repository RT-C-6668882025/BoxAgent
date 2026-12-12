package io.boxagent;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.*;
import org.json.*;
final class LanHttp implements AutoCloseable {
 static final int PORT=8765, MAX_BODY=3*1024*1024;
 static class Failure extends Exception{final int code;Failure(int c,String s){super(s);code=c;}}
 static class Reply{
  int status=200;String mime="application/json; charset=utf-8",cookie;byte[] bytes;
  Reply(Object o){bytes=o.toString().getBytes(StandardCharsets.UTF_8);}
 }
 interface Handler {Reply run(String method,String path,Map<String,String> headers,byte[] body)throws Exception;}
 volatile String diagnostic="";
 private final boolean remote;
 private final SSLServerSocket server; private final Handler handler;private final String host;
 private final Set<Socket> clients=Collections.synchronizedSet(new HashSet<>());
 private final ThreadPoolExecutor pool=new ThreadPoolExecutor(6,6,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8));
 LanHttp(SSLContext ssl,InetAddress ip,Handler h)throws Exception{
  remote=RemoteAddress.matches(ip);handler=h;host=ip.getHostAddress()+":"+PORT;server=(SSLServerSocket)ssl.getServerSocketFactory().createServerSocket();
  server.setReuseAddress(true);server.setEnabledProtocols(new String[]{"TLSv1.2"});server.bind(new InetSocketAddress(ip,PORT),12);
  new Thread(this::accept,"box-listen").start();
 }
 static boolean privateIp(InetAddress a){return a instanceof Inet4Address&&(a.isSiteLocalAddress()||a.isLinkLocalAddress());}
 private void accept(){while(!server.isClosed())try{
   Socket s=server.accept();if(!(remote ? RemoteAddress.matches(s.getInetAddress()) : privateIp(s.getInetAddress()))){s.close();continue;}
   clients.add(s);if(server.isClosed()){drop(s);break;}s.setSoTimeout(10000);
   try{pool.execute(()->serve(s));}catch(RejectedExecutionException e){drop(s);}
  }catch(IOException e){if(!server.isClosed())close();}}
 private void drop(Socket s){clients.remove(s);try{s.close();}catch(IOException ignored){}}
 private void serve(Socket s){
  String stage="TLS 握手";
  try{((SSLSocket)s).setUseClientMode(false);((SSLSocket)s).startHandshake();stage="读取浏览器请求";InputStream in=new BufferedInputStream(s.getInputStream());Reply reply;
   try{
    String[] first=line(in).split(" ",-1);
    if(first.length!=3||!first[2].equals("HTTP/1.1")||!first[1].startsWith("/"))throw new Failure(400,"请求格式错误");
    Map<String,String> headers=new HashMap<>();int length=0;
    while(true){String l=line(in);if(l.isEmpty())break;length+=l.length();int k=l.indexOf(':');
     if(k<=0||headers.size()>=48||length>16384)throw new Failure(400,"请求头过大");
     String name=l.substring(0,k).toLowerCase(Locale.US);if(headers.put(name,l.substring(k+1).trim())!=null)throw new Failure(400,"重复请求头");
    }
    if(!host.equals(headers.get("host"))||headers.containsKey("origin")&&!headers.get("origin").equals("https://"+host))throw new Failure(403,"来源不匹配");
    if(headers.containsKey("transfer-encoding"))throw new Failure(400,"需要 Content-Length");
    long count=Long.parseLong(headers.getOrDefault("content-length","0"));if(count<0||count>MAX_BODY)throw new Failure(413,"请求过大");
    if(first[0].equals("POST")&&!"application/json".equalsIgnoreCase(headers.getOrDefault("content-type","").split(";")[0].trim()))throw new Failure(415,"需要 JSON");
    byte[] body=new byte[(int)count];new DataInputStream(in).readFully(body);
    reply=handler.run(first[0],first[1],headers,body);
   }catch(Failure e){reply=error(e.code,e.getMessage());}catch(JSONException|IllegalArgumentException e){reply=error(400,"参数格式错误");}
   catch(Exception e){reply=error(500,"执行失败 · "+e.getClass().getSimpleName());}
   OutputStream out=s.getOutputStream();
   String header="HTTP/1.1 "+reply.status+" "+(reply.status<300?"OK":"Error")+"\r\nContent-Length: "+reply.bytes.length+"\r\nContent-Type: "+reply.mime+"\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nContent-Security-Policy: default-src 'self'; script-src 'self'; style-src 'self'; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'none'\r\n"+(reply.cookie==null?"":"Set-Cookie: "+reply.cookie+"\r\n")+"\r\n";
   out.write(header.getBytes(StandardCharsets.US_ASCII));out.write(reply.bytes);out.flush();
  }catch(Exception e){String detail=String.valueOf(e.getMessage()).replaceAll("[\\r\\n]"," ");diagnostic=stage+" · "+e.getClass().getSimpleName()+" "+detail.substring(0,Math.min(110,detail.length()));}finally{drop(s);}
 }
 static Reply error(int c,String message)throws JSONException{Reply r=new Reply(new JSONObject().put("error",message));r.status=c;return r;}
 static String line(InputStream in)throws Exception{
  ByteArrayOutputStream b=new ByteArrayOutputStream();for(int i=0;i<4096;i++){int c=in.read();if(c<0)throw new EOFException();
   if(c=='\r'){if(in.read()!='\n')throw new Failure(400,"请求格式错误");return b.toString("US-ASCII");}
   if(c<32||c>126)throw new Failure(400,"请求格式错误");b.write(c);}
  throw new Failure(400,"单行过长");
 }
 public void close(){try{server.close();}catch(IOException ignored){}pool.shutdownNow();synchronized(clients){for(Socket s:clients)try{s.close();}catch(IOException ignored){}}}
}
