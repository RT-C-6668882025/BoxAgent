package io.boxagent;
import android.content.*;
import android.graphics.*;
import android.hardware.display.*;
import android.media.*;
import android.media.projection.MediaProjection;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import java.io.*;
import java.nio.ByteBuffer;
final class Capture {
 private static MediaProjection projection;private static VirtualDisplay display;private static ImageReader reader;private static HandlerThread thread;private static int width,height;
 static synchronized boolean active(){return projection!=null&&display!=null;}
 static synchronized void begin(Context c,MediaProjection mp){
  stop();projection=mp;DisplayMetrics dm=new DisplayMetrics();c.getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(dm);
  double scale=Math.min(1,960.0/Math.max(dm.widthPixels,dm.heightPixels));width=Math.max(2,(int)(dm.widthPixels*scale));height=Math.max(2,(int)(dm.heightPixels*scale));
  thread=new HandlerThread("box-capture");thread.start();Handler h=new Handler(thread.getLooper());
  try{mp.registerCallback(new MediaProjection.Callback(){public void onStop(){synchronized(Capture.class){if(projection==mp)stop();}}},h);
   reader=ImageReader.newInstance(width,height,PixelFormat.RGBA_8888,2);
   display=mp.createVirtualDisplay("BoxAgent",width,height,dm.densityDpi,DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,h);
   if(display==null)throw new IllegalStateException();
  }catch(RuntimeException e){stop();throw e;}
 }
 static synchronized byte[] frame()throws Exception{
  if(!active())throw new LanHttp.Failure(409,"请在电视上授权屏幕共享");
  try(Image image=reader.acquireLatestImage()){if(image==null)throw new LanHttp.Failure(409,"等待下一帧");
   Image.Plane plane=image.getPlanes()[0];int stride=plane.getRowStride()/plane.getPixelStride();
   Bitmap padded=Bitmap.createBitmap(stride,height,Bitmap.Config.ARGB_8888),crop=null;
   try{ByteBuffer buffer=plane.getBuffer();padded.copyPixelsFromBuffer(buffer);crop=Bitmap.createBitmap(padded,0,0,width,height);ByteArrayOutputStream out=new ByteArrayOutputStream();crop.compress(Bitmap.CompressFormat.JPEG,75,out);return out.toByteArray();}
   finally{if(crop!=null&&crop!=padded)crop.recycle();padded.recycle();}
  }
 }
 static synchronized void stop(){MediaProjection mp=projection;projection=null;if(display!=null){display.release();display=null;}if(reader!=null){reader.close();reader=null;}if(mp!=null)mp.stop();if(thread!=null){thread.quitSafely();thread=null;}}
}
