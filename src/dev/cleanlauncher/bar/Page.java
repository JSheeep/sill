package dev.cleanlauncher.bar;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.media.MediaRouter;
import android.media.session.MediaController;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.webkit.ConsoleMessage;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The bar itself (assets/index.html). The same page is used over a video and on the full-screen home. */
@SuppressLint("ViewConstructor")
class Page extends WebView {
    interface Host { void leaving(); void gone(); void dead(); }
    private static final String PICS = "launcher.invalid";
    private static final ExecutorService work = Executors.newFixedThreadPool(2);
    private static final ExecutorService slow = Executors.newSingleThreadExecutor(); // weather, so it never holds up pictures
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Context c;
    private final boolean over;
    private final Host host;
    private final MediaRouter router;
    volatile boolean ready;

    Page(Context context, boolean overVideo, Host h) {
        super(context);
        c = context; over = overVideo; host = h;
        router = (MediaRouter) c.getSystemService(Context.MEDIA_ROUTER_SERVICE);
        setBackgroundColor(over ? 0 : 0xFF000000);
        setOverScrollMode(View.OVER_SCROLL_NEVER); setVerticalScrollBarEnabled(false); setHorizontalScrollBarEnabled(false);
        setFocusable(false);
        WebSettings s = getSettings(); s.setJavaScriptEnabled(true); s.setTextZoom(100);
        addJavascriptInterface(new Bridge(), "N");
        setWebChromeClient(new WebChromeClient() {
            @Override public boolean onConsoleMessage(ConsoleMessage m) { Log.add("PAGE " + m.message() + " line " + m.lineNumber()); return true; }
        });
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, String u) { return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                android.net.Uri u = r.getUrl();
                if (!PICS.equals(u.getHost())) return null;
                String kind = u.getLastPathSegment(), id = u.getQueryParameter("id");
                boolean png = "icon".equals(kind) || "banner".equals(kind);
                Data.Pic p = "banner".equals(kind) ? Data.banner(c, id) : png ? Data.icon(c, id) : Data.picture(c, id);
                return new WebResourceResponse(png ? "image/png" : "image/jpeg", null, new java.io.ByteArrayInputStream("thumb".equals(kind) ? p.thumb : "mid".equals(kind) ? p.mid : p.full));
            }
            /** The page's process can be closed to free memory while an app plays; start a new one. */
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) { Log.add("PAGE CLOSED BY SYSTEM"); ready = false; host.dead(); return true; }
        });
        // Keep the page's process awake while hidden (newer than the build SDK, so called by name).
        try { WebView.class.getMethod("setRendererPriorityPolicy", int.class, boolean.class).invoke(this, 2, false); } catch (Exception ignored) { }
        loadUrl("file:///android_asset/index.html");
    }

    void js(final String code) { ui.post(new Runnable() { @Override public void run() { try { evaluateJavascript(code, null); } catch (RuntimeException ignored) { } } }); }
    void key(String k) { js("window.key&&key('" + k + "')"); }

    /** The little that can change between presses, so the bar can start moving at once. */
    String light(long pressed) {
        try { return new JSONObject().put("front", Bar.front).put("prev", Bar.previous(c)).put("sleepAt", Bar.sleepAt).put("nap", Bar.nap).put("now", Media.now(c, Bar.front)).put("t", pressed).toString(); }
        catch (JSONException e) { return "{}"; }
    }

    void turnPictures() { work.execute(new Runnable() { @Override public void run() { Data.turn(c); } }); }
    void readAll() {
        work.execute(new Runnable() { @Override public void run() { Data.load(c); js("window.fresh&&fresh()"); } });
    }

    private boolean go(Intent i) {
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return true; }
        catch (RuntimeException e) { Log.add("OPEN FAILED " + e); return false; }
    }
    static Intent launch(Context c, String p) {
        Intent i = c.getPackageManager().getLeanbackLaunchIntentForPackage(p);
        return i != null ? i : c.getPackageManager().getLaunchIntentForPackage(p);
    }

    /** Back to the last app, and on with its video if it was playing when you left it. */
    boolean playShow(String uri) {
        try {
            Intent i = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME);
            i.setFlags(i.getFlags() & (Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP)); // never pass on access from another app's link
            Bar.left(c); Log.add("PLAY a saved show");
            return go(i);
        } catch (Exception e) { Log.add("PLAY FAILED " + e); return false; }
    }
    boolean openApp(String p) { Intent i = launch(c, p); if (i == null) return false; Bar.left(c); Log.add("OPEN APP " + p); return go(i); }
    boolean swapApp(final String p) {
        Intent i = p.isEmpty() ? null : launch(c, p);
        if (i == null) return false;
        final boolean resume = Bar.wasPlaying(p);
        Bar.left(c); Log.add("SWAP to " + p + " resume=" + resume);
        if (!go(i)) return false;
        if (resume) for (int ms : new int[] {1500, 3000, 5000}) ui.postDelayed(new Runnable() {
            @Override public void run() { MediaController m = Media.of(c, p); if (p.equals(Bar.front) && m != null && Media.state(m) == Logic.PAUSED) m.getTransportControls().play(); }
        }, ms);
        return true;
    }

    /** Everything the page can ask the TV for. Calls arrive on a background thread. */
    private class Bridge {
        @JavascriptInterface public boolean over() { return over; }
        @JavascriptInterface public void ready() { ready = true; }

        @JavascriptInterface public String state() {
            JSONObject o = new JSONObject();
            try {
                String front = over ? Bar.front : "";
                o.put("front", front).put("prev", Bar.previous(c)).put("now", now(front)).put("apps", Data.apps).put("shows", Data.shows).put("picks", over ? new JSONObject() : Data.picks).put("last", over ? new JSONObject() : Bar.unfinished()).put("sleepAt", Bar.sleepAt).put("nap", Bar.nap).put("ver", Updater.name(c)).put("sky", Weather.saved(c)).put("theme", Data.prefs(c).getString("theme", "show")).put("stay", Data.prefs(c).getString("stay", "8")).put("skip", Data.prefs(c).getString("skip", "15")).put("pics", Data.prefs(c).getString("pics", "new")).put("ok", Data.prefs(c).getString("ok", "app")).put("size", Data.prefs(c).getString("size", "full")).put("wake", Data.prefs(c).getString("wake", "back")).put("keys", new JSONObject(Data.prefs(c).getString("keys", "{}"))).put("order", Data.prefs(c).getString("order", "mine")).put("used", new JSONObject(Data.prefs(c).getString("used", "{}")))
                    .put("bar", new JSONArray(Data.prefs(c).getString("bar", "[]"))).put("twice", Data.prefs(c).getString("twice", "close")).put("out", out())
                    .put("h24", android.text.format.DateFormat.is24HourFormat(c)).put("service", Bar.live != null);
            } catch (JSONException ignored) { }
            return o.toString();
        }
        private JSONObject now(String front) throws JSONException { return Media.now(c, front); }
        @JavascriptInterface public String now() { try { return now(over ? Bar.front : "").toString(); } catch (JSONException e) { return "{}"; } }

        private String out() {
            try { return String.valueOf(router.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO).getName(c)); }
            catch (RuntimeException e) { return ""; }
        }

        /** Gets a picture ready, then answers with got(kind, id, {...}). The page loads it from PICS. */
        @JavascriptInterface public void picture(final String url) { fetch("picture", url); }
        @JavascriptInterface public void icon(final String pkg) { fetch("icon", pkg); }
        @JavascriptInterface public void banner(final String pkg) { fetch("banner", pkg); }
        private void fetch(final String kind, final String id) {
            work.execute(new Runnable() { @Override public void run() {
                int before = Data.small.size();
                Data.Pic p = kind.equals("banner") ? Data.banner(c, id) : kind.equals("icon") ? Data.icon(c, id) : Data.picture(c, id);
                js("got('" + kind + "'," + JSONObject.quote(id) + ",{ok:" + (p.w > 0) + ",w:" + p.w + ",tint:" + p.tint + ",mono:" + p.mono + "})");
                if (Data.small.size() > before) { Data.load(c); js("window.fresh&&fresh()"); }
            } });
        }
        @JavascriptInterface public void log(String s) { Log.add(s); }

        @JavascriptInterface public boolean open(String p) { return openApp(p); }
        @JavascriptInterface public boolean goTo(String p) { return swapApp(p); }
        @JavascriptInterface public boolean control(String what) { return Media.control(c, over ? Bar.front : "", what); }
        @JavascriptInterface public boolean seek(double to) { return Media.seek(c, over ? Bar.front : "", (long) to); }
        /** While on, the next spare button pressed is reported to the page instead of doing anything. */
        @JavascriptInterface public void learn(boolean on) { Bar.learning = on; }
        @JavascriptInterface public void keep() { ui.post(new Runnable() { @Override public void run() { Bar b = Bar.live; if (b != null) b.keepWatching(); } }); }
        @JavascriptInterface public boolean swap() { return swapApp(Bar.previous(c)); }
        @JavascriptInterface public boolean play(String uri) { return playShow(uri); }
        @JavascriptInterface public boolean nap(String kind) { Bar b = Bar.live; if (b == null) return false; b.nap(kind); return true; }
        @JavascriptInterface public void extend() { Bar b = Bar.live; if (b != null) b.extend(); }
        @JavascriptInterface public void set(String k, String v) { Data.prefs(c).edit().putString(k, v).apply(); if (k.equals("keys")) Bar.loadKeys(c); }
        /** Answers with updated("new 1.2" | "same" | "offline"). */
        @JavascriptInterface public void check() {
            slow.execute(new Runnable() { @Override public void run() { js("window.updated&&updated(" + JSONObject.quote(Updater.check(c)) + ")"); } });
        }
        @JavascriptInterface public void update() {
            slow.execute(new Runnable() { @Override public void run() { js("window.updated&&updated(" + JSONObject.quote(Updater.install(c, Page.this).isEmpty() ? "installing" : "failed") + ")"); } });
        }
        /** Weather for a zip code, or none for "". Answers with sky(problem, {...}). */
        @JavascriptInterface public void weather(final String zip) {
            if (zip.isEmpty()) { Weather.off(c); return; }
            slow.execute(new Runnable() { @Override public void run() { String bad = Weather.find(c, zip); js("window.sky&&sky('" + bad + "'," + Weather.saved(c) + ")"); } });
        }
        @JavascriptInterface public void refresh() {
            slow.execute(new Runnable() { @Override public void run() { if (Weather.refresh(c)) js("window.sky&&sky(''," + Weather.saved(c) + ")"); } });
        }
        @JavascriptInterface public boolean sound() { return go(new Intent(Settings.ACTION_SOUND_SETTINGS)) || go(new Intent(Settings.ACTION_SETTINGS)); }
        @JavascriptInterface public boolean tv() { return go(new Intent(Settings.ACTION_SETTINGS)); }
        @JavascriptInterface public boolean google() { return Bar.google(c); }
        @JavascriptInterface public void leaving() { ui.post(new Runnable() { @Override public void run() { host.leaving(); } }); }
        @JavascriptInterface public void gone() { ui.post(new Runnable() { @Override public void run() { host.gone(); } }); }
    }
}
