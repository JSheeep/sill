package dev.cleanlauncher.bar;

import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;

/** The last 400 events, in memory only. The setup file can read them. */
final class Log {
    private static final ArrayDeque<String> lines = new ArrayDeque<String>();
    static synchronized void add(String s) {
        if (lines.size() >= 400) lines.removeFirst();
        lines.add(new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date()) + "  " + s);
    }
    static synchronized void print(java.io.PrintWriter w) { for (String s : lines) w.println(s); }
    private Log() { }
}
