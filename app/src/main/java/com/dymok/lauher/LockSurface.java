package com.dymok.lauher;

import android.Manifest;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.camera2.*;
import android.os.*;
import android.provider.MediaStore;
import android.view.*;
import android.widget.*;

/** Only wallpaper, clock and two user-enabled actions. No app data or authentication UI. */
final class LockSurface extends FrameLayout {
    private final Screen owner;
    private final boolean preview;
    private final Runnable leave;
    private final FrameLayout safe;
    private final WallpaperLayer photo;
    private final TextView message;
    private final Glyph torch;
    private CameraManager manager;
    private String camera;
    private boolean registered;
    private float fromX,fromY;
    private boolean sliding;
    private final CameraManager.TorchCallback torchUpdates=new CameraManager.TorchCallback(){
        @Override public void onTorchModeChanged(String id,boolean on){
            if(id.equals(camera)){torch.setSelected(on);torch.invalidate();}
        }
    };
    LockSurface(Screen s, boolean preview, Runnable leave){
        super(s);
        owner=s;this.preview=preview;this.leave=leave;
        setBackgroundColor(0xff081532);
        setClickable(true);setFocusableInTouchMode(true);
        if(!preview) {
            addView(new SmokeBackdrop(s,s.theme),new LayoutParams(-1,-1));
            photo=new WallpaperLayer(s,true);addView(photo,new LayoutParams(-1,-1));
        } else {photo=null;setBackgroundColor(Color.TRANSPARENT);}
        View tint=new View(s);
        tint.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x1b000a25,0x00031941,0x03001125,0x40020d20}));
        addView(tint,new LayoutParams(-1,-1));
        safe=new FrameLayout(s);addView(safe,new LayoutParams(-1,-1));
        if(!preview)setOnApplyWindowInsetsListener((v,i)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                safe.setPadding(in.left,in.top,in.right,in.bottom);
            }else safe.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        ClockFace clock=new ClockFace(s,true);
        safe.addView(clock,new LayoutParams(-1,-1));
        if(preview)clock.setOnLongClickListener(v->{
            s.startActivity(new Intent(s,ClockEditor.class).putExtra("lock",true));return true;
        });
        Glyph lock=new Glyph(0);
        LayoutParams top=new LayoutParams(s.dp(27),s.dp(27),Gravity.CENTER_HORIZONTAL|Gravity.TOP);
        top.topMargin=s.dp(4);safe.addView(lock,top);
        torch=new Glyph(1);
        Glyph cameraButton=new Glyph(2);
        if(s.prefs.getBoolean("lock.actions",true)){
            shortcut(torch,Gravity.LEFT,"Фонарик",this::toggleTorch);
            shortcut(cameraButton,Gravity.RIGHT,"Камера",this::openCamera);
        }
        message=s.text("Смахните вверх",14,Color.WHITE,true);
        message.setShadowLayer(s.dp(4),0,1,0x95000000);
        message.setContentDescription("Смахните вверх");
        message.setOnClickListener(v->leave.run());
        LayoutParams bottom=new LayoutParams(-2,s.dp(40),Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
        safe.addView(message,bottom);
        // Keep the Android navigation gesture area free.
        requestFocus();
    }
    private void shortcut(Glyph glyph,int side,String label,Runnable action){
        glyph.setContentDescription(label);
        glyph.setFocusable(true);
        glyph.setOnClickListener(v->action.run());
        glyph.setOnLongClickListener(v->{action.run();return true;});
        LayoutParams lp=new LayoutParams(owner.dp(54),owner.dp(54),side|Gravity.BOTTOM);
        lp.bottomMargin=owner.dp(37);lp.leftMargin=lp.rightMargin=owner.dp(34);
        safe.addView(glyph,lp);
    }
    private boolean permitted(){
        if(owner.checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)return true;
        owner.note("Включи доступ к камере в настройках блокировки Dымка");
        return false;
    }
    void visible(){
        if(photo!=null)photo.resume();
        safe.setTranslationY(0);
        if(registered||torch.getParent()==null||owner.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            manager=owner.getSystemService(CameraManager.class);
            if(manager==null)return;
            for(String id:manager.getCameraIdList()){
                CameraCharacteristics info=manager.getCameraCharacteristics(id);
                if(Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))
                    && Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(info.get(CameraCharacteristics.LENS_FACING))){
                    camera=id;manager.registerTorchCallback(torchUpdates,new Handler(Looper.getMainLooper()));registered=true;break;
                }
            }
        }catch(Exception ignored){}
    }
    void hidden(){
        if(photo!=null)photo.pause();
        if(registered){manager.unregisterTorchCallback(torchUpdates);registered=false;}
    }
    void release(){
        hidden();
        if(photo!=null)photo.release();
    }
    private void toggleTorch(){
        if(!permitted())return;
        if(manager!=null && camera!=null)try{
            manager.setTorchMode(camera,!torch.isSelected());return;
        }catch(Exception ignored){}
        owner.note("Фонарик недоступен");
    }
    private void openCamera(){
        if(!permitted())return;
        try{
            Intent i=new Intent(preview?MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA:MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE);
            owner.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS));
        }catch(RuntimeException ignored){owner.note("Камера недоступна на этом экране");}
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
            safe.animate().cancel();sliding=false;fromX=e.getX();fromY=e.getY();
        }
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
            float delta=fromY-e.getY();
            sliding=delta>owner.dp(10)&&delta>Math.abs(e.getX()-fromX);
        }
        return sliding;
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        float delta=fromY-e.getY();
        if(e.getActionMasked()==MotionEvent.ACTION_MOVE){
            if(delta>owner.dp(12)&&delta>Math.abs(e.getX()-fromX))sliding=true;
            if(sliding&&!owner.prefs.getBoolean("eco",false))safe.setTranslationY(-Math.max(0,Math.min(owner.dp(100),delta*.38f)));
        }
        if(e.getActionMasked()==MotionEvent.ACTION_UP || e.getActionMasked()==MotionEvent.ACTION_CANCEL){
            safe.animate().translationY(0).setDuration(125).start();
            if(e.getActionMasked()==MotionEvent.ACTION_UP&&sliding&&delta>owner.dp(53))leave.run();
            sliding=false;
        }
        return true;
    }
    private final class Glyph extends View{
        final int type;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path();
        final GradientDrawable backdrop;
        Glyph(int type){
            super(owner);this.type=type;
            backdrop=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0x79465267,0x8e081223,0x85142139});
            backdrop.setShape(GradientDrawable.OVAL);
            backdrop.setStroke(Math.max(1,owner.dp(1)),0x4cffffff);
        }
        @Override protected void onDraw(Canvas c){
            if(type!=0){
                backdrop.setBounds(0,0,getWidth(),getHeight());backdrop.draw(c);
                if(isSelected()||isPressed()){
                    p.setColor(isSelected()?0xffffffff:0x50ffffff);p.setStyle(Paint.Style.FILL);
                    c.drawCircle(getWidth()/2f,getHeight()/2f,getWidth()/2f,p);
                }
            }
            int save=c.save();
            float scale=getWidth()/(type==0?26f:52f);
            c.translate(getWidth()*.5f,getHeight()*.5f);c.scale(scale,scale);
            p.setColor(isSelected()?0xff101521:0xffffffff);
            p.setStyle(Paint.Style.FILL);p.setStrokeCap(Paint.Cap.ROUND);
            if(type==0){
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);
                c.drawRoundRect(-4.3f,-9,4.3f,3,4.3f,4.3f,p);
                p.setStyle(Paint.Style.FILL);c.drawRoundRect(-7,-3.3f,7,8,2.4f,2.4f,p);
            }else if(type==1){
                c.drawRoundRect(-6,-11,6,-8.6f,1,1,p);
                path.reset();path.moveTo(-6,-7.2f);path.lineTo(6,-7.2f);path.lineTo(3.2f,-2.5f);
                path.lineTo(-3.2f,-2.5f);path.close();c.drawPath(path,p);
                c.drawRoundRect(-3.3f,-4,3.3f,11,2,2,p);
                p.setColor(isSelected()?Color.WHITE:0xff142032);c.drawRoundRect(-1.3f,0,1.3f,4.2f,1.3f,1.3f,p);
            }else{
                c.drawRoundRect(-11,-6.8f,11,8,3,3,p);
                c.drawRoundRect(-5,-10,5,-4,2,2,p);
                p.setColor(0xff172236);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.7f);
                c.drawCircle(0,.3f,4.6f,p);
            }
            c.restoreToCount(save);
        }
    }
}
