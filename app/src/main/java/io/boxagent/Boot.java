package io.boxagent;
import android.content.*;
public final class Boot extends BroadcastReceiver {
 public void onReceive(Context c, Intent i) {
  if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()) && c.getSharedPreferences("box",0).getBoolean("enabled",false))
   c.startForegroundService(new Intent(c,RuntimeService.class));
 }
}
