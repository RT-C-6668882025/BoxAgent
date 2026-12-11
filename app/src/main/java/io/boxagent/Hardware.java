package io.boxagent;
import android.content.*;
import android.media.AudioManager;
import android.content.pm.PackageManager;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;

final class Hardware {
 private final Context context;private final Vault vault;
 Hardware(Context c,Vault v){context=c;vault=v;}
 JSONObject tv()throws Exception{
  AudioManager am=context.getSystemService(AudioManager.class);
  return BoxApi.obj("hdmiCecFeature",context.getPackageManager().hasSystemFeature("android.hardware.hdmi.cec")).put("hdmiCecPermission",context.checkSelfPermission("android.permission.HDMI_CEC")==PackageManager.PERMISSION_GRANTED).put("localMediaVolume",am.getStreamVolume(AudioManager.STREAM_MUSIC)).put("localMediaMax",am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).put("fixedVolume",am.isVolumeFixed());
 }
 JSONObject volume(JSONObject b)throws Exception{
  AudioManager am=context.getSystemService(AudioManager.class);int level=b.getInt("level");
  if(am.isVolumeFixed()||level<0||level>am.getStreamMaxVolume(AudioManager.STREAM_MUSIC))throw new LanHttp.Failure(409,"盒子不允许调到该音量");
  am.setStreamVolume(AudioManager.STREAM_MUSIC,level,0);return tv();
 }
 JSONArray discover()throws Exception{
  String probe="M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: urn:schemas-upnp-org:device:MediaRenderer:1\r\n\r\n";
  byte[] bytes=probe.getBytes(StandardCharsets.US_ASCII);Map<String,JSONObject> found=new LinkedHashMap<>();
  InetAddress local=InetAddress.getByName(new URL(RuntimeService.address).getHost());
  try(MulticastSocket s=new MulticastSocket(new InetSocketAddress(local,0))){s.setNetworkInterface(NetworkInterface.getByInetAddress(local));s.setTimeToLive(1);s.setSoTimeout(400);
   s.send(new DatagramPacket(bytes,bytes.length,InetAddress.getByName("239.255.255.250"),1900));long end=System.nanoTime()+2400000000L;
   byte[] packet=new byte[4096];while(System.nanoTime()<end&&found.size()<48){DatagramPacket p=new DatagramPacket(packet,packet.length);try{s.receive(p);}catch(SocketTimeoutException timeout){continue;}
    if(!LanHttp.privateIp(p.getAddress()))continue;String reply=new String(packet,0,p.getLength(),StandardCharsets.ISO_8859_1);if(!reply.startsWith("HTTP/1.1 200"))continue;
    JSONObject row=BoxApi.obj("address",p.getAddress().getHostAddress());for(String line:reply.split("\r?\n")){int sep=line.indexOf(':');if(sep<1)continue;String key=line.substring(0,sep).toLowerCase(Locale.US);if(Arrays.asList("usn","server","st").contains(key))row.put(key,line.substring(sep+1).trim());}
    found.put(row.optString("usn",p.getAddress().getHostAddress()),row);}
  }return new JSONArray(found.values());
 }
 void save(JSONObject b)throws Exception{
  String kind=b.getString("kind"),endpoint=b.getString("url").trim();if(kind.equals("ha"))Agent.endpoint(endpoint);else if(kind.equals("mqtt")){
   URI u=new URI(endpoint);if(!"ssl".equals(u.getScheme())||u.getHost()==null||u.getPort()<1||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||!u.getPath().isEmpty())throw new LanHttp.Failure(400,"请输入 ssl://主机:端口");
  }else throw new IllegalArgumentException();
  synchronized(vault){JSONObject all=vault.load();all.put("$"+kind,BoxApi.obj("url",endpoint.replaceAll("/+$","")).put("user",b.optString("user")).put("secret",b.optString("secret")));vault.save(all);}
 }
 Object ha(JSONObject b)throws Exception{
  JSONObject cfg=vault.load().optJSONObject("$ha");if(cfg==null)throw new LanHttp.Failure(409,"请先配置 Home Assistant");
  String entity=b.getString("entity");if(!entity.matches("[a-z0-9_]+\\.[a-z0-9_]+"))throw new IllegalArgumentException();String action=b.optString("action","read"),domain=entity.split("\\.")[0];boolean read=action.equals("read");
  if(!read&&(!b.optBoolean("confirm")||!Arrays.asList("light","switch","media_player").contains(domain)||!Arrays.asList("turn_on","turn_off").contains(action)))throw new LanHttp.Failure(403,"仅允许确认后的开关操作");
  URL url=new URL(cfg.getString("url")+(read?"/api/states/"+entity:"/api/services/"+domain+"/"+action));HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
  try{c.setConnectTimeout(6000);c.setReadTimeout(8000);c.setInstanceFollowRedirects(false);c.setRequestProperty("Authorization","Bearer "+cfg.getString("secret"));
   if(!read){c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");try(OutputStream o=c.getOutputStream()){o.write(BoxApi.obj("entity_id",entity).toString().getBytes(StandardCharsets.UTF_8));}}
   int code=c.getResponseCode();if(code<200||code>=300)throw new LanHttp.Failure(502,"Home Assistant 返回 HTTP "+code);
   return new JSONTokener(new String(BoxApi.limited(c.getInputStream(),262144),StandardCharsets.UTF_8)).nextValue();
  }finally{c.disconnect();}
 }
 Object mqtt(JSONObject b)throws Exception{
  JSONObject cfg=vault.load().optJSONObject("$mqtt");if(cfg==null)throw new LanHttp.Failure(409,"请先配置 MQTT");
  String topic=b.getString("topic");if(topic.isEmpty()||topic.length()>180||topic.contains("#")||topic.contains("+")||topic.startsWith("$"))throw new IllegalArgumentException();
  MqttClient client=new MqttClient(cfg.getString("url"),"box-"+UUID.randomUUID().toString().substring(0,12),new MemoryPersistence());client.setTimeToWait(6000);
  MqttConnectOptions opt=new MqttConnectOptions();opt.setHttpsHostnameVerificationEnabled(true);opt.setConnectionTimeout(5);opt.setKeepAliveInterval(15);opt.setCleanSession(true);
  if(!cfg.optString("user").isEmpty())opt.setUserName(cfg.getString("user"));if(!cfg.optString("secret").isEmpty())opt.setPassword(cfg.getString("secret").toCharArray());
  try{client.connect(opt);if(b.optString("action","read").equals("publish")){
    if(!b.optBoolean("confirm"))throw new LanHttp.Failure(409,"发布前需要确认");byte[] data=b.getString("payload").getBytes(StandardCharsets.UTF_8);if(data.length>8192)throw new IllegalArgumentException();
    client.publish(topic,data,1,false);return BoxApi.obj("brokerAcknowledged",true);}
   ArrayBlockingQueue<String> messages=new ArrayBlockingQueue<>(1);client.subscribe(topic,1,(t,m)->{byte[] payload=m.getPayload();if(payload.length<=8192)messages.offer(new String(payload,StandardCharsets.UTF_8));});
   String value=messages.poll(5,TimeUnit.SECONDS);return BoxApi.obj("received",value!=null).put("payload",value==null?JSONObject.NULL:value);
  }finally{try{if(client.isConnected())client.disconnectForcibly(0,700);}finally{client.close(true);}}
 }
}
