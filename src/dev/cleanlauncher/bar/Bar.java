package dev.cleanlauncher.bar;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ResolveInfo;
import android.graphics.PixelFormat;
import android.media.session.MediaController;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Catches Home and draws the bar over whatever is playing. */
public class Bar extends AccessibilityService implements Page.Host, Remote.Out {
    static final String GOOGLE = "com.google.android.apps.tv.launcherx", GOOGLE_OLD = "com.google.android.tvlauncher";
    static volatile Bar live;
    /** front: on screen now. last: the newest real app (not settings or the store). before: the one ahead of that. */
    static volatile String front = "", last = "", before = "";
    static volatile long sleepAt;
    /** True after choosing Google TV home, until Home is pressed or another app opens. */
    static volatile boolean allowGoogle;
    /** The next spare button pressed is being given a job. */
    static volatile boolean learning;
    private static volatile JSONObject keys = new JSONObject();
    /** Apps, newest first, and what each was last playing. */
    private static final List<String> recent = new ArrayList<String>();
    private static final Map<String, JSONObject> seen = new java.util.concurrent.ConcurrentHashMap<String, JSONObject>();
    private static final Set<String> playing = new HashSet<String>();

    private final Handler h = new Handler();
    private final Set<Integer> held = new HashSet<Integer>();
    private WindowManager wm;
    private FrameLayout root;
    private Page page;
    private Remote remote;
    private boolean open;

    // ---- which app was on before ----
    static String previous(Context c) { return front.equals(last) ? before : last; }
    static boolean wasPlaying(String p) { synchronized (playing) { return playing.contains(p); } }
    /** Called just before the bar opens something else. */
    static void left(Context c) {
        MediaController m = Media.of(c, front);
        synchronized (playing) { if (m != null && Media.state(m) == Logic.PLAYING) playing.add(front); else playing.remove(front); }
    }

