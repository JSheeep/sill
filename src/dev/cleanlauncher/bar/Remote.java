package dev.cleanlauncher.bar;

import android.os.Handler;
import android.view.KeyEvent;

/** Turns button downs and ups into up/down/left/right/ok/hold/back, with repeats (up+, down+...) while a direction is held. */
class Remote {
    interface Out { void key(String k); }
    private final Handler h = new Handler();
    private final Out out;
    private String moving; private boolean ok, held;
    private final Runnable again = new Runnable() { @Override public void run() { if (moving != null) { out.key(moving + "+"); h.postDelayed(this, 120); } } };
    private final Runnable hold = new Runnable() { @Override public void run() { held = true; out.key("hold"); } };
    Remote(Out o) { out = o; }

    static String name(int c) {
        switch (c) {
            case KeyEvent.KEYCODE_DPAD_UP: return "up";
            case KeyEvent.KEYCODE_DPAD_DOWN: return "down";
            case KeyEvent.KEYCODE_DPAD_LEFT: return "left";
            case KeyEvent.KEYCODE_DPAD_RIGHT: return "right";
            case KeyEvent.KEYCODE_BACK: return "back";
            case KeyEvent.KEYCODE_DPAD_CENTER: case KeyEvent.KEYCODE_ENTER: case KeyEvent.KEYCODE_NUMPAD_ENTER: case KeyEvent.KEYCODE_BUTTON_A: return "ok";
            default: return null;
        }
    }
    void down(String k) {
        stop();
        if (k.equals("ok")) { ok = true; held = false; h.postDelayed(hold, 550); return; }
        out.key(k);
        if (!k.equals("back")) { moving = k; h.postDelayed(again, 420); }
    }
    void up(String k) {
        boolean tap = k.equals("ok") && ok && !held;
        stop();
        if (tap) out.key("ok");
    }
    void stop() { h.removeCallbacks(again); h.removeCallbacks(hold); moving = null; ok = false; }
}
