package io.boxagent;

import android.app.Activity;
import android.content.Intent;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

public final class Scan extends Activity implements SurfaceHolder.Callback {
    private Camera camera;
    private SurfaceView preview;
    private TextView hint;
    private boolean active;

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        FrameLayout layout=new FrameLayout(this);
        preview=new SurfaceView(this);
        layout.addView(preview);
        hint=new TextView(this);
        hint.setText("对准电视上的手机遥控配对码");
        hint.setTextSize(18);
        hint.setGravity(Gravity.CENTER);
        hint.setBackgroundColor(0xcc102820);
        hint.setPadding(20,40,20,40);
        layout.addView(hint,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        setContentView(layout);
        preview.getHolder().addCallback(this);
    }

    private void open(){
        if(!active||camera!=null||!preview.getHolder().getSurface().isValid())return;
        try{
            camera=Camera.open();
            Camera.Parameters params=camera.getParameters();
            Camera.Size best=null;
            for(Camera.Size size:params.getSupportedPreviewSizes()){
                if(size.width<=1280&&(best==null||size.width>best.width))best=size;
            }
            if(best!=null)params.setPreviewSize(best.width,best.height);
            if(params.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))
                params.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            camera.setParameters(params);
            camera.setDisplayOrientation(90);
            camera.setPreviewDisplay(preview.getHolder());
            camera.startPreview();
            camera.setOneShotPreviewCallback(this::decode);
        }catch(Exception e){release();hint.setText("无法打开相机，请检查相机权限后返回重试");}
    }

    private void decode(byte[] data,Camera source){
        if(camera!=source||!active)return;
        Camera.Size size=source.getParameters().getPreviewSize();
        try{
            PlanarYUVLuminanceSource luma=new PlanarYUVLuminanceSource(data,size.width,size.height,0,0,size.width,size.height,false);
            String code=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(luma))).getText();
            new LinkCipher(code);
            setResult(RESULT_OK,new Intent().putExtra("link",code));
            finish();
            return;
        }catch(ReaderException ignored){}
        catch(Exception e){hint.setText("请在电视 BoxAgent 点「手机扫码遥控」，再扫新码");}
        preview.postDelayed(()->{if(active&&camera==source)camera.setOneShotPreviewCallback(this::decode);},180);
    }
    private void release(){
        if(camera!=null){camera.release();camera=null;}
    }
    public void surfaceCreated(SurfaceHolder holder){open();}
    public void surfaceDestroyed(SurfaceHolder holder){release();}
    public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
    @Override protected void onResume(){super.onResume();active=true;open();}
    @Override protected void onPause(){active=false;release();super.onPause();}
}
