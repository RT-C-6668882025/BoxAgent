package io.boxagent;

import android.app.AppOpsManager;
import android.app.admin.DevicePolicyManager;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import org.json.JSONObject;

final class SystemAccess {
    private static volatile String identity = "未执行";
    private static Process probe;
    private static final String TIMEOUT = Settings.System.SCREEN_OFF_TIMEOUT;
    private static final String BACKUP = "timeoutBeforeTest";

    static String executable() {
        for (String path : new String[]{"/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su", "/vendor/bin/su"}) {
            File file = new File(path);
            if (file.isFile() && file.canExecute()) return path;
        }
        return "";
    }

    static boolean verified(int exit, String output) {
        return exit == 0 && output.trim().matches("uid=0(?:\\(root\\))?(?:\\s.*)?");
    }

    static synchronized void cancel() {
        if (probe != null) {
            probe.destroyForcibly();
            probe = null;
            identity = "已取消";
        }
    }

    static void verifyRoot() {
        final Process child;
        synchronized (SystemAccess.class) {
            if (probe != null) return;
            String path = executable();
            if (path.isEmpty()) { identity = "常用路径未发现可执行 su"; return; }
            try {
                child = new ProcessBuilder(path, "-c", "/system/bin/id").redirectErrorStream(true).start();
                probe = child;
                identity = "等待设备授权";
            } catch (Exception e) {
                identity = "无法启动 su · " + e.getClass().getSimpleName();
                return;
            }
        }
        String result;
        try {
            if (!child.waitFor(20, TimeUnit.SECONDS)) {
                result = "授权超时";
            } else {
                int exit = child.exitValue();
                String output = new String(BoxApi.limited(child.getInputStream(), 4096), StandardCharsets.UTF_8).trim();
                result = (verified(exit, output) ? "本次已验证 UID 0" : "未确认 Root")
                    + " · exit=" + exit + " · " + output.substring(0, Math.min(180, output.length()));
            }
        } catch (Exception e) {
            result = "身份检查失败 · " + e.getClass().getSimpleName();
        } finally {
            if (child.isAlive()) child.destroyForcibly();
        }
        synchronized (SystemAccess.class) {
            if (probe == child) { identity = result; probe = null; }
        }
    }

    static Intent settings(Context c, String type) {
        String action;
        switch (type) {
            case "write": action = Settings.ACTION_MANAGE_WRITE_SETTINGS; break;
            case "install": action = Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES; break;
            case "developer": return new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS);
            case "general": return new Intent(Settings.ACTION_SETTINGS);
            case "special": return new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS);
            case "usage": return new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            default: throw new IllegalArgumentException();
        }
        return new Intent(action, Uri.parse("package:" + c.getPackageName()));
    }

    static JSONObject report(Context c) throws Exception {
        JSONObject data = new JSONObject();
        String pkg = c.getPackageName();
        int uid = android.os.Process.myUid();
        data.put("应用 UID", uid).put("固件", android.os.Build.DISPLAY);
        String path = executable();
        data.put("su 路径", path.isEmpty() ? "常用路径未发现" : path);
        data.put("最近一次 su 身份核验", identity);
        int adb = Settings.Global.getInt(c.getContentResolver(), Settings.Global.ADB_ENABLED, -1);
        data.put("ADB 调试开关", adb == 1 ? "开启，未核验连接" : adb == 0 ? "关闭" : "不可读");
        try {
            c.getPackageManager().getPackageInfo("moe.shizuku.privileged.api", 0);
            data.put("Shizuku", "已安装，未连接");
        } catch (PackageManager.NameNotFoundException e) { data.put("Shizuku", "未检测到"); }
        try {
            Process command = new ProcessBuilder("/system/bin/getenforce").start();
            try {
                if (command.waitFor(1, TimeUnit.SECONDS) && command.exitValue() == 0)
                    data.put("SELinux", new String(BoxApi.limited(command.getInputStream(), 128), StandardCharsets.UTF_8).trim());
            } finally { if (command.isAlive()) command.destroyForcibly(); }
        } catch (Exception ignored) {}
        if (!data.has("SELinux")) data.put("SELinux", "无法读取");
        data.put("设备所有者", c.getSystemService(DevicePolicyManager.class).isDeviceOwnerApp(pkg));
        data.put("修改系统设置", Settings.System.canWrite(c));
        data.put("请求安装应用", c.getPackageManager().canRequestPackageInstalls());
        data.put("使用情况访问", c.getSystemService(AppOpsManager.class).checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS, uid, pkg) == AppOpsManager.MODE_ALLOWED);
        for (String permission : new String[]{"WRITE_SECURE_SETTINGS","INSTALL_PACKAGES","DELETE_PACKAGES","REBOOT"})
            data.put(permission, c.checkSelfPermission("android.permission." + permission) == PackageManager.PERMISSION_GRANTED);
        data.put("休眠超时（毫秒）", Settings.System.getInt(c.getContentResolver(), TIMEOUT, -1));
        data.put("待恢复的系统设置", c.getSharedPreferences("systemBackup",0).contains(BACKUP));
        return data;
    }

    static synchronized String test(Context c, boolean restoreOnly) throws Exception {
        ContentResolver resolver = c.getContentResolver();
        SharedPreferences backup = c.getSharedPreferences("systemBackup", 0);
        if (!Settings.System.canWrite(c)) throw new LanHttp.Failure(403,"请先在电视上允许修改系统设置");
        if (backup.contains(BACKUP)) {
            restore(resolver, backup);
            return "已回读确认恢复原值";
        }
        if (restoreOnly) return "没有待恢复的设置";
        int original = Settings.System.getInt(resolver,TIMEOUT);
        int trial = original == 120000 ? 180000 : 120000;
        if (!backup.edit().putInt(BACKUP,original).putInt("trial",trial).commit())
            throw new LanHttp.Failure(500,"备份未保存，测试已停止");
        boolean readBack;
        try {
            readBack = Settings.System.putInt(resolver,TIMEOUT,trial)
                && Settings.System.getInt(resolver,TIMEOUT) == trial;
        } finally {
            restore(resolver,backup);
        }
        return (readBack ? "写入并回读成功" : "未验证写入") + "，已恢复 " + original + " 毫秒";
    }

    private static void restore(ContentResolver resolver, SharedPreferences backup) throws Exception {
        int original = backup.getInt(BACKUP,0);
        int current = Settings.System.getInt(resolver,TIMEOUT);
        if (current != original && current != backup.getInt("trial",-1))
            throw new LanHttp.Failure(409,"设置已由其他来源改变，保留当前值。备份原值为 " + original + " 毫秒");
        if (current != original && (!Settings.System.putInt(resolver,TIMEOUT,original)
                || Settings.System.getInt(resolver,TIMEOUT) != original))
            throw new LanHttp.Failure(500,"恢复未确认，请重试恢复");
        if (!backup.edit().clear().commit()) throw new LanHttp.Failure(500,"原值已恢复，备份清理失败");
    }
}
