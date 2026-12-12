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
    private long lastHello;

    private float startX,startY;
    private int dp(int size){return (int)(size*getResources().getDisplayMetrics().density);}
    private Button button(LinearLayout parent,String title,View.OnClickListener listener){
        Button button=new Button(this);
        button.setText(title);
        button.setOnClickListener(listener);
        parent.addView(button,new LinearLayout.LayoutParams(0,-2,1));
        return button;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout line=new LinearLayout(this);
        parent.addView(line,new LinearLayout.LayoutParams(-1,-2));
        return line;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(14),dp(18),dp(14),dp(12));
        page.setBackgroundColor(0xff102820);
        TextView title=new TextView(this);
        title.setText("BoxAgent  ·  手机遥控");
        title.setTextSize(24);
        title.setTextColor(0xffa4f3be);
        page.addView(title);
        status=new TextView(this);
        status.setText("在电视端选择「手机扫码遥控」，再扫描专用二维码。");
        status.setTextSize(15);
        status.setPadding(0,dp(12),0,dp(12));
        page.addView(status);
        LinearLayout top=row(page);
        button(top,"扫码连接",v->scan());
        button(top,"忘记设备",v->{disconnect();store(null);link=null;status.setText("本机已忘记，请在电视端关闭遥控以撤销密钥");});
        image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setBackgroundColor(0xff091410);
        image.setOnTouchListener(this::touch);
        page.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=row(page);
        preview=button(actions,"开启预览",v->{
            if(!connected){status.setText("请先扫码连接");return;}
            previewing=!previewing;
            preview.setText(previewing?"暂停预览":"开启预览");
        });
        button(actions,"截图保存",v->{if(saveId==null)saveId=send("frame",null);});
        LinearLayout nav=row(page);
        button(nav,"返回",v->send("back",null));
        button(nav,"主页",v->send("home",null));
        button(nav,"最近应用",v->send("recent",null));
        button(nav,"输入",v->{
            EditText field=new EditText(this);
            new AlertDialog.Builder(this).setTitle("发送到电视当前输入框").setView(field)
               .setPositiveButton("发送",(d,w)->send("text",Collections.singletonMap("text",field.getText().toString())))
               .setNegativeButton("取消",null).show();
        });
        button(row(page),"切换到机顶盒模式",v->{
            getSharedPreferences("box",0).edit().putString("role","tv").putBoolean("enabled",true).apply();
            startActivity(new Intent(this,Main.class));finish();
        });
        setContentView(page);
        try{link=new Vault(this).load().optString("$phone",null);}catch(Exception e){status.setText("读取配对失败，请重新扫码");}
    }

    private void store(String value){
        try{
            Vault vault=new Vault(this);
            JSONObject config=vault.load();
            if(value==null)config.remove("$phone");else config.put("$phone",value);
            vault.save(config);
        }catch(Exception e){status.setText("保存配对信息失败");}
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
        generation++;
        if(relay!=null)relay.close();
        relay=null;connected=false;previewing=false;lastHello=0;
        preview.setText("开启预览");
        pending.clear();saveId=null;frameId=null;image.setImageDrawable(null);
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
        boolean save=id.equals(saveId);
        if(save)saveId=null;
        if(id.equals(frameId))frameId=null;
        if(reply.has("error")){status.setText(reply.optString("error"));return;}
        if(reply.optBoolean("connected")){
            if(!connected){
                connected=true;
                status.setText("已连接 · 屏幕共享"+(reply.optBoolean("capture")?"已开":"未开")+" · 遥控"+(reply.optBoolean("control")?"已开":"未开"));
                store(link);
            }
        }else if(reply.has("jpeg")){
            byte[] bytes=android.util.Base64.decode(reply.optString("jpeg"),2);
            image.setImageBitmap(BitmapFactory.decodeByteArray(bytes,0,bytes.length));
            status.setText("已收到电视画面");
            if(save){
                download=bytes;
                try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("image/jpeg")
                  .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"BoxAgent-"+System.currentTimeMillis()+".jpg"),3);}
                catch(ActivityNotFoundException e){status.setText("手机缺少文件保存器");download=null;}
            }
        }else status.setText(reply.optBoolean("accepted")?"电视已接收操作":"电视未执行操作");
    }
    private final Runnable tick=new Runnable(){
        public void run(){
            long now=SystemClock.elapsedRealtime();
            if(relay!=null){
                if(!relay.ready){connected=false;status.setText(relay.status);}
                if(pending.values().removeIf(time->now-time>10000)){
                    if(!pending.containsKey(frameId))frameId=null;
                    if(!pending.containsKey(saveId))saveId=null;
                    connected=false;
                    status.setText("电视未应答，请检查双方时间、网络和配对状态");
                }
                if(relay.ready&&(lastHello==0||now-lastHello>(connected?20000:5000))){
                    send("hello",null);lastHello=now;
                }
                if(connected&&previewing&&frameId==null&&saveId==null)frameId=send("frame",null);
            }
            handler.postDelayed(this,1200);
        }
    };
    private boolean touch(View v,MotionEvent event){
        if(image.getDrawable()==null||!previewing)return false;
        RectF bounds=new RectF(image.getDrawable().getBounds());
        image.getImageMatrix().mapRect(bounds);
        float x=(event.getX()-bounds.left)/bounds.width(),y=(event.getY()-bounds.top)/bounds.height();
        if(x<0||x>1||y<0||y>1)return event.getAction()!=MotionEvent.ACTION_DOWN;
        if(event.getAction()==MotionEvent.ACTION_DOWN){startX=x;startY=y;}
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
