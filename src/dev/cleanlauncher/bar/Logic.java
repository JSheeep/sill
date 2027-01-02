package dev.cleanlauncher.bar;

/** Plain decisions, no Android classes, so they can be tested on a computer. */
final class Logic {
    /** PlaybackState numbers that mean a video is open: paused, playing, fast forward, rewind, buffering. */
    static boolean open(int state) { return state >= 2 && state <= 6; }
    static final int PAUSED = 2, PLAYING = 3;

    /** Spare remote buttons that may be given a job. Volume, power, arrows, media and voice buttons are left alone. */
    static boolean spare(int c) {
        return (c >= 289 && c <= 304) || (c >= 313 && c <= 316) || (c >= 183 && c <= 186) || (c >= 188 && c <= 203) || c == 284 || c == 165 || c == 172 || c == 174 || c == 175 || c == 176 || c == 178;
    }
    /** Seconds to skip for the "Skip length" setting: "mix" is back 10, forward 30; 15 each way to begin with. */
    static int skipBy(String setting, boolean back) { return setting.equals("10") ? 10 : setting.equals("15") ? 15 : setting.equals("30") ? 30 : back ? 10 : 30; }
    /** Where a skip lands: inside the video, and not so close to the end that it finishes. */
    static long skip(long pos, long by, long length) { return Math.max(0, length > 0 ? Math.min(pos + by, Math.max(0, length - 3000)) : pos + by); }
    /** The video we were following is over: it was nearly done, and now it is gone or the next one has started. */
    static boolean ended(String was, String now, long left) { return !was.isEmpty() && !was.equals(now) && left < 90000; }
    /** Anything under 3 minutes is treated as an advert by "End of video". */
    static final long SHORT = 180000;
    /** How long until the next check: often enough near the end not to miss it. */
    static long nextLook(long left) { return left > 120000 ? 20000 : left > 20000 ? 5000 : 1000; }

    static long position(int state, long pos, long updatedAt, float speed, long now) {
        if (pos < 0) return -1;
        if (state != PLAYING || updatedAt <= 0) return pos;
        return pos + (long) ((now - updatedAt) * speed);
    }

