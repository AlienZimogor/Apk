import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;
import android.os.Process;
import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Paths;

public class MfrcClient {
    static final String DESC = "vendor.mediatek.hardware.gpuserv.IGpuService";

    public static void main(String[] a) throws Exception {
        String pkg = a.length > 0 ? a[0] : "com.HoYoverse.hkrpgoversea";
        int fps = a.length > 1 ? Integer.parseInt(a[1]) : 120;
        Method gs = Class.forName("android.os.ServiceManager").getMethod("getService", String.class);
        IBinder b = (IBinder) gs.invoke(null, DESC + "/default");
        if (b == null) { System.out.println("ERR: service not found"); return; }
        int gpid = -1;
        for (int i = 0; i < 150 && gpid < 0; i++) { gpid = pidOf(pkg); if (gpid < 0) Thread.sleep(2000); }
        if (gpid < 0) { System.out.println("ERR: game not running"); return; }
        System.out.println("gamePid=" + gpid);
        byte[] lic = Files.readAllBytes(Paths.get("/vendor/etc/license_mtk"));
        int tid = myTid();
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        d.writeInterfaceToken(DESC);
        int s = d.dataPosition();
        d.writeInt(0);                      // placeholder длины, как в writeToParcel
        d.writeInt(Process.myPid());
        d.writeInt(tid);
        d.writeInt(tid);
        d.writeString(""); d.writeString(""); d.writeString("");  // cookie/featureName/packageName
        d.writeByteArray(new byte[0]);      // featureCode
        d.writeByteArray(lic);              // featureLicense (268 байт)
        d.writeStrongBinder(new Binder());  // clientDeathListener — живой binder, чего не мог service call
        d.writeInt(0); d.writeInt(0);       // featureReq/featureInst
        int e = d.dataPosition();
        d.setDataPosition(s); d.writeInt(e - s); d.setDataPosition(e);
        b.transact(1, d, r, 0);             // Init
        r.readException();
        int res = r.readInt();
        int pres = r.readInt();
        String cookie = null;
        if (pres != 0) { r.readInt(); r.readInt(); r.readInt(); r.readInt(); cookie = r.readString(); }
        System.out.println("init res=" + res + " cookie=" + cookie);
        r.recycle(); d.recycle();
        if (res != 0 || cookie == null) { System.out.println("ERR: init failed"); return; }
        System.out.println("enable=" + call(b, cookie, gpid, 4, 7));    // EnableFeature MFRC_RUNTIME_BIT
        System.out.println("fps="    + call(b, cookie, gpid, fps, 11)); // SetTargetFPS
        System.out.println("status=" + call(b, cookie, gpid, 4, 13));   // 2 = ON
        Thread.sleep(Long.MAX_VALUE);       // держим сессию и death-listener живыми
    }

    static int call(IBinder b, String c, int pid, int v, int code) {
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        d.writeInterfaceToken(DESC); d.writeString(c); d.writeInt(pid); d.writeInt(v);
        try { b.transact(code, d, r, 0); r.readException(); return r.readInt(); }
        catch (Exception ex) { return -999; }
        finally { r.recycle(); d.recycle(); }
    }

    static int myTid() throws Exception {
        return (Integer) Class.forName("android.os.Process").getMethod("myTid").invoke(null);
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
