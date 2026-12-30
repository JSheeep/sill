package dev.cleanlauncher.bar;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;

/** Nothing playing: the next episode, full screen, with the same bar. */
public class Home extends Activity implements Page.Host, Remote.Out {
    static volatile boolean showing;
    private Page page;
    private Remote remote;

    @Override protected void onCreate(Bundle b) { super.onCreate(b); remote = new Remote(this); make(); }
    private void make() { page = new Page(this, false, this); setContentView(page); page.readAll(); }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); page.key("home"); }
    @Override protected void onResume() { super.onResume(); showing = true; page.onResume(); page.readAll(); page.js("window.show&&show()"); }
    @Override protected void onPause() { showing = false; remote.stop(); super.onPause(); }
    @Override protected void onStop() { page.turnPictures(); page.onPause(); super.onStop(); }
    @Override protected void onDestroy() { page.destroy(); super.onDestroy(); }

    @Override public void onWindowFocusChanged(boolean f) {
        super.onWindowFocusChanged(f);
        if (f) getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        String k = Remote.name(e.getKeyCode());
        if (k == null) return super.dispatchKeyEvent(e);
        if (e.getAction() == KeyEvent.ACTION_UP) remote.up(k); else if (e.getRepeatCount() == 0) remote.down(k);
        return true;
    }
    @Override public void key(String k) { page.key(k); }
    @Override public void leaving() { }
    @Override public void gone() { }
    @Override public void dead() { setContentView(new View(this)); page.destroy(); make(); }
}