    @Override protected void onServiceConnected() {
        live = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        remote = new Remote(this);
        long up = SystemClock.elapsedRealtime() / 1000;
        Log.add("STARTED, TV on for " + up + "s");
        make();
        IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_OFF); f.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screen, f);
        loadKeys(this); remembered(); h.postDelayed(watch, 20000);
        if (up < 180) { home(); h.postDelayed(wake, 5000); }
    }
    @Override public boolean onUnbind(Intent i) { stop(); return super.onUnbind(i); }
    @Override public void onDestroy() { stop(); super.onDestroy(); }
    @Override public void onInterrupt() { }
    private void stop() {
        if (live == null) return;
        live = null; cancelNap(); open = false; h.removeCallbacksAndMessages(null);
        try { unregisterReceiver(screen); } catch (RuntimeException ignored) { }
        if (root != null) { try { wm.removeView(root); } catch (RuntimeException ignored) { } page.destroy(); root = null; }
    }

    /** The bar waits, loaded and invisible, so Home can show it at once. */
    private void make() {
        root = new FrameLayout(this);
        page = new Page(this, true, this);
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));
        root.setVisibility(View.GONE);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT);
        p.setTitle("Clean Launcher bar");
        try { wm.addView(root, p); } catch (RuntimeException e) { Log.add("BAR WINDOW FAILED " + e); root = null; }
        page.readAll();
    }

    // ---- buttons ----
    @Override protected boolean onKeyEvent(KeyEvent e) {
        int c = e.getKeyCode();
        String k = Remote.name(c);
        if (e.getAction() == KeyEvent.ACTION_UP) {
            boolean mine = held.remove(c);
            if (mine && c == KeyEvent.KEYCODE_HOME) releasedHome();
            if (mine && k != null) remote.up(k);
            return mine;
        }
        if (e.getRepeatCount() > 0) return held.contains(c);
        if (c == KeyEvent.KEYCODE_HOME) { held.add(c); pressedHome(); return true; }
        if (Logic.spare(c)) {
            if (open && learning) { held.add(c); page.js("learned(" + c + ",'" + KeyEvent.keyCodeToString(c) + "')"); return true; }
            String job = keys.optString("" + c);
            if (job.isEmpty()) return false;
            held.add(c); job(job);
            return true;
        }
        if (!open || k == null) return false;
        held.add(c); remote.down(k);
        return true;
    }
    @Override public void key(String k) { if (open) page.key(k); }

    /** The bar opens the moment Home goes down. Keep holding and your last apps come up as cards. */
    private boolean tapPending;
    private final Runnable holdHome = new Runnable() {
        @Override public void run() {
            tapPending = false;
            capture();
            if (recent.size() < 2 || root == null || !page.ready) return;
            Log.add("HOME held");
            if (!open) { open = true; page.js("show(" + page.light(0) + ")"); root.setVisibility(View.VISIBLE); }
            page.js("cards(" + cards() + ")");
        }
    };
    private void pressedHome() {
        boolean google = allowGoogle;
        allowGoogle = false; tapPending = open;
        h.removeCallbacks(holdHome); h.postDelayed(holdHome, 600);
        if (open) return;
        // The full-screen page is only for when no app is running: after a restart, or backing out of an app.
        boolean over = !Home.showing && !google && root != null && page.ready;
        Log.add("HOME in " + front + (over ? " -> bar" : " -> home page"));
        if (over) show(System.currentTimeMillis()); else home();
    }
    private void releasedHome() {
        h.removeCallbacks(holdHome);
        if (tapPending && open) page.key("home");
        tapPending = false;
    }

    private final Runnable refresh = new Runnable() { @Override public void run() { if (page != null) page.readAll(); } };
    private void show(long pressed) {
        open = true; capture();
        if (front.isEmpty()) { MediaController m = Media.best(this, ""); if (m != null) front = last = m.getPackageName(); }
        page.js("show(" + page.light(pressed) + ")");
        root.setVisibility(View.VISIBLE);
        h.removeCallbacks(refresh); h.postDelayed(refresh, 900); // never while it is sliding
    }
    private void home() {
        try { startActivity(new Intent(this, Home.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); }
        catch (RuntimeException e) { Log.add("HOME PAGE FAILED " + e); }
    }

    // The page tells us when it starts to slide away (buttons go back to the app) and when it is out of sight.
    @Override public void leaving() { open = false; remote.stop(); }
    @Override public void gone() { if (!open && root != null) { root.setVisibility(View.GONE); } }
    @Override public void dead() {
        open = false; remote.stop();
        if (root != null) { try { wm.removeView(root); } catch (RuntimeException ignored) { } root = null; }
        page.destroy();
        h.postDelayed(new Runnable() { @Override public void run() { if (live != null) make(); } }, 1000);
    }

    // ---- which app is in front ----
    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) return;
        String pkg = e.getPackageName().toString(), cls = String.valueOf(e.getClassName());
        if (pkg.equals(getPackageName())) return;
        if (pkg.equals(GOOGLE) || pkg.equals(GOOGLE_OLD)) {
            // Only its home screen itself; its side panels and dialogs are left alone.
            String tail = cls.substring(cls.lastIndexOf('.') + 1).toLowerCase(java.util.Locale.US);
            Log.add("GOOGLE " + cls);
            if (!allowGoogle && cls.startsWith("com.google") && (tail.contains("home") || tail.equals("mainactivity"))) home();
            return;
        }
        boolean side = pkg.contains("settings") || pkg.equals("com.android.vending");
        if (pkg.equals(front) || (!side && Page.launch(this, pkg) == null)) return;
        allowGoogle = false;
        Log.add("FRONT " + pkg);
        front = pkg;
        if (!side && !pkg.equals(last)) {
            before = last; last = pkg; Data.used(this, pkg);
            recent.remove(pkg); recent.add(0, pkg); if (recent.size() > 6) recent.remove(6);
            Data.prefs(this).edit().putString("last", pkg).apply();
        }
        if (open) page.js("leave()");
    }

    static boolean google(Context c) {
        for (String p : new String[] {GOOGLE, GOOGLE_OLD})
            for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(p), 0)) {
                allowGoogle = true;
                try {
                    c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setComponent(new ComponentName(p, r.activityInfo.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    return true;
                } catch (RuntimeException e) { allowGoogle = false; }
            }
        return false;
    }

    // ---- what each app was last playing ----
    private final Runnable watch = new Runnable() { @Override public void run() { capture(); h.postDelayed(this, 20000); } };
    private void capture() {
        MediaController m = front.isEmpty() ? null : Media.of(this, front);
        if (m == null || !Logic.open(Media.state(m)) || Media.length(m) <= 0) return;
        try {
            JSONObject o = Media.json(m);
            JSONObject had = seen.get(front);
            Data.keepArt(this, m, o, had);
            seen.put(front, o);
            if (had == null || had.optLong("pos") != o.optLong("pos")) Data.prefs(this).edit().putString("lastInfo", o.toString()).putString("seen", new JSONObject(seen).toString()).apply();
        } catch (JSONException ignored) { }
    }
    /** After a restart: which app was last, and where its video had got to. */
    private void remembered() {
        if (!last.isEmpty()) return;
        try { JSONObject all = new JSONObject(Data.prefs(this).getString("seen", "{}")); for (java.util.Iterator<String> i = all.keys(); i.hasNext();) { String p = i.next(); if (!seen.containsKey(p)) seen.put(p, all.getJSONObject(p)); } } catch (JSONException ignored) { }
        last = Data.prefs(this).getString("last", "");
        if (last.isEmpty()) return;
        recent.add(last);
        try { JSONObject o = new JSONObject(Data.prefs(this).getString("lastInfo", "{}")); if (last.equals(o.optString("p"))) seen.put(last, o); } catch (JSONException ignored) { }
    }
    /** What each app was partway through, for the full-screen page. */
    static JSONObject unfinished() {
        JSONObject a = new JSONObject();
        for (Map.Entry<String, JSONObject> e : new HashMap<String, JSONObject>(seen).entrySet()) {
            JSONObject o = e.getValue();
            if (Logic.unfinished(o.optLong("pos"), o.optLong("dur")) && !o.optString("n").isEmpty()) try { a.put(e.getKey(), o); } catch (JSONException ignored) { }
        }
        return a;
    }
    private JSONArray cards() {
        JSONArray a = new JSONArray();
        for (String p : recent) if (a.length() < 3 && Page.launch(this, p) != null) {
            JSONObject o = seen.get(p);
            try { a.put(o == null ? new JSONObject().put("p", p) : o); } catch (JSONException ignored) { }
        }
        return a;
    }

    // ---- spare remote buttons ----
    static void loadKeys(Context c) { try { keys = new JSONObject(Data.prefs(c).getString("keys", "{}")); } catch (JSONException ignored) { } }
    private void job(String j) {
        Log.add("REMOTE BUTTON " + j);
        if (open) page.js("leave()");
        if (j.equals("#swap")) page.swapApp(previous(this));
        else if (j.startsWith("#")) Media.control(this, front, j.substring(1));
        else if (!j.equals(front) || Home.showing) page.openApp(j);
    }

    // ---- turning the TV on ----
    private final Runnable wake = new Runnable() {
        @Override public void run() {
            if (last.isEmpty() || !"back".equals(Data.prefs(Bar.this).getString("wake", "back"))) return;
            if (Home.showing || !last.equals(front)) page.openApp(last);
            final JSONObject o = seen.get(last);
            Log.add("WAKE to " + last + (o == null ? "" : " with a video"));
            if (o == null || o.optLong("dur") - o.optLong("pos") < 60000) return;
            h.postDelayed(new Runnable() { @Override public void run() {
                if (open || root == null || !page.ready) return;
                open = true; page.js("show(" + page.light(0) + ")"); page.js("wake(" + o + ")"); root.setVisibility(View.VISIBLE);
            } }, 1500);
        }
    };
    /** Play the paused video, or reopen it if the app let go of it. */
    void keepWatching() {
        MediaController m = Media.of(this, last);
        if (m != null && Logic.open(Media.state(m))) { if (Media.state(m) == Logic.PAUSED) m.getTransportControls().play(); return; }
        JSONObject o = seen.get(last);
        for (int i = 0; o != null && i < Data.shows.length(); i++) {
            JSONObject s = Data.shows.optJSONObject(i);
            if (s != null && last.equals(s.optString("p")) && s.optString("n").equalsIgnoreCase(o.optString("n"))) { page.playShow(s.optString("u")); return; }
        }
    }

    // ---- sleep timer ----
    /** off, 15, 30, 60, 90 or end (the end of what is playing). */
    static volatile String nap = "off";
    private String video = ""; private long videoLeft;
    private final Runnable warn = new Runnable() { @Override public void run() { warnNow(); } };
    private final Runnable sleep = new Runnable() {
        @Override public void run() {
            cancelNap();
            MediaController m = Media.best(Bar.this, front);
            if (m != null) m.getTransportControls().pause();
            closeNow();
            Log.add("SLEEP " + performGlobalAction(8)); // GLOBAL_ACTION_LOCK_SCREEN: puts the box in standby
        }
    };
    private void cancelNap() { h.removeCallbacks(sleep); h.removeCallbacks(warn); h.removeCallbacks(follow); nap = "off"; sleepAt = 0; }
    private void napIn(long ms, String kind) {
        cancelNap();
        nap = kind; sleepAt = System.currentTimeMillis() + ms;
        h.postDelayed(sleep, ms); h.postDelayed(warn, Math.max(0, ms - 60000));
    }
    void nap(final String kind) {
        h.post(new Runnable() { @Override public void run() {
            Log.add("TIMER " + kind);
            if (kind.equals("off")) cancelNap();
            else if (kind.equals("end")) { cancelNap(); nap = "end"; video = ""; follow.run(); }
            else napIn(Integer.parseInt(kind) * 60000L, kind);
        } });
    }
    void extend() { h.post(new Runnable() { @Override public void run() { napIn(Math.max(60000, sleepAt - System.currentTimeMillis()) + 15 * 60000L, "15"); } }); }

    /** Follows the video itself, so pausing or skipping moves the moment too. */
    private final Runnable follow = new Runnable() {
        @Override public void run() {
            MediaController m = Media.best(Bar.this, front);
            String id = m == null ? "" : Media.id(m);
            boolean ended = Logic.ended(video, id, videoLeft);
            if (ended) { sleep.run(); return; }
            if (id.isEmpty()) { Log.add("TIMER dropped, the video was closed"); cancelNap(); return; }
            long left = Media.left(m);
            if (Media.length(m) < Logic.SHORT) { h.postDelayed(this, 3000); return; } // an advert: wait for the video itself
            boolean fresh = !id.equals(video);
            if (!fresh && videoLeft > 60000 && left <= 60000 || fresh && left <= 60000) warnNow();
            video = id; videoLeft = left;
            sleepAt = System.currentTimeMillis() + left;
            if (left <= 2500 && Media.state(m) == Logic.PLAYING) { sleep.run(); return; }
            h.postDelayed(this, Logic.nextLook(left));
        }
    };

    private void warnNow() {
        if (root == null || !page.ready) return;
        if (!open) { open = true; page.js("show(" + page.light(0) + ")"); root.setVisibility(View.VISIBLE); }
        page.js("warn()");
    }
    /** At once, without sliding: the screen is going off. */
    private void closeNow() {
        open = false; remote.stop(); h.removeCallbacks(refresh);
        if (root != null) { page.js("away()"); root.setVisibility(View.GONE); }
    }
    private final BroadcastReceiver screen = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            h.removeCallbacks(wake);
            if (Intent.ACTION_SCREEN_ON.equals(i.getAction())) { Log.add("SCREEN ON"); h.postDelayed(wake, 1500); return; }
            Log.add("SCREEN OFF"); capture(); cancelNap(); closeNow();
        }
    };

    @Override protected void dump(FileDescriptor f, PrintWriter w, String[] a) {
        w.println("front=" + front + " last=" + last + " before=" + before + " open=" + open + " ready=" + (page != null && page.ready) + " apps=" + Data.apps.length() + " shows=" + Data.shows.length());
        Log.print(w);
    }
}