    /**
     * One colour for the bar, from small-picture pixels: the average of the most colourful hue,
     * kept dark enough for white text. Returns 0xRRGGBB, or -1 for a picture with no real colour.
     */
    static int tint(int[] argb) {
        double[] w = new double[12], r = new double[12], g = new double[12], b = new double[12];
        for (int p : argb) {
            if ((p >>> 24) < 128) continue;
            int R = p >> 16 & 255, G = p >> 8 & 255, B = p & 255, hi = Math.max(R, Math.max(G, B)), lo = Math.min(R, Math.min(G, B));
            if (hi < 28 || hi == lo) continue;
            double sat = (hi - lo) / (double) hi, h;
            if (hi == R) h = ((G - B) / (double) (hi - lo) + 6) % 6; else if (hi == G) h = (B - R) / (double) (hi - lo) + 2; else h = (R - G) / (double) (hi - lo) + 4;
            int k = (int) (h * 2) % 12; double q = sat * sat * hi / 255.0;
            w[k] += q; r[k] += q * R; g[k] += q * G; b[k] += q * B;
        }
        int best = 0; for (int i = 1; i < 12; i++) if (w[i] > w[best]) best = i;
        if (w[best] < argb.length * .004) return -1;
        double R = r[best] / w[best], G = g[best] / w[best], B = b[best] / w[best];
        double lum = lum(R, G, B), hi = Math.max(R, Math.max(G, B)), s = 112 / hi; // brightest channel at 112
        R *= s; G *= s; B *= s;
        double grey = (R + G + B) / 3; R += (grey - R) * .22; G += (grey - G) * .22; B += (grey - B) * .22; // calmer
        while (lum(R, G, B) > .115) { R *= .95; G *= .95; B *= .95; }
        return (int) R << 16 | (int) G << 8 | (int) B;
    }
    /** How well a row suits the home page, from its name: 2 made for you, 1 anything else, 0 music and mixes. */
    static int rowRank(String name) {
        String n = name.toLowerCase(java.util.Locale.US);
        if (n.matches(".*(recommend|for you|top picks|suggested|subscription).*")) return 2;
        return n.matches(".*(music|mix|playlist|song|radio|shorts).*") ? 0 : 1;
    }
    /** Best titles first: from rows made for you, then other rows, then music rows. A mix comes last wherever it is. */
    static int rank(String row, boolean mix) { return mix ? 0 : 1 + rowRank(row); }
    /** Endless music mixes and DJ sets go to the back of the line. */
    static boolean mix(String title, String uri) {
        String t = title.toLowerCase(java.util.Locale.US);
        return uri.contains("list=RD") || t.matches("(my )?mix *[-\u2013:|].*") || t.matches(".*\\b(dj|house|techno|edm|live|club|party|trance|dnb) (mix|set)\\b.*") || t.matches(".*\\bmixtape\\b.*")
            || t.matches(".*(\\bdj\\b|hip[- ]?hop|\\br ?& ?b\\b|throwbacks?\\b|megamix|remixes|afrobeats?\\b|reggaeton|amapiano|deep house|tech house|house music|techno|lo-?fi\\b|playlist).*");
    }
    /** Partway through something worth going back to: started, and not nearly over. */
    static boolean unfinished(long pos, long length) { return pos > 60000 && length - pos > 60000; }
    /** The next title in a row: the first one not shown lately, or -1 when all of them have been. */
    static int next(java.util.List<String> row, java.util.Collection<String> shown) {
        for (int i = 0; i < row.size(); i++) if (!shown.contains(row.get(i))) return i;
        return -1;
    }
    /**
     * Which title to show. "shown" lists the ones already used, the current one last, and is updated.
     * Stays on the current title unless turning, moves on if it has left the row, and starts again after the last.
     */
    static int rotate(java.util.List<String> row, java.util.List<String> shown, boolean turning) {
        String now = shown.isEmpty() ? null : shown.get(shown.size() - 1);
        int at = now == null || turning ? -1 : row.indexOf(now);
        if (at < 0) at = next(row, shown);
        if (at < 0) { shown.clear(); at = row.size() > 1 && row.get(0).equals(now) ? 1 : 0; }
        shown.remove(row.get(at)); shown.add(row.get(at));
        while (shown.size() > 60) shown.remove(0);
        return at;
    }
    /** Bigger versions of a picture to try first, best first. The address itself is the last resort. */
    static String[] bigger(String u) {
        if (u.matches("https?://i[0-9]*\\.ytimg\\.com/vi(_webp)?/[^/]+/.*")) {
            String base = u.replaceFirst("^(https?://i[0-9]*\\.ytimg\\.com/vi)(_webp)?(/[^/]+/).*", "$1$3");
            return new String[] {base + "maxresdefault.jpg", base + "sddefault.jpg", u};
        }
        String big = u;
        if (u.contains("media-amazon.com/images/")) big = u.replaceFirst("\\._[^/]*_\\.(jpg|jpeg|png|webp)", ".$1");
        else if (u.contains("cbsig.net/_x/")) big = u.replaceFirst("/_x/w[0-9]+(-q[0-9]+)?/", "/_x/w1920/");
        else if (u.contains("googleusercontent.com/")) big = u.replaceFirst("=w[0-9]+(-h[0-9]+)?[^=/]*$", "=w1920");
        return big.equals(u) ? new String[] {u} : new String[] {big, u};
    }
    /** TMDB picture addresses carry their size: ask for the full one. */
    static String fullSize(String u) { return u.contains("image.tmdb.org/t/p/") ? u.replaceFirst("/t/p/w[0-9]+/", "/t/p/original/") : u; }
    /** Enlarges a picture with crisp edges (bicubic, then a light sharpen that can't leave halos). Pixels are packed RGB. */
    static int[] enlarge(int[] in, int w, int h, int W, int H) {
        int[] mid = new int[W * h], out = new int[W * H];
        resize(in, mid, w, W, h, 1, w, 1, W);
        resize(mid, out, h, H, W, W, 1, W, 1);
        mid = null;
        int[] up = new int[W], row = new int[W];
        System.arraycopy(out, 0, up, 0, W);
        for (int y = 1; y < H - 1; y++) {
            int o = y * W; System.arraycopy(out, o, row, 0, W);
            for (int x = 1; x < W - 1; x++) {
                int c = row[x], l = row[x - 1], r = row[x + 1], u = up[x], d = out[o + W + x], v = 0xff;
                for (int s = 16; s >= 0; s -= 8) {
                    int m = c >> s & 255, a = l >> s & 255, b = r >> s & 255, e = u >> s & 255, f = d >> s & 255;
                    int lo = Math.min(m, Math.min(Math.min(a, b), Math.min(e, f))), hi = Math.max(m, Math.max(Math.max(a, b), Math.max(e, f)));
                    int k = Math.min(40, Math.max(0, hi - lo - 8) * 3), n = m + ((4 * m - a - b - e - f) * k >> 7); // smooth skies are left alone
                    v = v << 8 | Math.max(Math.max(0, lo - 4), Math.min(Math.min(255, hi + 4), n));
                }
                out[o + x] = v;
            }
            int[] t = up; up = row; row = t;
        }
        return out;
    }
    /** One direction at a time: n pixels become N, on each of the lines. */
    private static void resize(int[] in, int[] out, int n, int N, int lines, int step, int line, int Step, int Line) {
        for (int i = 0; i < N; i++) {
            float at = (i + .5f) * n / N - .5f; int p = (int) Math.floor(at); float t = at - p, k = -.6f;
            int a = Math.round(256 * (k * (t * t * t - 2 * t * t + t))), b = Math.round(256 * ((k + 2) * t * t * t - (k + 3) * t * t + 1)), d = Math.round(256 * k * (t * t - t * t * t)), c = 256 - a - b - d;
            int pa = Math.max(0, p - 1) * step, pb = Math.max(0, p) * step, pc = Math.min(n - 1, p + 1) * step, pd = Math.min(n - 1, p + 2) * step;
            for (int l = 0, q = 0, z = i * Step; l < lines; l++, q += line, z += Line) {
                int A = in[pa + q], B = in[pb + q], C = in[pc + q], E = in[pd + q];
                int r = (A >> 16 & 255) * a + (B >> 16 & 255) * b + (C >> 16 & 255) * c + (E >> 16 & 255) * d + 128 >> 8;
                int g = (A >> 8 & 255) * a + (B >> 8 & 255) * b + (C >> 8 & 255) * c + (E >> 8 & 255) * d + 128 >> 8;
                int u = (A & 255) * a + (B & 255) * b + (C & 255) * c + (E & 255) * d + 128 >> 8;
                out[z] = 0xff000000 | (r < 0 ? 0 : r > 255 ? 255 : r) << 16 | (g < 0 ? 0 : g > 255 ? 255 : g) << 8 | (u < 0 ? 0 : u > 255 ? 255 : u);
            }
        }
    }
    static boolean apk(String f) { return f.matches("releases/[A-Za-z0-9._-]+\\.apk"); }
    static boolean zip(String z) { return z.matches("[0-9]{5}"); }
    static double lum(double r, double g, double b) { return .2126 * lin(r) + .7152 * lin(g) + .0722 * lin(b); }
    private static double lin(double c) { c /= 255; return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4); }
    private Logic() { }
}
