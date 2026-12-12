package io.boxagent;
import android.app.*;
import android.os.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
public final class Main extends Activity {
 private final Handler handler=new Handler();
 private String last="";
 private void start(String action){startForegroundService(new Intent(this,RuntimeService.class).setAction(action));}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  android.content.SharedPreferences prefs=getSharedPreferences("box",0);
  boolean phoneDefault=!prefs.contains("enabled")&&getPackageManager().hasSystemFeature("android.hardware.touchscreen");
  if("phone".equals(prefs.getString("role",phoneDefault?"phone":"tv"))){
   startActivity(new Intent(this,Phone.class));finish();return;
  }
  setContentView(R.layout.main);
  findViewById(R.id.phoneMode).setOnClickListener(v->{
   prefs.edit().putString("role","phone").putBoolean("enabled",false).commit();
   stopService(new Intent(this,RuntimeService.class));
   startActivity(new Intent(this,Phone.class));finish();
  });
  findViewById(R.id.mobileLink).setOnClickListener(v->{
   if(TvLink.enabled){TvLink.stop();return;}
   if(RuntimeService.address.isEmpty()){toast("请先启动服务");return;}
   new AlertDialog.Builder(this).setTitle("允许一台手机跨网遥控")
    .setMessage("已配对手机可查看并请求启动可启动应用，授权遥控后可读取换台控件。使用 EMQX 公共测试中转传输加密指令和画面。中转可见连接与流量信息。配对码 3 分钟有效，请勿分享。配对后最长 30 天，重启服务或关闭即撤销。")
    .setNegativeButton("取消",null).setPositiveButton("显示配对码",(d,w)->{
     try{TvLink.start(getApplicationContext());}catch(Exception e){TvLink.stop();toast("无法启动手机配对");}
    }).show();
  });
  getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
  findViewById(R.id.capture).setOnClickListener(v->{if(Capture.active()){Capture.stop();return;}if(RuntimeService.address.isEmpty()){toast("请先启动服务");return;}try{startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class).createScreenCaptureIntent(),41);}catch(Exception e){toast("系统未提供屏幕共享授权入口");}});
  findViewById(R.id.control).setOnClickListener(v->{if(Controls.available()){Controls.armed=false;AutoTune.stop();toast("远程操作已停止");return;}if(RuntimeService.address.isEmpty()){toast("请先启动服务");return;}if(Controls.current==null){try{startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));}catch(Exception e){toast("系统未提供无障碍设置入口");}return;}
   new AlertDialog.Builder(this).setMessage("允许已配对的手机读取当前应用界面并执行手势和定时换台？手机退出后轮换仍会继续，离开当前窗口或关闭遥控可停止。").setNegativeButton("取消",null).setPositiveButton("允许",(d,w)->{Controls.armed=true;toast("已允许远程操作");}).show();});
  findViewById(R.id.rootCheck).setOnClickListener(v->{
   if(RuntimeService.address.isEmpty()){toast("请先启动服务");return;}
   if(SystemAccess.executable().isEmpty()){toast("常用路径未发现可执行 su");return;}
   new AlertDialog.Builder(this).setMessage("向已有的 Root 管理器请求执行一次 id 核验身份。请选择仅本次授权，结果在手机系统权限页查看。")
    .setNegativeButton("取消",null).setPositiveButton("验证",(dialog,which)->new Thread(SystemAccess::verifyRoot,"identity-check").start()).show();
  });
  Button remote=findViewById(R.id.remote);
  boolean enabled=getSharedPreferences("box",0).getBoolean("remote",false);
  remote.setText(enabled?"关闭跨网访问":"开启跨网访问（Tailscale）");
  remote.setOnClickListener(v->{
   boolean next=!getSharedPreferences("box",0).getBoolean("remote",false);
   new AlertDialog.Builder(this).setMessage(next?"允许同一虚拟网络中的设备通过 100.x 地址配对。请先连接自己的 Tailscale 网络。切换后需要重新配对。":"关闭远程监听并撤销全部配对？")
    .setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->{
     startForegroundService(new Intent(this,RuntimeService.class).setAction("remote").putExtra("enable",next));
     remote.setText(next?"关闭跨网访问":"开启跨网访问（Tailscale）");
    }).show();
  });
  findViewById(R.id.start).setOnClickListener(v->start("start"));
  findViewById(R.id.stop).setOnClickListener(v->{getSharedPreferences("box",0).edit().putBoolean("enabled",false).commit();stopService(new Intent(this,RuntimeService.class));});
  findViewById(R.id.restart).setOnClickListener(v->start("restart"));
  findViewById(R.id.wipe).setOnClickListener(v->new AlertDialog.Builder(this).setMessage("删除模型密钥和配置，撤销已配对的手机？").setPositiveButton("清除",(d,w)->start("wipe")).setNegativeButton("取消",null).show());
  if(getSharedPreferences("box",0).getBoolean("enabled",true))start("start");
 }
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);
  if(req==41&&result==RESULT_OK&&data!=null&&!RuntimeService.address.isEmpty())try{Capture.begin(this,getSystemService(android.media.projection.MediaProjectionManager.class).getMediaProjection(result,data));toast("共享已开启，按 Home 可回到电视桌面");}catch(Exception e){toast("固件未能开启屏幕共享");}}
 private final Runnable update=new Runnable(){public void run(){
  if(isFinishing())return;
  String linkStatus=TvLink.status();
  String url=TvLink.enabled?TvLink.qr:RuntimeService.address;
  ((Button)findViewById(R.id.mobileLink)).setText(TvLink.enabled?"关闭手机遥控并撤销配对":"手机扫码遥控");
  TextView status=findViewById(R.id.status);String message=TvLink.enabled?linkStatus+"\n"+(url.isEmpty()?"手机可用移动数据访问":"请用手机 BoxAgent 扫码，勿分享配对码"):RuntimeService.message;if(!message.contentEquals(status.getText()))status.setText(message);
  if(!last.equals(url)){last=url;ImageView view=findViewById(R.id.qr);view.setImageBitmap(null);
   if(!url.isEmpty())try{
    BitMatrix matrix=new MultiFormatWriter().encode(url,BarcodeFormat.QR_CODE,360,360);
    int[] pixels=new int[360*360];for(int y=0;y<360;y++)for(int x=0;x<360;x++)pixels[y*360+x]=matrix.get(x,y)?0xff000000:0xffffffff;
    view.setImageBitmap(Bitmap.createBitmap(pixels,360,360,Bitmap.Config.ARGB_8888));
   }catch(Exception e){view.setContentDescription("二维码生成失败，请在手机输入屏幕上的地址");}}
  handler.postDelayed(this,700);
 }};
 @Override public void onResume(){super.onResume();if(!isFinishing())update.run();}
 @Override public void onPause(){handler.removeCallbacks(update);super.onPause();}
}
