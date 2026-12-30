package dev.cleanlauncher.bar;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** The temperature beside the clock, from open-meteo.com. Only runs once a zip code has been set. */
final class Weather {
    private static final long STALE = 20 * 60000L;
    private static long tried;

    /** What the page shows: zip, place, t (Fahrenheit), code, day, at. Empty when it is off. */
    static JSONObject saved(Context c) {
        try { return new JSONObject(Data.prefs(c).getString("sky", "{}")); } catch (JSONException e) { return new JSONObject(); }
    }
    static void off(Context c) { Data.prefs(c).edit().remove("sky").apply(); }

    private static JSONObject get(Context c, String url) throws Exception { return new JSONObject(new String(Data.bytes(c, url), "UTF-8")); }

    /** Finds the town for a zip code, then its weather. Returns "" or what went wrong. Slow: never on the main thread. */
    static synchronized String find(Context c, String zip) {
        if (!Logic.zip(zip)) return "none";
        try {
            JSONArray l = get(c, "https://geocoding-api.open-meteo.com/v1/search?name=" + zip + "&count=10&countryCode=US&format=json").optJSONArray("results");
            for (int i = 0; l != null && i < l.length(); i++) {
                JSONObject o = l.getJSONObject(i);
                String codes = String.valueOf(o.optJSONArray("postcodes"));
                if (!codes.contains("\"" + zip + "\"")) continue;
                JSONObject s = new JSONObject().put("zip", zip).put("place", o.getString("name")).put("lat", o.getDouble("latitude")).put("lon", o.getDouble("longitude"));
                now(c, s); return "";
            }
            Log.add("WEATHER no place for that zip"); return "none";
        } catch (Exception e) { Log.add("WEATHER " + e.getClass().getSimpleName()); return "offline"; }
    }
    /** Brings it up to date if it is getting old. True if it changed. */
    static synchronized boolean refresh(Context c) {
        JSONObject s = saved(c); long t = System.currentTimeMillis();
        if (!s.has("lat") || Math.abs(t - s.optLong("at")) < STALE || Math.abs(t - tried) < 60000) return false;
        tried = t;
        try { now(c, s); return true; } catch (Exception e) { Log.add("WEATHER " + e.getClass().getSimpleName()); return false; }
    }
    private static void now(Context c, JSONObject s) throws Exception {
        JSONObject n = get(c, "https://api.open-meteo.com/v1/forecast?latitude=" + s.getDouble("lat") + "&longitude=" + s.getDouble("lon") + "&current=temperature_2m,weather_code,is_day&temperature_unit=fahrenheit").getJSONObject("current");
        s.put("t", Math.round(n.getDouble("temperature_2m"))).put("code", n.getInt("weather_code")).put("day", n.optInt("is_day", 1) == 1).put("at", System.currentTimeMillis());
        Data.prefs(c).edit().putString("sky", s.toString()).apply(); Log.add("WEATHER updated");
    }
    private Weather() { }
}
