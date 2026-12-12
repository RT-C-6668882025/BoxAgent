package io.boxagent;
import android.app.ActivityManager;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.hardware.usb.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.nio.charset.StandardCharsets;
import org.json.*;
final class BoxApi {
 final Context c;final Vault vault;final Workspace files;final Pairing pairing=new Pairing(SystemClock.elapsedRealtime());
 final Pairing mcpKeys=new Pairing(SystemClock.elapsedRealtime());
 final Hardware hardware;final McpClient remote;final Schedules schedules;final Agent agent;final ArrayDeque<String> logs=new ArrayDeque<>();
 volatile double cpu=-1;private long previousClock,previousCpu;
 volatile boolean closed;
 BoxApi(Context ctx,Vault v)throws Exception{c=ctx;vault=v;files=new Workspace(new File(c.getFilesDir(),"workspace"));agent=new Agent(this);hardware=new Hardware(c,v);remote=new McpClient(v);schedules=new Schedules(this);log("服务启动");}
 synchronized void sample(){long now=SystemClock.elapsedRealtime(),used=android.os.Process.getElapsedCpuTime();
  if(previousClock>0&&now>previousClock)cpu=(used-previousCpu)*100.0/(now-previousClock);
  previousClock=now;previousCpu=used;
 }
 synchronized void log(String s){if(logs.size()>=128)logs.removeFirst();logs.addLast(new java.text.SimpleDateFormat("HH:mm:ss",Locale.CHINA).format(new Date())+"  "+s);}
 synchronized JSONArray logList(){return new JSONArray(logs);}
 void close(){closed=true;SystemAccess.cancel();pairing.revoke();mcpKeys.revoke();Capture.stop();Controls.armed=false;AutoTune.stop();agent.close();}
 JSONObject status()throws Exception{
  ActivityManager.MemoryInfo m=new ActivityManager.MemoryInfo();c.getSystemService(ActivityManager.class).getMemoryInfo(m);
  StatFs disk=new StatFs(c.getFilesDir().getPath());
  return new JSONObject().put("model",Build.MODEL).put("android",Build.VERSION.RELEASE).put("api",Build.VERSION.SDK_INT).put("abi",new JSONArray(Arrays.asList(Build.SUPPORTED_ABIS))).put("memoryFreeMiB",m.availMem/1048576).put("memoryTotalMiB",m.totalMem/1048576).put("diskFreeMiB",disk.getAvailableBytes()/1048576).put("diskTotalMiB",disk.getTotalBytes()/1048576).put("uptimeSeconds",SystemClock.elapsedRealtime()/1000).put("agentCpuPercentOneCore",cpu<0?JSONObject.NULL:Math.round(cpu*10)/10.0).put("address",RuntimeService.address);
 }
 final Set<String> launchGrants=java.util.concurrent.ConcurrentHashMap.newKeySet();
 JSONObject autoLaunch(String pkg)throws Exception{
  if(closed||!launchGrants.contains(pkg))throw new LanHttp.Failure(403,"该应用未授权自动启动");
  PackageManager pm=c.getPackageManager();
  Intent intent=pm.getLeanbackLaunchIntentForPackage(pkg);
  if(intent==null)intent=pm.getLaunchIntentForPackage(pkg);
  if(intent==null)throw new LanHttp.Failure(404,"应用无法启动");
  c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
  log("自动启动请求 "+pkg);
  JSONObject reply=obj("requested",true).put("package",pkg);
  for(int i=0;i<8;i++){
   Controls service=Controls.current;
   if(closed||!Controls.available()||service==null)break;
   android.view.accessibility.AccessibilityNodeInfo window=service.getRootInActiveWindow();
   if(window!=null)try{if(pkg.contentEquals(String.valueOf(window.getPackageName())))return reply.put("verification","已观测到目标应用位于前台");}finally{window.recycle();}
   Thread.sleep(175);
  }
  return reply.put("verification","启动请求已提交，未确认前台状态");
 }
 JSONArray apps()throws Exception{
  return listApps(c,launchGrants);
 }
 static JSONArray listApps(Context c,Set<String> launchGrants)throws Exception{
  Intent query=new Intent(Intent.ACTION_MAIN);PackageManager pm=c.getPackageManager();Map<String,JSONObject> results=new TreeMap<>();
  for(String category:new String[]{Intent.CATEGORY_LAUNCHER,Intent.CATEGORY_LEANBACK_LAUNCHER}){
   query.addCategory(category);for(ResolveInfo info:pm.queryIntentActivities(query,0)){String pkg=info.activityInfo.packageName;
    if(info.activityInfo.exported)results.put(pkg,new JSONObject().put("package",pkg).put("label",info.loadLabel(pm).toString()).put("autoLaunch",launchGrants.contains(pkg)));}query.removeCategory(category);
  }return new JSONArray(results.values());
 }
 JSONArray usb()throws Exception{JSONArray found=new JSONArray();UsbManager m=c.getSystemService(UsbManager.class);if(m!=null)for(UsbDevice d:m.getDeviceList().values())found.put(new JSONObject().put("vendor",d.getVendorId()).put("product",d.getProductId()).put("permission",m.hasPermission(d)));return found;}
 static JSONObject obj(String key,Object val)throws JSONException{return new JSONObject().put(key,val);}
 static String cookie(String raw){for(String part:raw.split(";"))if(part.trim().startsWith("box="))return part.trim().substring(4);return "";}
 static byte[] limited(InputStream input,int max)throws IOException{try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){if(n>max-out.size())throw new IOException("响应过大");out.write(buf,0,n);}return out.toByteArray();}}
 JSONObject capabilities()throws Exception{return new JSONObject().put("局域网管理","已配对").put("文件目录","应用专属工作区").put("USB 主机",c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_USB_HOST)).put("屏幕共享",Capture.active()?"已授权":"未授权").put("远程操作",Controls.available()?"已授权":"未授权").put("HDMI-CEC","尚未验证");}
 LanHttp.Reply route(String method,String path,Map<String,String> h,byte[] bytes)throws Exception{
  if(closed)throw new LanHttp.Failure(503,"服务已停止");
  if(method.equals("GET")&&Arrays.asList("/","/panel.js","/panel.css").contains(path)){
   String name=path.equals("/")?"index.html":path.substring(1);
   LanHttp.Reply r=new LanHttp.Reply("");r.mime=path.equals("/")?"text/html; charset=utf-8":path.endsWith("js")?"application/javascript; charset=utf-8":"text/css; charset=utf-8";r.bytes=limited(c.getAssets().open(name),128000);return r;
  }
  long now=SystemClock.elapsedRealtime();
  JSONObject b=bytes.length==0?new JSONObject():new JSONObject(new String(bytes,StandardCharsets.UTF_8));
  if(method.equals("POST")&&path.equals("/api/pair")){boolean remember=b.optBoolean("remember");String t=pairing.pair(b.getString("code"),now,remember);
   if(t==null)throw new LanHttp.Failure(403,"配对码无效或尝试过多，请查看电视上的当前配对码");
   log("手机完成配对");LanHttp.Reply r=new LanHttp.Reply(obj("ok",true));r.cookie="box="+t+"; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age="+(remember?2592000:43200);return r;
  }
  String token=cookie(h.getOrDefault("cookie",""));String auth=h.getOrDefault("authorization","");
  if(path.equals("/mcp")&&auth.startsWith("Bearer "))token=auth.substring(7);
  if(!(path.equals("/mcp") ? mcpKeys.valid(token,now) : pairing.valid(token,now)))throw new LanHttp.Failure(401,"请先配对");
  if(!method.equals("POST"))throw new LanHttp.Failure(405,"仅支持 POST");
  Object result;
  switch(path){
   case "/api/system":result=SystemAccess.report(c);break;
   case "/api/system/settings":{
    String type=b.getString("type");
    Intent page=SystemAccess.settings(c,type);
    try{c.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}
    catch(ActivityNotFoundException|SecurityException e){throw new LanHttp.Failure(409,"固件未开放此授权页面");}
    log("请求系统授权页面 "+type);result=obj("requested",true);break;}
   case "/api/system/test":{
    if(!b.optBoolean("confirm"))throw new LanHttp.Failure(409,"请确认操作");
    log("系统设置回读与恢复请求");
    String resultText=SystemAccess.test(c,b.optBoolean("restore"));
    log(resultText);result=obj("message",resultText);break;}
   case "/api/status":result=status();break;
   case "/api/apps":result=apps();break;
   case "/api/launch/grant":{
    String pkg=b.getString("package");
    if(b.getBoolean("allow")){boolean known=false;JSONArray available=apps();for(int i=0;i<available.length();i++)if(pkg.equals(available.getJSONObject(i).getString("package")))known=true;
     if(!known)throw new LanHttp.Failure(404,"没有找到可启动应用");launchGrants.add(pkg);
    }else launchGrants.remove(pkg);
    result=obj("allowed",launchGrants.contains(pkg));log("自动启动授权变更 "+pkg);break;}
   case "/api/launch":{
    String pkg=b.getString("package");PackageManager pm=c.getPackageManager();Intent intent=pm.getLeanbackLaunchIntentForPackage(pkg);if(intent==null)intent=pm.getLaunchIntentForPackage(pkg);
    if(intent==null)throw new LanHttp.Failure(404,"应用无法启动");c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));log("请求启动 "+pkg);result=obj("requested",true);break;}
   case "/api/files":{JSONArray a=new JSONArray();for(File f:files.list())a.put(obj("name",f.getName()).put("bytes",f.length()));result=a;break;}
   case "/api/upload":files.put(b.getString("name"),android.util.Base64.decode(b.getString("data"),0));log("上传文件");result=obj("saved",true);break;
   case "/api/download":result=obj("data",android.util.Base64.encodeToString(files.read(b.getString("name")),2));break;
   case "/api/delete":if(!b.optBoolean("confirm"))throw new LanHttp.Failure(409,"需要确认删除");files.remove(b.getString("name"));log("删除文件");result=obj("deleted",true);break;
   case "/api/capabilities":result=capabilities();break;
   case "/api/frame":result=obj("jpeg",android.util.Base64.encodeToString(Capture.frame(),2));break;
   case "/api/control":{Controls ctrl=Controls.current;if(ctrl==null)throw new LanHttp.Failure(409,"系统无障碍服务未启用");result=ctrl.act(b);log("手机界面操作 "+b.optString("action"));break;}
   case "/api/usb":result=usb();break;
   case "/api/log":result=logList();break;
   case "/api/config":agent.configure(b);result=obj("saved",true);break;
   case "/api/tv":result=hardware.tv();break;
   case "/api/volume":result=hardware.volume(b);log("调整盒子媒体音量");break;
   case "/api/renderers":result=hardware.discover();break;
   case "/api/hardware/save":hardware.save(b);result=obj("saved",true);break;
   case "/api/ha":result=hardware.ha(b);log("Home Assistant 请求");break;
   case "/api/mqtt":result=hardware.mqtt(b);log("MQTT 请求");break;
   case "/api/remote/save":remote.save(b);result=obj("saved",true);break;
   case "/api/remote/list":result=remote.invoke(b,false);break;
   case "/api/remote/call":log("手机请求远端 MCP 工具");result=remote.invoke(b,true);break;
   case "/api/schedules":result=schedules.list();break;
   case "/api/schedules/edit":schedules.edit(b);result=obj("saved",true);break;
   case "/api/profiles":result=agent.profiles();break;
   case "/api/task":result=agent.submit(b);break;
   case "/api/tasks":result=agent.tasks();break;
   case "/api/stop":TvLink.stop();SystemAccess.cancel();launchGrants.clear();schedules.clear();agent.stop();Controls.armed=false;AutoTune.stop();Capture.stop();log("紧急停止 AI 任务");result=obj("stopped",true);break;
   case "/api/mcp-token":result=obj("token",mcpKeys.issue(now));break;
   case "/mcp":return agent.mcp(b);
   default:throw new LanHttp.Failure(404,"接口不存在");
  }return new LanHttp.Reply(result);
 }
}
