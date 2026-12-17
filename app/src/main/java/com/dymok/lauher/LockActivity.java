package com.dymok.lauher;
import android.os.Bundle;
import android.widget.LinearLayout;

/** Editor preview only. The live surface remains within the foreground launcher. */
public final class LockActivity extends Screen {
    private LockSurface display;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);canvas();
        display=new LockSurface(this,true,this::finish);
        body.addView(display,new LinearLayout.LayoutParams(-1,-1));
    }
    @Override protected void onResume(){super.onResume();display.visible();}
    @Override protected void onPause(){display.hidden();super.onPause();}
    @Override protected void onDestroy(){display.release();super.onDestroy();}
}
