package io.boxagent;

import org.json.JSONObject;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

final class TvLink {
    static volatile String qr="";
    static volatile boolean enabled;
    private static Relay relay;
    private static long expiry;
    private static long generation;

    static synchronized void start(android.content.Context context) throws Exception {
        stop();
        qr=LinkCipher.create();
        long session=generation;
        expiry=android.os.SystemClock.elapsedRealtime()+TimeUnit.MINUTES.toMillis(3);
        relay=new Relay(qr,true,data->handle(context,session,data));
        enabled=true;
    }
    static synchronized void stop(){
        generation++;
        AutoTune.stop();
        enabled=false;
        qr="";
        if(relay!=null)relay.close();
        relay=null;
    }
    static synchronized boolean valid(){
        return enabled&&android.os.SystemClock.elapsedRealtime()<=expiry;
    }
    static synchronized String status(){
        if(!enabled)return "";
        if(android.os.SystemClock.elapsedRealtime()>expiry){
            stop();
            return "跨网授权已过期";
        }
        return (qr.isEmpty()?"手机已配对 · ":"手机 BoxAgent 扫码 · ")+relay.status;
    }
    private static synchronized void handle(android.content.Context context,long session,JSONObject request)throws Exception {
        if(!enabled || session!=generation || android.os.SystemClock.elapsedRealtime()>expiry)return;
        String action=request.getString("action");
        JSONObject reply=Relay.packet().put("id",request.getString("id"));
        if(action.equals("hello")){
            if(!qr.isEmpty()){
                qr="";
                expiry=android.os.SystemClock.elapsedRealtime()+TimeUnit.DAYS.toMillis(30);
            }
            reply.put("connected",true).put("capture",Capture.active()).put("control",Controls.available());
        }else if(qr.isEmpty()){
            try{
                if(action.equals("rotate")){
                    AutoTune.start(request);
                    reply.put("rotationChanged",true);
                }else if(action.equals("halt")){
                    AutoTune.stop();
                    reply.put("rotationChanged",true);
                }else if(action.equals("apps")||action.equals("open")){
                    org.json.JSONArray apps=BoxApi.listApps(context,java.util.Collections.emptySet());
                    if(action.equals("apps"))reply.put("apps",apps);
                    else{
                        String pkg=request.getString("pkg");
                        boolean known=false;
                        for(int i=0;i<apps.length();i++)if(pkg.equals(apps.getJSONObject(i).getString("package")))known=true;
                        if(!known||pkg.equals(context.getPackageName()))throw new LanHttp.Failure(404,"请选择其他可启动应用");
                        android.content.pm.PackageManager pm=context.getPackageManager();
                        android.content.Intent intent=pm.getLeanbackLaunchIntentForPackage(pkg);
                        if(intent==null)intent=pm.getLaunchIntentForPackage(pkg);
                        if(intent==null)throw new LanHttp.Failure(404,"没有启动入口");
                        AutoTune.stop();
                        context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                        reply.put("requested",true);
                    }
                }else if(action.equals("frame")){
                    byte[] jpeg=Capture.frame();
                    if(jpeg.length>420000)throw new LanHttp.Failure(413,"画面过大，请重试");
                    reply.put("jpeg",android.util.Base64.encodeToString(jpeg,2));
                }else if(Arrays.asList("tap","swipe","back","home","recent","text","panel","press","channelSwipe").contains(action)){
                    Controls service=Controls.current;
                    if(service==null||!Controls.available())throw new LanHttp.Failure(403,"请在电视上允许远程操作");
                    JSONObject result=service.act(request);
                    if(action.equals("panel"))reply.put("panel",result);
                    else reply.put("accepted",result.getBoolean("accepted"));
                }else return;
            }catch(LanHttp.Failure e){reply.put("error",e.getMessage());}
            catch(Exception e){reply.put("error","电视执行失败 · "+e.getClass().getSimpleName());}
        }else return;
        reply.put("rotation",AutoTune.labelNow());
        relay.send(reply);
    }
}
