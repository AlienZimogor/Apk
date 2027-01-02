import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import android.util.Log;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;

public class MfrcClient {
    static final String D = "vendor.mediatek.hardware.gpuserv.IGpuService";
    static final String T = "MFRC_CLIENT";
    static volatile boolean done = false;

    static void say(String s) { System.out.println(s); System.out.flush(); Log.i(T, s); }

    public static void main(String[] a) throws Exception {
        String pkg = a.length > 0 ? a[0] : "com.HoYoverse.hkrpgoversea";
        int fps = a.length > 1 ? Integer.parseInt(a[1]) : 120;
        say("v2 start pid=" + Process.myPid());
        Method gs = Class.forName("android.os.ServiceManager").getMethod("getService", String.class);
        IBinder b = (IBinder) gs.invoke(null, D + "/default");
        if (b == null) { say("ERR no service"); return; }
        say("service ok");
        int gpid = -1;
        for (int i = 0; i < 150 && gpid < 0; i++) { gpid = pidOf(pkg); if (gpid < 0) Thread.sleep(2000); }
        if (gpid < 0) { say("ERR no game"); return; }
        say("gamePid=" + gpid);
        byte[] lic = Files.readAllBytes(Paths.get("/vendor/etc/license_mtk"));
        say("lic=" + lic.length);
        int tid = (Integer) Class.forName("android.os.Process").getMethod("myTid").invoke(null);
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        d.writeInterfaceToken(D);
        int s = d.dataPosition();
        d.writeInt(0);
        d.writeInt(Process.myPid()); d.writeInt(tid); d.writeInt(tid);
        d.writeString(""); d.writeString(""); d.writeString("");
        d.writeByteArray(new byte[0]);
        d.writeByteArray(lic);
        d.writeStrongBinder(new Binder());
        d.writeInt(0); d.writeInt(0);
        int e = d.dataPosition();
        d.setDataPosition(s); d.writeInt(e - s); d.setDataPosition(e);
        say("parcel len=" + (e - s) + " transact Init...");
        Thread w = new Thread() { public void run() {
            try { Thread.sleep(15000); if (!done) { say("TIMEOUT Init hung 15s"); Runtime.getRuntime().halt(3); } }
            catch (Exception ignore) {}
        } };
        w.setDaemon(true); w.start();
        boolean ok = b.transact(1, d, r, 0);
        done = true;
        say("transact ok=" + ok);
        r.readException();
        int res = r.readInt(), pres = r.readInt();
        String cookie = null;
        if (pres != 0) { r.readInt(); r.readInt(); r.readInt(); r.readInt(); cookie = r.readString(); }
        say("init res=" + res + " cookie=" + cookie);
        r.recycle(); d.recycle();
        if (res != 0 || cookie == null) { say("ERR init failed"); return; }
        say("enable=" + call(b, cookie, gpid, 4, 7));
        say("fps=" + call(b, cookie, gpid, fps, 11));
        say("status=" + call(b, cookie, gpid, 4, 13));
        while (true) { Thread.sleep(60000); say("alive"); }
    }

    static int call(IBinder b, String c, int pid, int v, int code) {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        d.writeInterfaceToken(D); d.writeString(c); d.writeInt(pid); d.writeInt(v);
        try { b.transact(code, d, r, 0); r.readException(); return r.readInt(); }
        catch (Exception ex) { say("call " + code + " ex=" + ex); return -999; }
        finally { r.recycle(); d.recycle(); }
    }

    static int pidOf(String pkg) {
        File[] ps = new File("/proc").listFiles();
        if (ps == null) return -1;
        for (File p : ps) {
            if (!p.getName().matches("\\d+")) continue;
            try {
                String cmd = new String(Files.readAllBytes(Paths.get(p.getPath(), "cmdline"))).trim();
                if (cmd.equals(pkg)) return Integer.parseInt(p.getName());
            } catch (Exception ignore) {}
        }
        return -1;
    }
}
