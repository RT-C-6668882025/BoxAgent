package io.boxagent;
import android.app.*;
import android.content.*;
import android.os.*;
import android.net.*;
import java.net.*;
import java.util.concurrent.*;
import javax.net.ssl.SSLContext;

public final class RuntimeService extends Service {
 static volatile String address="",message="服务已停止";
 private final ScheduledExecutorService worker=Executors.newSingleThreadScheduledExecutor();
 private volatile boolean alive=true;
 private SSLContext ssl;private Vault vault;private BoxApi api;private LanHttp server;private InetAddress bound;
 @Override public void onCreate(){super.onCreate();
  NotificationManager manager=getSystemService(NotificationManager.class);
  manager.createNotificationChannel(new NotificationChannel("box","局域网管理",NotificationManager.IMPORTANCE_LOW));
  Intent launch=new Intent(this,Main.class);
  startForeground(1,new Notification.Builder(this,"box").setSmallIcon(R.drawable.box).setContentTitle("BoxAgent").setContentText("局域网服务运行中").setContentIntent(PendingIntent.getActivity(this,0,launch,PendingIntent.FLAG_IMMUTABLE)).build());
  message="正在初始化…";worker.scheduleWithFixedDelay(this::tick,0,3,TimeUnit.SECONDS);
 }
 private LanHttp vpnServer;
 private InetAddress vpnBound;

 private InetAddress findNetwork(boolean vpn) {
  ConnectivityManager cm=getSystemService(ConnectivityManager.class);
  for(Network network:cm.getAllNetworks()){
   NetworkCapabilities caps=cm.getNetworkCapabilities(network);
   LinkProperties link=cm.getLinkProperties(network);
   if(caps==null||link==null||caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)!=vpn)continue;
   if(!vpn && !(caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))continue;
   for(LinkAddress local:link.getLinkAddresses()){
    InetAddress ip=local.getAddress();
    if(vpn ? RemoteAddress.matches(ip) : LanHttp.privateIp(ip))return ip;
   }
  }
  return null;
 }

 private static String url(InetAddress ip){return "https://"+ip.getHostAddress()+":"+LanHttp.PORT;}

 private synchronized void tick(){
  if(!alive)return;
  try{
   boolean enabled=getSharedPreferences("box",0).getBoolean("remote",false);
   InetAddress lan=findNetwork(false);
   InetAddress vpn=enabled?findNetwork(true):null;
   if(!java.util.Objects.equals(lan,bound)){
    if(server!=null)server.close();
    server=null;bound=null;
   }
   if(!java.util.Objects.equals(vpn,vpnBound)){
    if(vpnServer!=null)vpnServer.close();
    vpnServer=null;vpnBound=null;
   }
   if(lan==null&&vpn==null){
    address="";message=enabled?"等待 Tailscale 连接或家庭网络":"等待 Wi-Fi 或以太网";
    return;
   }
   if(vault==null)vault=new Vault(this);
   if(ssl==null)ssl=vault.tls();
   if(api==null)api=new BoxApi(this,vault);
   String info="";
   if(lan!=null&&server==null)try{
    server=new LanHttp(ssl,lan,api::route);bound=lan;
   }catch(Exception e){info+="局域网监听失败 "+e.getClass().getSimpleName()+"\n";}
   if(vpn!=null&&vpnServer==null)try{
    vpnServer=new LanHttp(ssl,vpn,api::route);vpnBound=vpn;
   }catch(Exception e){info+="远程监听失败 "+e.getClass().getSimpleName()+"\n";}
   address=vpnBound!=null?url(vpnBound):bound!=null?url(bound):"";
   if(bound!=null)info+="局域网 "+url(bound)+"\n";
   if(vpnBound!=null)info+="远程扫码 "+url(vpnBound)+"\n";
   else if(enabled&&vpn==null)info+="等待 Tailscale 的 100.x 地址，当前二维码仅限局域网\n";
   if(TvLink.enabled)TvLink.status();
   api.sample();api.schedules.tick();
   LanHttp active=vpnServer!=null?vpnServer:server;
   message=info+"配对码  "+api.pairing.code(SystemClock.elapsedRealtime())+"\n首次连接请核对证书 SHA-256\n"+vault.fingerprint.substring(0,32)+"\n"+vault.fingerprint.substring(32)
      +(active==null||active.diagnostic.isEmpty()?"":"\n最近连接："+active.diagnostic);
  }catch(Exception e){reset();message="服务启动失败 · "+e.getClass().getSimpleName();}
 }
 private synchronized void reset(){
  TvLink.stop();
  if(api!=null)api.close();
  if(server!=null)server.close();
  if(vpnServer!=null)vpnServer.close();
  api=null;server=null;bound=null;vpnServer=null;vpnBound=null;address="";
 }
 @Override public int onStartCommand(Intent i,int flags,int id){
  getSharedPreferences("box",0).edit().putBoolean("enabled",true).apply();String action=i==null?"start":i.getAction();
  if("remote".equals(action)){getSharedPreferences("box",0).edit().putBoolean("remote",i.getBooleanExtra("enable",false)).apply();action="restart";}
  final boolean wipe="wipe".equals(action);
  if("restart".equals(action)||"wipe".equals(action))worker.execute(()->{synchronized(this){if(!alive)return;reset();if(wipe)try{if(vault==null)vault=new Vault(this);vault.wipe();ssl=null;getSharedPreferences("schedules",0).edit().clear().commit();deleteDatabase("tasks.db");}catch(Exception e){message="清除失败";return;}tick();}});
  return START_STICKY;
 }
 @Override public synchronized void onDestroy(){alive=false;worker.shutdownNow();reset();message="服务已停止";stopForeground(true);super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
