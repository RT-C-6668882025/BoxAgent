package io.boxagent;

import java.util.concurrent.*;
import org.json.*;

final class AutoTune {
    private static final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    private static volatile AutoTune active;
    private static volatile String status="自动换台";
    private ScheduledFuture<?> task;
    private final String pkg;
    private final int window,seconds;
    private final JSONObject command;
    private int count;

    AutoTune(JSONObject request,JSONObject panel)throws Exception{
        pkg=request.getString("pkg");
        window=request.getInt("window");
        seconds=request.getInt("seconds");
        if(seconds<5||seconds>3600||!ChannelKeys.matches(pkg,window,panel.getString("pkg"),panel.getInt("window")))
            throw new LanHttp.Failure(409,"间隔或窗口已变化，请重新检测");
        int mode=request.getInt("mode");
        boolean plus=request.getBoolean("plus");
        command=new JSONObject().put("pkg",pkg).put("window",window);
        if(mode==0){
            String name=plus?"频道+":"频道-";
            JSONArray keys=panel.getJSONArray("keys");
            boolean found=false;
            for(int i=0;i<keys.length();i++)if(name.equals(keys.getString(i)))found=true;
            if(!found)throw new LanHttp.Failure(409,"未发现对应频道键，请先手动验证滑动换台");
            command.put("action","press").put("key",name);
        }else{
            ChannelKeys.up(mode,plus);
            command.put("action","channelSwipe").put("mode",mode).put("plus",plus);
        }
    }
    JSONObject action()throws JSONException{return new JSONObject(command.toString());}
    static synchronized void start(JSONObject request)throws Exception{
        Controls service=Controls.current;
        if(service==null||!Controls.available())throw new LanHttp.Failure(403,"请在电视上允许远程操作");
        AutoTune next=new AutoTune(request,service.act(new JSONObject().put("action","panel")));
        stop();
        active=next;
        status=next.label();
        next.task=timer.scheduleWithFixedDelay(next::step,next.seconds,next.seconds,TimeUnit.SECONDS);
    }
    private String label(){return "轮换中 · "+seconds+"秒 · 已发"+count+"次";}
    static String labelNow(){return status;}
    static synchronized void stop(){
        if(active!=null){
            active.task.cancel(false);
            active=null;
            status="轮换已停 · 点此设置";
        }
    }
    static synchronized void changed(CharSequence name,int id){
        if(active!=null&&(!active.pkg.equals(String.valueOf(name))||active.window!=id))stop();
    }
    private void step(){
        try{
            Controls service=Controls.current;
            if(active!=this)return;
            if(!TvLink.valid()||service==null||!Controls.available()||active!=this||
               !service.act(action()).getBoolean("accepted"))throw new IllegalStateException();
            synchronized(AutoTune.class){
                if(active==this){count++;status=label();}
            }
        }catch(Exception e){
            synchronized(AutoTune.class){
                if(active==this){stop();status="轮换中断 · 请重新检测";}
            }
        }
    }
}
