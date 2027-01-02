package dev.cleanlauncher.bar;

import android.content.ComponentName;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaDescription;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.service.notification.NotificationListenerService;
import java.util.Collections;
import java.util.List;
import org.json.JSONException;
import org.json.JSONObject;

/** Notification access is what lets an app ask what is playing. Notifications themselves are not read. */
public class Media extends NotificationListenerService {
    static List<MediaController> all(Context c) {
        try { return ((MediaSessionManager) c.getSystemService(MEDIA_SESSION_SERVICE)).getActiveSessions(new ComponentName(c, Media.class)); }
        catch (SecurityException e) { return Collections.emptyList(); }
    }
    static int state(MediaController m) { PlaybackState p = m.getPlaybackState(); return p == null ? 0 : p.getState(); }

    static MediaController of(Context c, String pkg) {
        MediaController found = null;
        for (MediaController m : all(c)) if (m.getPackageName().equals(pkg) && (found == null || Logic.open(state(m)))) found = m;
        return found;
    }
    /** start, back, toggle, forward or next, for whatever is playing. */
    static boolean control(Context c, String front, String what) {
        MediaController m = best(c, front);
        if (m == null) return false;
        PlaybackState p = m.getPlaybackState();
        MediaController.TransportControls t = m.getTransportControls();
        long pos = p == null ? -1 : Logic.position(p.getState(), p.getPosition(), p.getLastPositionUpdateTime(), p.getPlaybackSpeed(), SystemClock.elapsedRealtime());
        Log.add("CONTROL " + what + " in " + m.getPackageName() + " at " + pos);
        if (what.equals("toggle")) { if (state(m) == Logic.PAUSED) t.play(); else t.pause(); }
        else if (what.equals("next")) t.skipToNext();
        else if (what.equals("start")) t.seekTo(0);
        else if (pos >= 0) {
            boolean back = what.equals("back");
            int by = Logic.skipBy(Data.prefs(c).getString("skip", "15"), back) * 1000;
            t.seekTo(Logic.skip(pos, back ? -by : by, length(m)));
        }
        return true;
    }
    /** To a place on the timeline. */
    static boolean seek(Context c, String front, long to) {
        MediaController m = best(c, front);
        if (m == null) return false;
        Log.add("SEEK to " + to + " in " + m.getPackageName());
        m.getTransportControls().seekTo(Logic.skip(0, to, length(m)));
        return true;
    }
    /** Tells one episode from the next. */
    static String id(MediaController m) {
        MediaMetadata d = m.getMetadata();
        if (d == null || d.getLong(MediaMetadata.METADATA_KEY_DURATION) <= 0) return "";
        MediaDescription a = d.getDescription();
        return m.getPackageName() + "|" + a.getTitle() + "|" + a.getSubtitle() + "|" + d.getLong(MediaMetadata.METADATA_KEY_DURATION);
    }
    static long length(MediaController m) { MediaMetadata d = m.getMetadata(); return d == null ? 0 : d.getLong(MediaMetadata.METADATA_KEY_DURATION); }
    static long left(MediaController m) {
        PlaybackState p = m.getPlaybackState(); MediaMetadata d = m.getMetadata();
        if (p == null || d == null) return 0;
        float speed = p.getPlaybackSpeed() > 0 ? p.getPlaybackSpeed() : 1;
        return Math.max(0, (long) ((d.getLong(MediaMetadata.METADATA_KEY_DURATION) - Logic.position(p.getState(), p.getPosition(), p.getLastPositionUpdateTime(), speed, SystemClock.elapsedRealtime())) / speed));
    }
    /** The front app's video, or else anything that is playing. */
    static MediaController best(Context c, String front) {
        MediaController m = of(c, front);
        if (m != null && Logic.open(state(m))) return m;
        for (MediaController x : all(c)) if (state(x) == Logic.PLAYING) return x;
        return null;
    }

    /** What the controls act on, plus "all": every app's own video, so the bar can show the one you are on. */
    static JSONObject now(Context c, String front) throws JSONException {
        JSONObject o = json(best(c, front)), every = new JSONObject();
        for (MediaController m : all(c)) {
            String p = m.getPackageName(); if (every.has(p)) continue;
            MediaController own = of(c, p); if (own == null || !Logic.open(state(own))) continue;
            JSONObject x = p.equals(o.optString("p")) ? new JSONObject(o.toString()) : json(own);
            if (state(own) == Logic.PLAYING || !x.optString("n").isEmpty()) every.put(p, x);
        }
        return o.put("all", every);
    }

    static Bitmap bitmap(MediaController m) {
        MediaMetadata d = m.getMetadata();
        if (d == null) return null;
        Bitmap b = d.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (b == null) b = d.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        return b != null ? b : d.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
    }
    static JSONObject json(MediaController m) throws JSONException {
        JSONObject o = new JSONObject();
        if (m == null) return o;
        PlaybackState p = m.getPlaybackState();
        o.put("p", m.getPackageName()); o.put("state", state(m)); o.put("act", p == null ? 0 : p.getActions());
        o.put("pos", p == null ? -1 : Logic.position(p.getState(), p.getPosition(), p.getLastPositionUpdateTime(), p.getPlaybackSpeed(), SystemClock.elapsedRealtime()));
        MediaMetadata d = m.getMetadata();
        if (d == null) return o;
        MediaDescription a = d.getDescription();
        o.put("n", first(d.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE), d.getText(MediaMetadata.METADATA_KEY_TITLE), a.getTitle()));
        o.put("e", first(d.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE), d.getText(MediaMetadata.METADATA_KEY_ARTIST), a.getSubtitle()));
        o.put("dur", d.getLong(MediaMetadata.METADATA_KEY_DURATION));
        String art = first(d.getString(MediaMetadata.METADATA_KEY_ART_URI), d.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI), d.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI));
        o.put("art", art);
        Bitmap b = bitmap(m);
        if (b != null) o.put("tint", Data.tint(b));
        return o;
    }
    private static String first(CharSequence... t) { for (CharSequence s : t) if (s != null && s.length() > 0) return s.toString(); return ""; }
}
