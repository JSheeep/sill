package dev.cleanlauncher.bar;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import java.io.OutputStream;
import java.security.MessageDigest;
import org.json.JSONObject;

/**
 * Updates from the project's GitHub page. latest.json says which version is newest and where it is.
 * Android itself refuses an update that isn't signed with the same key as the installed app.
 */
public class Updater extends BroadcastReceiver {
    static final String HOME = "https://raw.githubusercontent.com/JSheeep/sill/main/";
    private static JSONObject found;
    private static java.lang.ref.WeakReference<Page> asked = new java.lang.ref.WeakReference<Page>(null);

    static String name(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName; } catch (PackageManager.NameNotFoundException e) { return ""; } }
    private static int code(Context c) { try { return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode; } catch (PackageManager.NameNotFoundException e) { return Integer.MAX_VALUE; } }

    /** "new 1.2", "same" or "offline". Slow: never on the main thread. */
    static synchronized String check(Context c) {
        try {
            JSONObject o = new JSONObject(new String(Data.bytes(c, HOME + "latest.json?" + System.currentTimeMillis() / 60000), "UTF-8"));
            found = o.getInt("code") > code(c) && Logic.apk(o.getString("file")) ? o : null;
            Log.add("UPDATE newest is " + o.optString("name"));
            return found == null ? "same" : "new " + found.getString("name");
        } catch (Exception e) { Log.add("UPDATE " + e.getClass().getSimpleName()); return "offline"; }
    }
    /** Downloads what check() found and hands it to Android. Returns "" or what went wrong. */
    static synchronized String install(Context c, Page page) {
        if (found == null) return "failed";
        try {
            byte[] apk = Data.bytes(c, HOME + found.getString("file"));
            StringBuilder h = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-256").digest(apk)) h.append(String.format(java.util.Locale.US, "%02x", b & 255));
            if (!h.toString().equals(found.getString("sha256"))) { Log.add("UPDATE file does not match"); return "failed"; }
            asked = new java.lang.ref.WeakReference<Page>(page);
            PackageInstaller in = c.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            p.setAppPackageName(c.getPackageName());
            try { p.getClass().getMethod("setRequireUserAction", int.class).invoke(p, 2); } catch (Exception older) { }
            int id = in.createSession(p);
            PackageInstaller.Session s = in.openSession(id);
            try {
                OutputStream w = s.openWrite("sill", 0, apk.length); w.write(apk); s.fsync(w); w.close();
                Intent i = new Intent(c, Updater.class).setAction("dev.cleanlauncher.bar.INSTALLED");
                s.commit(PendingIntent.getBroadcast(c, id, i, PendingIntent.FLAG_UPDATE_CURRENT | 0x02000000).getIntentSender()); // Android fills in the result
            } catch (Exception e) { s.abandon(); throw e; } finally { s.close(); }
            Log.add("UPDATE handed over"); return "";
        } catch (Exception e) { Log.add("UPDATE " + e); return "failed"; }
    }

    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) { Log.add("UPDATED to " + name(c)); return; }
        int r = i.getIntExtra(PackageInstaller.EXTRA_STATUS, -99);
        Log.add("UPDATE result " + r + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        Page p = asked.get();
        if (r == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (p != null) p.js("window.updated&&updated('ask')");
            if (ask != null) try { (Bar.live != null ? Bar.live : c).startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); } catch (RuntimeException e) { Log.add("UPDATE " + e); }
        } else if (r != PackageInstaller.STATUS_SUCCESS && p != null) p.js("window.updated&&updated('" + (r == PackageInstaller.STATUS_FAILURE_ABORTED ? "stopped" : "failed") + "')");
    }
}
