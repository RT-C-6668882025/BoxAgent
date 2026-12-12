package io.boxagent;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.io.OutputStream;
import java.util.*;
import org.json.JSONObject;

public final class Phone extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Map<String,Long> pending=new HashMap<>();
    private Relay relay;
    private String link,saveId,frameId;
    private boolean connected,previewing;
    private TextView status;
    private Button preview;
    private ImageView image;
    private byte[] download;
    private long lastHello,lastPanel;
    private String panelId,signature="";
    private LinearLayout keys;
    private TextView hint;
    private Button rotation;
    private JSONObject currentPanel;
    private void configureRotation(){
        if(!connected){status.setText("请先连接电视");return;}
        JSONObject panel=currentPanel;
        if(panel==null){inspect();status.setText("请进入直播并检测，再点自动换台");return;}
        String pkg=panel.optString("pkg");
        String profile="rotate:"+pkg+"@"+panel.optLong("version",-1);
        SharedPreferences prefs=getSharedPreferences("channels",MODE_PRIVATE);
        LinearLayout form=new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20),0,dp(20),0);
        TextView note=new TextView(this);
        note.setText(pkg+"\n首次换台要等一个间隔。手机退出后继续，离开当前窗口停止。滑动请先手动验证。");
        form.addView(note);
        label(form,"换台间隔（秒，5–3600）",14,0xffd0e6dc).setPadding(0,dp(12),0,0);
        EditText interval=new EditText(this);
        interval.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        interval.setText(String.valueOf(prefs.getInt(profile+"sec",30)));
        form.addView(interval);
        Spinner method=new Spinner(this);
        method.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,
            new String[]{"点击频道＋","点击频道－","向上滑动","向下滑动"}));
        int mode=prefs.getInt(pkg+"@"+panel.optLong("version",-1),0);
        method.setSelection(prefs.getInt(profile+"type",mode==0?0:mode+1));
        form.addView(method);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("自动换台").setView(form)
            .setPositiveButton("开始轮换",null).setNegativeButton("取消",null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            int seconds;
            try{seconds=Integer.parseInt(interval.getText().toString());}catch(Exception e){seconds=0;}
            if(seconds<5||seconds>3600){interval.setError("请输入 5–3600");return;}
            if(panel!=currentPanel){dialog.dismiss();status.setText("界面已变化，请重新设置");return;}
            int type=method.getSelectedItemPosition();
            Map<String,Object> args=new HashMap<>();
            args.put("pkg",pkg);args.put("window",panel.optInt("window"));args.put("seconds",seconds);
            args.put("mode",type<2?0:type-1);args.put("plus",type!=1);
            if(send("rotate",args)!=null){
                prefs.edit().putInt(profile+"sec",seconds).putInt(profile+"type",type).apply();
                dialog.dismiss();
            }
        });
    }
    private AlertDialog chooser;
    private void inspect(){
        if(panelId==null&&connected){
            lastPanel=SystemClock.elapsedRealtime();
            panelId=send("panel",null);
        }
    }
    private void clearPanel(String message){
        currentPanel=null;signature="";
        keys.removeAllViews();
        hint.setText(message);
    }
    private void render(JSONObject panel){
        String next=panel.toString();
        if(signature.equals(next))return;
        clearPanel("");
        currentPanel=panel;signature=next;
        String pkg=panel.optString("pkg");
        org.json.JSONArray items=panel.optJSONArray("keys");
        if(items==null)return;
        hint.setText(pkg+" · "+(items.length()==0?"未发现可用按键，可尝试点按或滑动画面":"方向键移动焦点 · 数字点击屏幕按钮"));
        SharedPreferences settings=getSharedPreferences("channels",MODE_PRIVATE);
        String profile=pkg+"@"+panel.optLong("version",-1);
        int mode=settings.getInt(profile,0);
        LinearLayout controls=row(keys);
        button(controls,"换台设置",v->{
            String before=signature;
            new AlertDialog.Builder(this).setTitle(pkg+" · 手动滑动换台")
                .setSingleChoiceItems(new String[]{"关闭滑动快捷键","频道＋向上滑，频道－向下滑","频道＋向下滑，频道－向上滑"},mode,(d,index)->{
                    d.dismiss();
                    settings.edit().putInt(profile,index).apply();
                    if(before.equals(signature)){signature="";render(panel);}
                }).setNegativeButton("取消",null).show();
        });
        if(mode!=0){
            for(boolean plus:new boolean[]{true,false}){
                button(controls,plus?"滑动＋":"滑动－",v->{
                    Map<String,Object> args=new HashMap<>();
                    args.put("pkg",pkg);args.put("window",panel.optInt("window"));
                    args.put("mode",mode);args.put("plus",plus);
                    send("channelSwipe",args);
                });
            }
        }
        LinearLayout line=null;
        for(int i=0;i<items.length();i++){
            if(i%4==0)line=row(keys);
            String name=items.optString(i);
            button(line,name,v->{
                Map<String,Object> args=new HashMap<>();
                args.put("pkg",pkg);args.put("window",panel.optInt("window"));args.put("key",name);
                send("press",args);
            });
        }
    }
    private void choose(org.json.JSONArray apps){
        ArrayList<String> labels=new ArrayList<>(),packages=new ArrayList<>();
        for(int i=0;i<apps.length();i++){
            JSONObject app=apps.optJSONObject(i);
            if(app==null||getPackageName().equals(app.optString("package")))continue;
            packages.add(app.optString("package"));
            labels.add(app.optString("label")+"\n"+app.optString("package"));
        }
        if(chooser!=null)chooser.dismiss();
        if(labels.isEmpty()){status.setText("电视上没有可启动的其他应用");return;}
        chooser=new AlertDialog.Builder(this).setTitle("选择电视应用 · "+labels.size())
            .setItems(labels.toArray(new String[0]),(d,i)->{
                clearPanel("正在切换应用…");
                send("open",Collections.singletonMap("pkg",packages.get(i)));
            }).setNegativeButton("取消",null).show();
    }

    private float startX,startY;
    private int dp(int size){return (int)(size*getResources().getDisplayMetrics().density);}
    private Button button(LinearLayout parent,String title,View.OnClickListener listener){
        Button button=new Button(this);
        button.setText(title);
        button.setTextSize(14);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinHeight(dp(48));
        button.setPadding(dp(4),dp(6),dp(4),dp(6));
        button.setTextColor(Color.WHITE);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff25473c));
        button.setOnClickListener(listener);
        parent.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        return button;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout line=new LinearLayout(this);
        parent.addView(line,new LinearLayout.LayoutParams(-1,-2));
        return line;
    }
    private ScrollView pairing,controls;
    private LinearLayout remote;

    private TextView label(LinearLayout parent,String text,int size,int color){
        TextView view=new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        parent.addView(view);
        return view;
    }
    private void setConnected(boolean value){
        connected=value;
        pairing.setVisibility(value?View.GONE:View.VISIBLE);
        remote.setVisibility(value?View.VISIBLE:View.GONE);
        if(!value)controls.scrollTo(0,0);
    }
    private void showFrame(Bitmap frame){
        image.setImageBitmap(frame);
        image.setVisibility(frame==null?View.GONE:View.VISIBLE);
    }
    private void deviceMenu(View anchor){
        PopupMenu menu=new PopupMenu(this,anchor);
        if(connected)menu.getMenu().add("重新扫码连接").setOnMenuItemClickListener(item->{scan();return true;});
        if(link!=null&&!link.isEmpty()){
            menu.getMenu().add("忘记设备").setOnMenuItemClickListener(item->{
                new AlertDialog.Builder(this).setTitle("忘记这台电视？")
                    .setMessage("只删除本机配对信息，不会停止电视上的定时换台。要撤销所有配对，请在电视上关闭手机遥控。")
                    .setNegativeButton("取消",null).setPositiveButton("忘记设备",(d,w)->{
                        if(!store(null))return;
                        disconnect();
                        link=null;
                        status.setText("已忘记设备");
                    }).show();
                return true;
            });
        }
        menu.getMenu().add("切换到机顶盒模式").setOnMenuItemClickListener(item->{
            new AlertDialog.Builder(this).setTitle("切换到机顶盒模式？")
                .setMessage("当前设备将退出手机遥控，并启动机顶盒管理服务。")
                .setNegativeButton("取消",null).setPositiveButton("切换",(d,w)->{
                    getSharedPreferences("box",0).edit().putString("role","tv").putBoolean("enabled",true).apply();
                    startActivity(new Intent(this,Main.class));finish();
                }).show();
            return true;
        });
        menu.show();
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(12),dp(8),dp(12),dp(8));
        page.setBackgroundColor(0xff102820);
        LinearLayout header=row(page);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=label(header,"BoxAgent",22,0xffa4f3be);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button device=button(header,"设备管理",this::deviceMenu);
        device.setLayoutParams(new LinearLayout.LayoutParams(-2,-2));
        device.setPadding(dp(14),0,dp(14),0);
        status=label(page,"尚未连接",14,0xffd0e6dc);
        status.setPadding(dp(4),dp(4),dp(4),dp(10));

        // No inactive remote controls or empty TV frame before pairing.
        pairing=new ScrollView(this);
        pairing.setFillViewport(true);
        page.addView(pairing,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout setup=new LinearLayout(this);
        setup.setOrientation(LinearLayout.VERTICAL);
        setup.setGravity(Gravity.CENTER_VERTICAL);
        setup.setPadding(dp(12),dp(12),dp(12),dp(12));
        pairing.addView(setup);
        label(setup,"连接机顶盒",26,Color.WHITE);
        label(setup,"在电视上打开 BoxAgent，选择「手机扫码遥控」，用这台手机扫描电视上的专用二维码。",16,0xffd0e6dc)
            .setPadding(0,dp(12),0,dp(18));
        Button scanButton=button(row(setup),"扫码连接",v->scan());
        scanButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xffa4f3be));
        scanButton.setTextColor(0xff102820);
        scanButton.setTextSize(17);
        label(setup,"配对码 3 分钟内有效，请勿转发。",13,0xffabc8bb).setPadding(0,dp(10),0,0);

        remote=new LinearLayout(this);
        remote.setOrientation(LinearLayout.VERTICAL);
        page.addView(remote,new LinearLayout.LayoutParams(-1,0,1));
        controls=new ScrollView(this);
        remote.addView(controls,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        controls.addView(panel);
        image=new ImageView(this);
        image.setContentDescription("电视画面，预览时可点按或滑动");
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setAdjustViewBounds(true);
        image.setMaxHeight(getResources().getDisplayMetrics().heightPixels*2/5);
        image.setBackgroundColor(0xff091410);
        image.setOnTouchListener(this::touch);
        image.setVisibility(View.GONE);
        panel.addView(image,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout actions=row(panel);
        preview=button(actions,"开启预览",v->{
            previewing=!previewing;
            preview.setText(previewing?"暂停预览":"开启预览");
        });
        button(actions,"截图保存",v->{if(saveId==null)saveId=send("frame",null);});
        button(actions,"应用",v->send("apps",null));
        button(actions,"检测",v->inspect());
        hint=label(panel,"",13,0xffa4f3be);
        hint.setPadding(dp(4),dp(8),dp(4),dp(4));
        keys=new LinearLayout(this);
        keys.setOrientation(LinearLayout.VERTICAL);
        panel.addView(keys,new LinearLayout.LayoutParams(-1,-2));

        // Stopping a running timer and navigating back must never require scrolling.
        LinearLayout automatic=row(remote);
        rotation=button(automatic,"自动换台",v->configureRotation());
        rotation.setLayoutParams(new LinearLayout.LayoutParams(0,-2,2));
        Button stop=button(automatic,"停止换台",v->send("halt",null));
        stop.setTextColor(0xffffccbc);
        LinearLayout nav=row(remote);
        button(nav,"返回",v->send("back",null));
        button(nav,"主页",v->send("home",null));
        button(nav,"最近应用",v->send("recent",null));
        button(nav,"输入",v->{
            EditText field=new EditText(this);
            new AlertDialog.Builder(this).setTitle("发送到电视当前输入框").setView(field)
               .setPositiveButton("发送",(d,w)->send("text",Collections.singletonMap("text",field.getText().toString())))
               .setNegativeButton("取消",null).show();
        });
        setConnected(false);
        setContentView(page);
        try{link=new Vault(this).load().optString("$phone",null);}catch(Exception e){status.setText("读取配对失败，请重新扫码");}
    }

    private boolean store(String value){
        try{
            Vault vault=new Vault(this);
            JSONObject config=vault.load();
            if(value==null)config.remove("$phone");else config.put("$phone",value);
            vault.save(config);
            return true;
        }catch(Exception e){status.setText(value==null?"删除配对信息失败":"保存配对信息失败");return false;}
    }
    private void scan(){
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0)
            requestPermissions(new String[]{android.Manifest.permission.CAMERA},1);
        else startActivityForResult(new Intent(this,Scan.class),2);
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(request,permissions,grants);
        if(request==1&&grants.length>0&&grants[0]==0)scan();
        else status.setText("扫码需要相机权限");
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==2&&result==RESULT_OK&&data!=null){
            disconnect();link=data.getStringExtra("link");
        }
        if(request==3){
            if(result==RESULT_OK&&data!=null&&download!=null){
                try(OutputStream out=getContentResolver().openOutputStream(data.getData())){
                    out.write(download);
                    status.setText("截图已保存");
                }catch(Exception e){status.setText("保存失败");}
            }
            download=null;
        }
    }
    private int generation;
    private void connect(){
        if(link==null||link.isEmpty()||relay!=null)return;
        final int attempt=++generation;
        try{
            status.setText("正在连接电视…");
            relay=new Relay(link,false,reply->handler.post(()->{if(attempt==generation)receive(reply);}));
        }catch(Exception e){status.setText("配对信息不可用，请重新扫码");}
    }
    private void disconnect(){
        rotation.setText("自动换台");
        generation++;
        if(relay!=null)relay.close();
        relay=null;setConnected(false);previewing=false;lastHello=0;
        preview.setText("开启预览");
        if(chooser!=null)chooser.dismiss();
        clearPanel("");panelId=null;lastPanel=0;
        pending.clear();saveId=null;frameId=null;showFrame(null);
    }
    private String send(String action,Map<String,?> args){
        if(relay==null||!relay.ready||(!connected&&!action.equals("hello"))){status.setText("等待连接，请先扫码或检查网络");return null;}
        if(pending.size()>=8)return null;
        try{
            String id=UUID.randomUUID().toString();
            JSONObject data=Relay.packet().put("action",action).put("id",id);
            if(args!=null)for(Map.Entry<String,?> entry:args.entrySet())data.put(entry.getKey(),entry.getValue());
            pending.put(id,SystemClock.elapsedRealtime());
            relay.send(data);
            return id;
        }catch(Exception e){status.setText("发送失败");return null;}
    }
    private void receive(JSONObject reply){
        String id=reply.optString("id");
        if(pending.remove(id)==null)return;
        if(reply.has("rotation")&&!reply.optString("rotation").contentEquals(rotation.getText()))
            rotation.setText(reply.optString("rotation"));
        if(reply.optBoolean("rotationChanged")){status.setText(reply.optString("rotation"));return;}
        boolean save=id.equals(saveId);
        if(save)saveId=null;
        if(id.equals(frameId)){
            frameId=null;
            // An idle TV may have no new frame. Keep the last picture without hiding user feedback.
            if("等待下一帧".equals(reply.optString("error"))&&image.getVisibility()==View.VISIBLE)return;
            if(reply.has("error")&&!"等待下一帧".equals(reply.optString("error")))showFrame(null);
        }
        if(id.equals(panelId)){
            panelId=null;
            if(reply.has("panel"))render(reply.optJSONObject("panel"));
            else clearPanel(reply.optString("error"));
            return;
        }
        if(reply.has("apps")){choose(reply.optJSONArray("apps"));return;}
        if(reply.optBoolean("requested")){status.setText("已请求启动，请查看画面");lastPanel=0;return;}
        if(reply.has("error")){status.setText(reply.optString("error"));return;}
        if(reply.optBoolean("connected")){
            if(!connected){
                setConnected(true);
                status.setText("已连接 · 屏幕共享"+(reply.optBoolean("capture")?"已开":"未开")+" · 遥控"+(reply.optBoolean("control")?"已开":"未开"));
                store(link);
                if(reply.optBoolean("capture")){previewing=true;preview.setText("暂停预览");}
                if(reply.optBoolean("control"))inspect();
            }
        }else if(reply.has("jpeg")){
            byte[] bytes=android.util.Base64.decode(reply.optString("jpeg"),2);
            showFrame(BitmapFactory.decodeByteArray(bytes,0,bytes.length));
            if(status.getText().toString().contains("等待下一帧"))status.setText("已收到电视画面");
            if(save){
                download=bytes;
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/jpeg")
                  .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"BoxAgent-"+System.currentTimeMillis()+".jpg"),3);}
                catch(ActivityNotFoundException e){status.setText("手机缺少文件保存器");download=null;}
            }
        }else {
            lastPanel=0;
            status.setText(reply.optBoolean("accepted")?"操作已接收，请查看画面":"电视未执行操作");
        }
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            long now=SystemClock.elapsedRealtime();
            if(relay!=null){
                if(!relay.ready){
                    if(connected){setConnected(false);clearPanel("");showFrame(null);}
                    if(!relay.status.contentEquals(status.getText()))status.setText(relay.status);
                }
                if(pending.values().removeIf(time->now-time>10000)){
                    if(!pending.containsKey(panelId))panelId=null;
                    clearPanel("");showFrame(null);
                    if(!pending.containsKey(frameId))frameId=null;
                    if(!pending.containsKey(saveId))saveId=null;
                    setConnected(false);
                    status.setText("电视未应答，请检查双方时间、网络和配对状态");
                }
                if(relay.ready&&(lastHello==0||now-lastHello>(connected?20000:5000))){
                    send("hello",null);lastHello=now;
                }
                if(connected&&(previewing||!signature.isEmpty())&&now-lastPanel>3500)inspect();
                if(connected&&previewing&&frameId==null&&saveId==null)frameId=send("frame",null);
            }
            handler.postDelayed(this,1200);
        }
    };
    private boolean touch(View v,MotionEvent event){
        if(image.getDrawable()==null||!previewing)return false;
        RectF bounds=new RectF(image.getDrawable().getBounds());
        image.getImageMatrix().mapRect(bounds);
        if(bounds.isEmpty())return false;
        float x=(event.getX()-bounds.left)/bounds.width(),y=(event.getY()-bounds.top)/bounds.height();
        if(x<0||x>1||y<0||y>1)return event.getAction()!=MotionEvent.ACTION_DOWN;
        if(event.getAction()==MotionEvent.ACTION_DOWN){
            // A swipe starting on the video belongs to the TV, not the surrounding list.
            v.getParent().requestDisallowInterceptTouchEvent(true);
            startX=x;startY=y;
        }
        if(event.getAction()==MotionEvent.ACTION_UP){
            Map<String,Float> coords=new HashMap<>();
            coords.put("x",startX);coords.put("y",startY);coords.put("endX",x);coords.put("endY",y);
            send(Math.hypot(x-startX,y-startY)<0.025?"tap":"swipe",coords);
        }
        return true;
    }
    @Override protected void onResume(){super.onResume();connect();handler.removeCallbacks(tick);tick.run();}
    @Override protected void onStop(){handler.removeCallbacks(tick);disconnect();super.onStop();}
}
