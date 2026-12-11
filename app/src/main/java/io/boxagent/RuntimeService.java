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
 private InetAddress lan(){
  ConnectivityManager cm=getSystemService(ConnectivityManager.class);Network n=cm.getActiveNetwork();if(n==null)return null;
  NetworkCapabilities c=cm.getNetworkCapabilities(n);LinkProperties l=cm.getLinkProperties(n);
  if(c==null||l==null||!c.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)||!(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))return null;
  for(LinkAddress a:l.getLinkAddresses())if(LanHttp.privateIp(a.getAddress()))return a.getAddress();return null;
 }
 private synchronized void tick(){if(!alive)return;try{
  InetAddress ip=lan();if(ip==null){reset();message="等待 Wi-Fi 或以太网的局域网 IPv4 地址";return;}
  if(!ip.equals(bound)){reset();if(vault==null)vault=new Vault(this);if(ssl==null)ssl=vault.tls();
   api=new BoxApi(this,vault);server=new LanHttp(ssl,ip,api::route);bound=ip;address="https://"+ip.getHostAddress()+":"+LanHttp.PORT;
  }
  api.sample();api.schedules.tick();
  message="手机连接同一局域网后扫码\n"+address+"\n配对码  "+api.pairing.code(SystemClock.elapsedRealtime())+"\n首次连接请核对证书 SHA-256\n"+vault.fingerprint.substring(0,32)+"\n"+vault.fingerprint.substring(32)+(server.diagnostic.isEmpty()?"":"\n最近连接："+server.diagnostic);
 }catch(Exception e){reset();message="服务启动失败 · "+e.getClass().getSimpleName()+"\n请检查网络或按重启重试";}}
 private synchronized void reset(){if(api!=null)api.close();if(server!=null)server.close();api=null;server=null;bound=null;address="";}
 @Override public int onStartCommand(Intent i,int flags,int id){
  getSharedPreferences("box",0).edit().putBoolean("enabled",true).apply();String action=i==null?"start":i.getAction();
  if("restart".equals(action)||"wipe".equals(action))worker.execute(()->{synchronized(this){if(!alive)return;reset();if("wipe".equals(action))try{if(vault==null)vault=new Vault(this);vault.wipe();getSharedPreferences("schedules",0).edit().clear().commit();deleteDatabase("tasks.db");}catch(Exception e){message="清除失败";return;}tick();}});
  return START_STICKY;
 }
 @Override public synchronized void onDestroy(){alive=false;worker.shutdownNow();reset();message="服务已停止";stopForeground(true);super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
