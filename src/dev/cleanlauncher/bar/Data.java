package dev.cleanlauncher.bar;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Installed apps, shows to continue, and pictures. The slow parts run off the main thread and are kept. */
final class Data {
    static volatile JSONArray apps = new JSONArray(), shows = new JSONArray();
    /** One title from each app's own row, for the full-screen page. */
    static volatile JSONObject picks = new JSONObject();
    private static final Map<String, Pic> icons = new LinkedHashMap<String, Pic>();
    private static final Map<String, String> labels = new LinkedHashMap<String, String>();
    private static final Map<String, Pic> pictures = new LinkedHashMap<String, Pic>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Pic> e) { return size() > 16; }
    };

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("bar", Context.MODE_PRIVATE); }

    static synchronized void load(Context c) { apps = readApps(c); shows = readShows(c); picks = readPicks(c); }

    private static String key(JSONObject o) { return o.optString("n") + "|" + o.optString("s") + "|" + o.optString("x"); }

    /**
     * One title per app. It stays put while you look at it: only turn() moves on to the next.
     * "turns" remembers, per app, the titles already shown, newest last.
     */
    private static JSONObject readPicks(Context c) {
        Map<Long, String> rowNames = new LinkedHashMap<Long, String>();
        try (Cursor q = c.getContentResolver().query(Uri.parse("content://android.media.tv/channel"), null, null, null, null)) {
            while (q != null && q.moveToNext()) rowNames.put(num(q, "_id"), text(q, "display_name"));
        } catch (Exception e) { Log.add("ROWS " + e); }
        Map<String, StringBuilder> tell = new LinkedHashMap<String, StringBuilder>();
        Map<String, Integer> size = new LinkedHashMap<String, Integer>();
        Map<String, java.util.List<JSONObject>> wide = new LinkedHashMap<String, java.util.List<JSONObject>>(), any = new LinkedHashMap<String, java.util.List<JSONObject>>();
        try (Cursor q = c.getContentResolver().query(Uri.parse("content://android.media.tv/preview_program"), null, null, null, null)) {
            while (q != null && q.moveToNext()) {
                String pkg = text(q, "package_name"), title = text(q, "title"), uri = text(q, "intent_uri"), art = text(q, "poster_art_uri");
                if (art.isEmpty()) art = text(q, "thumbnail_uri");
                if (title.isEmpty() || art.isEmpty() || num(q, "transient") == 1) continue;
                JSONObject o = new JSONObject().put("p", pkg).put("n", title).put("e", text(q, "episode_title")).put("s", text(q, "season_display_number")).put("x", text(q, "episode_display_number"))
                    .put("pos", 0).put("dur", 0).put("art", Logic.fullSize(art)).put("pick", true).put("u", uri);
                String name = rowNames.get(num(q, "channel_id")), id = pkg + " row \"" + (name == null ? "?" : name) + "\"";
                boolean mix = Logic.mix(title, uri);
                o.put("rank", Logic.rank(name == null ? "" : name, mix));
                if (!tell.containsKey(id)) { tell.put(id, new StringBuilder()); size.put(id, 0); }
                size.put(id, size.get(id) + 1);
                if (size.get(id) <= 4) tell.get(id).append(" | ").append(title).append(mix ? " [mix]" : "");
                add(any, pkg, o);
                titles.put(pkg + "|" + title.toLowerCase(java.util.Locale.US), o.optString("art"));
                if (num(q, "poster_art_aspect_ratio") <= 1) add(wide, pkg, o); // 16:9 or 3:2 fills a TV
            }
        } catch (Exception e) { Log.add("PICKS " + e); }
        for (String id : tell.keySet()) { String line = "ROW " + id + ", " + size.get(id) + " titles" + tell.get(id); if (told.add(line)) Log.add(line); }
        JSONObject out = new JSONObject();
        try {
            JSONObject turns = new JSONObject(prefs(c).getString("turns", "{}")), kept = new JSONObject();
            for (String pkg : any.keySet()) {
                java.util.List<JSONObject> row = best(wide.containsKey(pkg) ? wide.get(pkg) : any.get(pkg));
                java.util.List<JSONObject> clear = new java.util.ArrayList<JSONObject>();
                for (JSONObject o : row) if (!small.contains(o.optString("art"))) clear.add(o);
                if (!clear.isEmpty()) row = clear;
                java.util.List<String> names = new java.util.ArrayList<String>(), shown = new java.util.ArrayList<String>();
                for (JSONObject o : row) names.add(key(o));
                JSONArray t = turns.optJSONArray(pkg);
                for (int i = 0; t != null && i < t.length(); i++) shown.add(t.getString(i));
                int at = Logic.rotate(names, shown, turning);
                kept.put(pkg, new JSONArray(shown)); out.put(pkg, row.get(at));
                String line = "PICKS " + pkg + " " + any.get(pkg).size() + " titles, " + (wide.containsKey(pkg) ? wide.get(pkg).size() : 0) + " wide, from " + Uri.parse(row.get(at).optString("art")).getHost();
                if (told.add(line)) Log.add(line);
            }
            prefs(c).edit().putString("turns", kept.toString()).apply();
        } catch (org.json.JSONException e) { Log.add("PICKS " + e); }
        return out;
    }
    /** Only the best kind of row an app has: what it recommends, or else anything that isn't a music mix. */
    private static java.util.List<JSONObject> best(java.util.List<JSONObject> all) {
        int top = 0;
        for (JSONObject o : all) top = Math.max(top, o.optInt("rank"));
        java.util.List<JSONObject> l = new java.util.ArrayList<JSONObject>();
        for (JSONObject o : all) if (o.optInt("rank") == top) l.add(o);
        return l;
    }
    private static void add(Map<String, java.util.List<JSONObject>> m, String pkg, JSONObject o) {
        if (!m.containsKey(pkg)) m.put(pkg, new java.util.ArrayList<JSONObject>());
        m.get(pkg).add(o);
    }
    private static boolean turning;
    /** You have left the home page: line up the next title in every app, and fetch its picture, for next time. */
    static void turn(Context c) {
        synchronized (Data.class) {
            String how = prefs(c).getString("pics", "new");
            if (!how.equals("new") && !how.equals("last")) return;
            turning = true;
            try { picks = readPicks(c); } finally { turning = false; }
        }
        for (int again = 0; again < 4; again++) {
            JSONObject p = picks; int before = small.size();
            for (java.util.Iterator<String> i = p.keys(); i.hasNext();) { JSONObject o = p.optJSONObject(i.next()); if (o != null) picture(c, o.optString("art")); }
            if (small.size() == before) return;
            synchronized (Data.class) { picks = readPicks(c); }
        }
    }
    private static final Set<String> told = new HashSet<String>();

    /** Counts app openings, for "Most used first". Old habits fade: counts are halved once one gets large. */
    static void used(Context c, String pkg) {
        try {
            JSONObject o = new JSONObject(prefs(c).getString("used", "{}"));
            o.put(pkg, o.optInt(pkg) + 1);
            if (o.optInt(pkg) > 60) for (java.util.Iterator<String> i = o.keys(); i.hasNext();) { String k = i.next(); o.put(k, o.optInt(k) / 2); }
            prefs(c).edit().putString("used", o.toString()).apply();
        } catch (org.json.JSONException ignored) { }
    }

    private static JSONArray readApps(Context c) {
        JSONArray out = new JSONArray();
        Set<String> seen = new HashSet<String>();
        PackageManager pm = c.getPackageManager();
        seen.add(c.getPackageName());
        for (String cat : new String[] {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER})
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(cat), 0)) {
                String p = r.activityInfo.packageName;
                if (!seen.add(p)) continue;
                String n = labels.get(p);
                if (n == null) labels.put(p, n = String.valueOf(r.activityInfo.applicationInfo.loadLabel(pm)));
                try { out.put(new JSONObject().put("p", p).put("n", n)); } catch (Exception ignored) { }
            }
        return out;
    }

    private static String text(Cursor c, String col) { int i = c.getColumnIndex(col); return i < 0 || c.isNull(i) ? "" : c.getString(i); }
    private static long num(Cursor c, String col) {
        int i = c.getColumnIndex(col);
        try { return i < 0 || c.isNull(i) ? 0 : c.getLong(i); } catch (RuntimeException e) { return 0; }
    }

    private static JSONArray readShows(Context c) {
        java.util.List<JSONObject> list = new java.util.ArrayList<JSONObject>();
        Set<String> seen = new HashSet<String>();
        for (String table : new String[] {"watch_next_program", "preview_program"}) {
            boolean next = table.startsWith("watch");
            try (Cursor q = c.getContentResolver().query(Uri.parse("content://android.media.tv/" + table), null, null, null, null)) {
                while (q != null && q.moveToNext() && list.size() < 30) {
                    String pkg = text(q, "package_name"), title = text(q, "title"), uri = text(q, "intent_uri");
                    long pos = num(q, "last_playback_position_millis");
                    if (title.isEmpty() || uri.isEmpty() || num(q, "transient") == 1 || (!next && pos <= 0) || !seen.add(pkg + "|" + title)) continue;
                    String art = text(q, "poster_art_uri");
                    list.add(new JSONObject().put("p", pkg).put("n", title).put("e", text(q, "episode_title")).put("s", text(q, "season_display_number")).put("x", text(q, "episode_display_number"))
                        .put("pos", pos).put("dur", num(q, "duration_millis")).put("t", num(q, "last_engagement_time_utc_millis")).put("art", Logic.fullSize(art)).put("big", big(uri)).put("u", uri));
                }
            } catch (Exception e) { Log.add("SHOWS " + table + " " + e); }
        }
        java.util.Collections.sort(list, new java.util.Comparator<JSONObject>() {
            @Override public int compare(JSONObject a, JSONObject b) { return Long.compare(b.optLong("t"), a.optLong("t")); }
        });
        return new JSONArray(list);
    }

    /** The show's own wide picture, from the public art service Nuvio itself uses, when the link names an IMDb id. */
    private static String big(String uri) {
        try {
            String id = Intent.parseUri(uri, Intent.URI_INTENT_SCHEME).getStringExtra("contentId");
            return id != null && id.matches("tt[0-9]+") ? "https://images.metahub.space/background/medium/" + id + "/img" : "";
        } catch (Exception e) { return ""; }
    }

    static int tint(Bitmap b) {
        Bitmap s = Bitmap.createScaledBitmap(b, 32, 18, true);
        if (s.getConfig() == null || s.getConfig() != Bitmap.Config.ARGB_8888) s = s.copy(Bitmap.Config.ARGB_8888, false);
        if (s == null) return -1;
        int[] px = new int[32 * 18]; s.getPixels(px, 0, 32, 0, 0, 32, 18);
        return Logic.tint(px);
    }

    /** A picture kept ready to serve: full for the home page, small for the list. */
    static final class Pic { byte[] full = new byte[0], mid = full, thumb = full; int w, tint = -1; boolean mono; }

    private static byte[] pack(Bitmap b, Bitmap.CompressFormat f, int q) { ByteArrayOutputStream o = new ByteArrayOutputStream(); b.compress(f, q, o); return o.toByteArray(); }

    /** YouTube videos with no large picture: passed over while there are others. */
    static final Set<String> small = java.util.Collections.synchronizedSet(new HashSet<String>());

    /** From the web or another app. Slow the first time: never on the main thread. */
    static Pic picture(Context c, String url) {
        synchronized (pictures) { Pic had = pictures.get(url); if (had != null) return had; }
        Pic out = new Pic();
        try {
            byte[] raw = null;
            for (String u : Logic.bigger(url)) {
                try { raw = bytes(c, u); break; } catch (java.io.IOException e) { if (u.equals(url)) throw e; }
            }
            BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            o.inJustDecodeBounds = false; o.inSampleSize = 1;
            while (o.outWidth / (o.inSampleSize * 2) >= 1920) o.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeByteArray(raw, 0, raw.length, o);
            if (b == null) return out;
            if (b.getWidth() > 1920) b = Bitmap.createScaledBitmap(b, 1920, b.getHeight() * 1920 / b.getWidth(), true);
            out.w = b.getWidth(); out.tint = tint(b);
            boolean tube = url.contains("ytimg.com/");
            if (tube && b.getWidth() < 1000) { small.add(url); Log.add("PICTURE is a small one, will pick another video"); }
            long t0 = System.currentTimeMillis();
            if (b.getWidth() >= 600 && b.getWidth() < 1800 && b.getHeight() < b.getWidth()) {
                // Made to fit the screen here: the page would only stretch it softly.
                int w = b.getWidth(), h = b.getHeight(), H = h * 1920 / w; int[] px = new int[w * h]; b.getPixels(px, 0, w, 0, 0, w, h);
                Bitmap big = Bitmap.createBitmap(Logic.enlarge(px, w, h, 1920, H), 1920, H, Bitmap.Config.ARGB_8888);
                out.full = pack(big, Bitmap.CompressFormat.JPEG, 94); big.recycle();
                Log.add("PICTURE enlarged in " + (System.currentTimeMillis() - t0) + " ms");
            } else out.full = o.inSampleSize == 1 && o.outWidth <= 1920 && raw[0] == (byte) 0xff && raw[1] == (byte) 0xd8 ? raw : pack(b, Bitmap.CompressFormat.JPEG, 94);
            out.mid = pack(Bitmap.createScaledBitmap(b, 660, Math.max(1, b.getHeight() * 660 / b.getWidth()), true), Bitmap.CompressFormat.JPEG, 86);
            out.thumb = pack(Bitmap.createScaledBitmap(b, 160, Math.max(1, b.getHeight() * 160 / b.getWidth()), true), Bitmap.CompressFormat.JPEG, 85);
            Log.add("PICTURE " + b.getWidth() + "x" + b.getHeight() + " " + Uri.parse(url).getHost() + (tube ? " " + Uri.parse(url).getLastPathSegment() : ""));
            synchronized (pictures) { pictures.put(url, out); }
        } catch (Exception | OutOfMemoryError e) { Log.add("PICTURE failed " + e.getClass().getSimpleName() + " " + Uri.parse(url).getHost()); }
        return out;
    }

    /** Gives a remembered video a picture: the app's own address, the same title in its row, or the picture it handed over. */
    static void keepArt(Context c, android.media.session.MediaController m, JSONObject o, JSONObject had) throws org.json.JSONException {
        if (!o.optString("art").isEmpty()) return;
        if (had != null && had.optString("n").equals(o.optString("n")) && !had.optString("art").isEmpty()) { o.put("art", had.optString("art")); return; }
        String row = titles.get(m.getPackageName() + "|" + o.optString("n").toLowerCase(java.util.Locale.US));
        if (row != null) { o.put("art", row); return; }
        final Bitmap b = Media.bitmap(m);
        if (b == null || b.isRecycled()) return;
        java.io.File f = new java.io.File(c.getFilesDir(), "art-" + m.getPackageName() + "-" + (o.optString("n").hashCode() & 0xffff) + ".jpg");
        java.io.File[] old = c.getFilesDir().listFiles();
        for (int i = 0; old != null && i < old.length; i++) if (old[i].getName().startsWith("art-" + m.getPackageName() + "-") && !old[i].equals(f)) old[i].delete();
        try (java.io.FileOutputStream w = new java.io.FileOutputStream(f)) { w.write(pack(b, Bitmap.CompressFormat.JPEG, 92)); } catch (java.io.IOException e) { return; }
        o.put("art", "ours:" + f.getName());
    }
    private static final Map<String, String> titles = new java.util.concurrent.ConcurrentHashMap<String, String>();

    static byte[] bytes(Context c, String url) throws Exception {
        InputStream in;
        if (url.startsWith("ours:art-") && url.indexOf('/') < 0) in = new java.io.FileInputStream(new java.io.File(c.getFilesDir(), url.substring(5)));
        else if (url.startsWith("http://") || url.startsWith("https://")) {
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            h.setConnectTimeout(8000); h.setReadTimeout(12000);
            in = h.getInputStream();
        } else if (url.startsWith("content://") || url.startsWith("android.resource://")) in = c.getContentResolver().openInputStream(Uri.parse(url));
        else throw new java.io.IOException("unsupported");
        if (in == null) throw new java.io.IOException("empty");
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n;
            while ((n = in.read(buf)) > 0) { b.write(buf, 0, n); if (b.size() > 20000000) throw new java.io.IOException("too big"); }
            return b.toByteArray();
        } finally { in.close(); }
    }

    /** The app's own wide TV banner. Not every app has one. */
    static Pic banner(Context c, String pkg) {
        String key = "banner:" + pkg;
        synchronized (icons) { Pic had = icons.get(key); if (had != null) return had; }
        Pic out = new Pic();
        try {
            PackageManager pm = c.getPackageManager();
            Drawable d = null;
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(pkg), 0)) if (d == null) d = r.activityInfo.loadBanner(pm);
            if (d == null) d = pm.getApplicationBanner(pkg);
            if (d != null) {
                Bitmap b = Bitmap.createBitmap(416, 234, Bitmap.Config.ARGB_8888);
                d.setBounds(0, 0, 416, 234); d.draw(new Canvas(b));
                out.w = 416; out.tint = tint(b); out.full = pack(b, Bitmap.CompressFormat.PNG, 100);
            }
            synchronized (icons) { icons.put(key, out); }
        } catch (Exception | OutOfMemoryError ignored) { }
        return out;
    }
    static Pic icon(Context c, String pkg) {
        synchronized (icons) { Pic had = icons.get(pkg); if (had != null) return had; }
        Pic out = new Pic();
        try {
            Drawable d = c.getPackageManager().getApplicationIcon(pkg), m = null;
            try { Object x = d.getClass().getMethod("getMonochrome").invoke(d); if (x instanceof Drawable) m = ((Drawable) x).mutate(); } catch (Exception ignored) { }
            int n = 96;
            Bitmap full = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, n, n); d.draw(new Canvas(full));
            Bitmap show = full;
            if (m != null) {
                show = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
                m.setColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN);
                int o = n / 3; m.setBounds(-o, -o, n + o, n + o); m.draw(new Canvas(show)); // wide safe margin
            }
            out.w = n; out.mono = m != null; out.tint = tint(full); out.full = pack(show, Bitmap.CompressFormat.PNG, 100);
            synchronized (icons) { icons.put(pkg, out); }
        } catch (Exception | OutOfMemoryError ignored) { }
        return out;
    }
    private Data() { }
}
