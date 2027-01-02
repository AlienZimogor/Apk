package com.mfrc.enabler;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.util.Log;
import android.view.View;
import android.widget.*;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;

public class MainActivity extends Activity {
    static final String D = "vendor.mediatek.hardware.gpuserv.IGpuService";
    static final IBinder DEATH = new Binder();
    static TextView tv; static EditText pkgBox, fpsBox;
    static IBinder svc; static String cookie; static File base;
    static volatile int lastPid = -1, fps = 120;
    static volatile String pkg = "com.HoYoverse.hkrpgoversea";

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        base = getFilesDir();
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        pkgBox = new EditText(this); pkgBox.setText(pkg);
        fpsBox = new EditText(this); fpsBox.setText("120");
        Button go = new Button(this); go.setText("APPLY");
        tv = new TextView(this); tv.setTextSize(12);
        ScrollView sc = new ScrollView(this); sc.addView(tv);
        root.addView(pkgBox); root.addView(fpsBox); root.addView(go); root.addView(sc);
        setContentView(root);
        go.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            pkg = pkgBox.getText().toString().trim();
            try { fps = Integer.parseInt(fpsBox.getText().toString().trim()); } catch (Exception e) { fps = 120; }
            cookie = null; lastPid = -1; say("re-apply " + pkg + " fps=" + fps);
        }});
        try { startForegroundService(new Intent(this, KeepAlive.class)); } catch (Throwable t) { say("fgs " + t); }
        new Thread(new Runnable() { public void run() { loop(); } }).start();
    }

    static void say(final String s) {
        Log.i("MFRC", s);
        if (tv != null) tv.post(new Runnable() { public void run() { tv.append(s + "\n"); } });
    }

    static void loop() {
        while (true) {
            try {
                if (svc == null) {
                    Method gs = Class.forName("android.os.ServiceManager").getMethod("getService", String.class);
                    svc = (IBinder) gs.invoke(null, D + "/default");
                    if (svc == null) { say("ERR: gpuserv не виден приложению (SELinux)"); Thread.sleep(10000); continue; }
                    say("service ok");
                }
                if (cookie == null) {
                    byte[] lic = lic();
                    if (lic == null) { say("ERR: нет license_mtk в " + base); Thread.sleep(10000); continue; }
                    say("license=" + lic.length);
                    init(lic);
                    if (cookie == null) { Thread.sleep(10000); continue; }
                }
                int p = pid();
                if (p > 0 && p != lastPid) {
                    lastPid = p;
                    say("pid=" + p + " enable=" + call(cookie, p, 4, 7)
                        + " fps=" + call(cookie, p, fps, 11) + " status=" + call(cookie, p, 4, 13));
                }
                Thread.sleep(2000);
            } catch (Throwable t) {
                say("ERR " + t);
                try { Thread.sleep(8000); } catch (Exception ignored) {}
            }
        }
    }

    static void init(byte[] lic) throws Exception {
        int tid = (Integer) Class.forName("android.os.Process").getMethod("myTid").invoke(null);
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        d.writeInterfaceToken(D);
        int s = d.dataPosition();
        d.writeInt(0);
        d.writeInt(Process.myPid()); d.writeInt(tid); d.writeInt(tid);
        d.writeString(""); d.writeString(""); d.writeString("");
        d.writeByteArray(new byte[0]);
        d.writeByteArray(lic);
        d.writeStrongBinder(DEATH);
        d.writeInt(0); d.writeInt(0);
        int e = d.dataPosition();
        d.setDataPosition(s); d.writeInt(e - s); d.setDataPosition(e);
        svc.transact(1, d, r, 0);
        r.readException();
        int res = r.readInt(), pres = r.readInt();
        if (pres != 0) { r.readInt(); r.readInt(); r.readInt(); r.readInt(); cookie = r.readString(); }
        say("init res=" + res + " cookie=" + cookie);
        r.recycle(); d.recycle();
    }

    static int call(String c, int pid, int v, int code) {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        d.writeInterfaceToken(D); d.writeString(c); d.writeInt(pid); d.writeInt(v);
        try { svc.transact(code, d, r, 0); r.readException(); return r.readInt(); }
        catch (Exception ex) { say("call" + code + " " + ex); return -999; }
        finally { r.recycle(); d.recycle(); }
    }

    static byte[] lic() {
        for (String p : new String[]{ new File(base, "license_mtk").getPath(), "/vendor/etc/license_mtk" })
            try { File f = new File(p); if (f.canRead()) return Files.readAllBytes(f.toPath()); } catch (Exception ignored) {}
        return null;
    }

    static int pid() {
        try { return Integer.parseInt(new String(Files.readAllBytes(new File(base, "pid.txt").toPath())).trim()); }
        catch (Exception e) { return -1; }
    }

    public static class KeepAlive extends Service {
        public IBinder onBind(Intent i) { return null; }
        public int onStartCommand(Intent i, int f, int id) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel("m", "MFRC", NotificationManager.IMPORTANCE_LOW));
            startForeground(1, new Notification.Builder(this, "m")
                .setContentTitle("MFRC session").setSmallIcon(android.R.drawable.ic_menu_manage).build());
            return START_STICKY;
        }
    }
}
