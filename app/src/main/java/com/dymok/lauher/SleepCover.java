package com.dymok.lauher;

import android.app.KeyguardManager;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.FrameLayout;

/** Only attach a cover to an already visible home screen. Never launch from the background. */
final class SleepCover extends BroadcastReceiver {
    private final MainActivity host;
    private final PowerManager power;
    private final KeyguardManager keyguard;
    private LockSurface surface;
    private boolean registered,running,returning,waiting;
    private long paused,unfocused;
    SleepCover(MainActivity host){
        this.host=host;
        power=host.getSystemService(PowerManager.class);
        keyguard=host.getSystemService(KeyguardManager.class);
        IntentFilter f=new IntentFilter(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_USER_PRESENT);
        try{
            if(Build.VERSION.SDK_INT>=33)host.registerReceiver(this,f,Context.RECEIVER_NOT_EXPORTED);
            else host.registerReceiver(this,f);
            registered=true;
        }catch(RuntimeException ignored){}
    }
    boolean showing(){return surface!=null;}
    private boolean locked(){return keyguard!=null&&(keyguard.isKeyguardLocked()||keyguard.isDeviceLocked());}
    private boolean interactive(){return power!=null&&power.isInteractive();}
    private void above(boolean enable){
        if(Build.VERSION.SDK_INT>=27)host.setShowWhenLocked(enable);
        else if(enable)host.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
        else host.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED);
    }
    void focus(boolean hasFocus){
        if(hasFocus){unfocused=0;if(showing()&&interactive())wake();}
        else unfocused=SystemClock.elapsedRealtime();
    }
    void resume(){
        running=true;
        if(!showing())return;
        host.wallpaper.pause();
        if(interactive())wake();
    }
    void pause(){
        if(!interactive())sleep();
        paused=SystemClock.elapsedRealtime();running=false;
        if(showing())surface.hidden();
    }
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        if(Intent.ACTION_SCREEN_OFF.equals(action))sleep();
        else if(showing()&&Intent.ACTION_SCREEN_ON.equals(action))wake();
        else if(showing()&&Intent.ACTION_USER_PRESENT.equals(action))checkUnlocked();
    }
    private void sleep(){
        if(showing()){
            surface.hidden();return;
        }
        long now=SystemClock.elapsedRealtime();
        if(!host.prefs.getBoolean("lock.enabled",false)||host.isFinishing()||host.isDestroyed()
            ||(!running&&(paused==0||now-paused>1400))||(unfocused>0&&now-unfocused>1400)
            ||keyguard==null||host.isInMultiWindowMode())return;
        host.prepareCover();
        host.body.setVisibility(View.INVISIBLE);
        host.wallpaper.pause();host.wallpaper.setVisibility(View.INVISIBLE);
        surface=new LockSurface(host,false,this::unlock);
        host.base.addView(surface,new FrameLayout.LayoutParams(-1,-1));
        surface.requestApplyInsets();
        // Keep all user content hidden until the system confirms that the keyguard is gone.
        above(true);
    }
    private void wake(){
        if(!showing())return;
        if(running)surface.visible();
        if(!locked())surface.postDelayed(this::checkUnlocked,340);
    }
    private void checkUnlocked(){
        if(!showing() || !interactive() || locked())return;
        remove();
    }
    void unlock(){
        if(!showing()||waiting)return;
        if(!locked()){remove();return;}
        if(Build.VERSION.SDK_INT>=26){
            waiting=true;
            try{
                keyguard.requestDismissKeyguard(host,new KeyguardManager.KeyguardDismissCallback(){
                    @Override public void onDismissSucceeded(){
                        waiting=false;checkUnlocked();
                        if(showing())surface.postDelayed(SleepCover.this::checkUnlocked,300);
                    }
                    @Override public void onDismissCancelled(){waiting=false;}
                    @Override public void onDismissError(){waiting=false;nativeLock();}
                });
                return;
            }catch(RuntimeException unavailable){waiting=false;}
        }
        nativeLock();
    }
    private void nativeLock(){
        above(false);
        if(showing())surface.postDelayed(this::checkUnlocked,400);
    }
    private void remove(){
        if(!showing()||returning)return;
        returning=true;waiting=false;
        above(false);
        LockSurface previous=surface;surface=null;
        previous.release();host.base.removeView(previous);
        host.wallpaper.setVisibility(View.VISIBLE);
        host.body.setVisibility(View.VISIBLE);
        if(running){host.wallpaper.resume();host.updateAfterCover();}
        returning=false;
    }
    void close(){
        if(registered)host.unregisterReceiver(this);
        if(showing()){above(false);surface.release();surface=null;}
    }
}
