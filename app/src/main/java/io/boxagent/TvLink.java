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

    static synchronized void start() throws Exception {
        stop();
        qr=LinkCipher.create();
        long session=generation;
        expiry=android.os.SystemClock.elapsedRealtime()+TimeUnit.MINUTES.toMillis(3);
        relay=new Relay(qr,true,data->handle(session,data));
        enabled=true;
    }
    static synchronized void stop(){
        generation++;
        enabled=false;
        qr="";
        if(relay!=null)relay.close();
        relay=null;
    }
    static synchronized String status(){
        if(!enabled)return "";
        if(android.os.SystemClock.elapsedRealtime()>expiry){
            stop();
            return "跨网授权已过期";
        }
        return (qr.isEmpty()?"手机已配对 · ":"手机 BoxAgent 扫码 · ")+relay.status;
    }
    private static synchronized void handle(long session,JSONObject request)throws Exception {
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
                if(action.equals("frame")){
                    byte[] jpeg=Capture.frame();
                    if(jpeg.length>420000)throw new LanHttp.Failure(413,"画面过大，请重试");
                    reply.put("jpeg",android.util.Base64.encodeToString(jpeg,2));
                }else if(Arrays.asList("tap","swipe","back","home","recent","text").contains(action)){
                    Controls service=Controls.current;
                    if(service==null||!Controls.available())throw new LanHttp.Failure(403,"请在电视上允许远程操作");
                    reply.put("accepted",service.act(request).getBoolean("accepted"));
                }else return;
            }catch(LanHttp.Failure e){reply.put("error",e.getMessage());}
            catch(Exception e){reply.put("error","电视执行失败 · "+e.getClass().getSimpleName());}
        }else return;
        relay.send(reply);
    }
}
