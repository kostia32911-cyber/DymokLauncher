package com.dymok.lauher;

import android.os.Bundle;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.widget.*;

/** Optional welcome screen inside Dymok. Android's keyguard remains authoritative. */
public final class LockActivity extends Screen {
    private float downX,downY;
    private boolean leaving,dragging;
    private int slop;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        canvas();
        slop=ViewConfiguration.get(this).getScaledTouchSlop();
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.addView(new ClockFace(this,true),new LinearLayout.LayoutParams(-1,0,1));
        TextView dismiss=text("↑   Смахни вверх",16,LIGHT,true);
        dismiss.setContentDescription("Закрыть заставку");
        dismiss.setMinHeight(dp(52));
        pad(dismiss,23,13);
        touch(dismiss,0x78191830,28,true);
        dismiss.setOnClickListener(v->leave());
        LinearLayout.LayoutParams lp=box(-2,-2,10);
        lp.bottomMargin=dp(24);
        body.addView(dismiss,lp);
    }

    private void leave() {
        if(leaving)return;
        leaving=true;
        if(prefs.getBoolean("eco",false)) { finish(); return; }
        body.animate().translationY(-dp(145)).alpha(0f).setDuration(165)
                .setInterpolator(new DecelerateInterpolator()).withEndAction(this::finish).start();
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if(leaving)return true;
        float x=event.getX(), y=event.getY();
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN) {
            body.animate().cancel();
            downX=x;
            downY=y;
            dragging=false;
        }
        float travel=downY-y;
        if(action==MotionEvent.ACTION_MOVE && !dragging && travel>slop && travel>Math.abs(downX-x)) {
            dragging=true;
            MotionEvent cancel=MotionEvent.obtain(event);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.dispatchTouchEvent(cancel);
            cancel.recycle();
        }
        if(dragging) {
            if(action==MotionEvent.ACTION_UP && travel>=dp(58)) {
                leave();
            } else if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL) {
                dragging=false;
                body.animate().translationY(0).alpha(1).setDuration(120).start();
            } else {
                float amount=Math.max(0,Math.min(1f,travel/dp(190)));
                body.setTranslationY(-dp(98)*amount);
                body.setAlpha(1f-amount*.78f);
            }
            return true;
        }
        return super.dispatchTouchEvent(event);
    }
}
