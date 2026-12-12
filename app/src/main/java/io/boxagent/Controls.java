package io.boxagent;
import android.accessibilityservice.*;
import android.graphics.*;
import android.os.*;
import android.content.Intent;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.*;
import java.util.concurrent.*;
import org.json.*;
public final class Controls extends AccessibilityService {
 static volatile Controls current;static volatile boolean armed;
 public void onAccessibilityEvent(AccessibilityEvent event){AutoTune.changed(event.getPackageName(),event.getWindowId());}
 public void onInterrupt(){armed=false;AutoTune.stop();}
 protected void onServiceConnected(){current=this;armed=false;}
 public boolean onUnbind(Intent i){armed=false;AutoTune.stop();current=null;return super.onUnbind(i);}
 static boolean available(){return armed&&current!=null;}
 static double coord(JSONObject b,String key)throws Exception{double v=b.getDouble(key);if(v<0||v>1||!Double.isFinite(v))throw new IllegalArgumentException();return v;}
 JSONObject act(JSONObject b)throws Exception{
  if(!available())throw new LanHttp.Failure(403,"请在电视上启用无障碍并允许远程操作");
  String action=b.getString("action");
  if("back".equals(action)||"home".equals(action)||"recent".equals(action))return BoxApi.obj("accepted",performGlobalAction("back".equals(action)?GLOBAL_ACTION_BACK:"home".equals(action)?GLOBAL_ACTION_HOME:GLOBAL_ACTION_RECENTS));
  AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)throw new LanHttp.Failure(409,"当前窗口不可操作");
  try{String pkg=String.valueOf(root.getPackageName());if(pkg.equals(getPackageName())||pkg.startsWith("com.android.settings")||pkg.contains("permissioncontroller")||pkg.contains("packageinstaller")||pkg.equals("com.android.systemui"))throw new LanHttp.Failure(403,"请使用电视遥控器操作此窗口");
   if(action.equals("panel")||action.equals("press")){
    JSONObject result=new ChannelPanel().run(root,b,pkg);
    if(action.equals("panel"))try{result.put("version",getPackageManager().getPackageInfo(pkg,0).getLongVersionCode());}
    catch(android.content.pm.PackageManager.NameNotFoundException ignored){}
    return result;
   }
   if(action.equals("channelSwipe")){
    if(!ChannelKeys.matches(pkg,root.getWindowId(),b.getString("pkg"),b.getInt("window")))throw new LanHttp.Failure(409,"当前应用已变化，请重新检测");
    boolean up=ChannelKeys.up(b.getInt("mode"),b.getBoolean("plus"));
    b.put("x",0.5).put("endX",0.5).put("y",up?0.75:0.25).put("endY",up?0.25:0.75);
    action="swipe";
   }
   if(action.equals("elements")){JSONArray nodes=new JSONArray();walk(root,nodes,0,new int[]{0});return BoxApi.obj("elements",nodes);}
   if(action.equals("text")){AccessibilityNodeInfo focus=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
    try{if(focus==null||!focus.isEditable()||focus.isPassword())throw new LanHttp.Failure(409,"未选中可写的普通文本框");String t=b.getString("text");if(t.length()>2000)throw new IllegalArgumentException();
     Bundle args=new Bundle();args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,t);return BoxApi.obj("accepted",focus.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args));}
    finally{if(focus!=null)focus.recycle();}}
   if(!action.equals("tap")&&!action.equals("swipe"))throw new IllegalArgumentException();
   DisplayMetrics dm=new DisplayMetrics();getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(dm);
   Path path=new Path();path.moveTo((float)(coord(b,"x")*(dm.widthPixels-1)),(float)(coord(b,"y")*(dm.heightPixels-1)));
   if(action.equals("swipe"))path.lineTo((float)(coord(b,"endX")*(dm.widthPixels-1)),(float)(coord(b,"endY")*(dm.heightPixels-1)));
   GestureDescription g=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,action.equals("tap")?80:320)).build();
   CountDownLatch done=new CountDownLatch(1);boolean[] success={false};
   boolean sent=dispatchGesture(g,new GestureResultCallback(){public void onCompleted(GestureDescription d){success[0]=true;done.countDown();}public void onCancelled(GestureDescription d){done.countDown();}},new Handler(Looper.getMainLooper()));
   return BoxApi.obj("accepted",sent&&done.await(2,TimeUnit.SECONDS)&&success[0]);
  }finally{root.recycle();}
 }
 private void walk(AccessibilityNodeInfo n,JSONArray a,int depth,int[] visited)throws JSONException{
  if(++visited[0]>256||depth>12||n.isPassword())return;CharSequence t=n.getText(),d=n.getContentDescription();if(n.isVisibleToUser()&&(t!=null||d!=null||n.isClickable())){Rect r=new Rect();n.getBoundsInScreen(r);String label=String.valueOf(t!=null?t:d==null?"":d);a.put(BoxApi.obj("label",label.substring(0,Math.min(200,label.length()))).put("clickable",n.isClickable()).put("bounds",r.toShortString()));}
  for(int i=0;i<n.getChildCount()&&visited[0]<256;i++){AccessibilityNodeInfo child=n.getChild(i);if(child!=null)try{walk(child,a,depth+1,visited);}finally{child.recycle();}}
 }
}
