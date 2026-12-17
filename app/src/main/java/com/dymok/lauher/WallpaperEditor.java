package com.dymok.lauher;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Build;
import android.view.*;
import android.widget.*;

/** Each destination has its own file and tint. The system lock wallpaper is opt-in. */
public final class WallpaperEditor extends Screen {
    private static final int PHOTO=40, VIDEO=41;
    private boolean lock, busy;
    private String key;
    private LinearLayout panel;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        lock=getIntent().getBooleanExtra("lock",false);
        key=WallpaperLayer.prefix(lock);
        canvas();
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout page=column();
        pad(page,16,12);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));

        LinearLayout bar=row();
        TextView title=text(lock?"Блокировка":"Обои",29,LIGHT,true);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.setLetterSpacing(-0.035f);
        title.setShadowLayer(dp(8),0,1,0xaa000000);
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView done=text("Готово",15,INK,true);
        touch(done,accent,24,false);
        pad(done,19,10);
        done.setMinHeight(dp(48));
        done.setOnClickListener(v->finish());
        bar.addView(done);
        page.addView(bar,box(-1,-2,0));

        ClockFace clock=new ClockFace(this,lock);
        page.addView(clock,new LinearLayout.LayoutParams(-1,dp(lock?212:160),1));

        panel=column();
        panel.setBackground(glass(30));
        pad(panel,17,17);
        page.addView(panel,box(-1,-2,12));
        controls();
    }

    private TextView label(String caption,int size,int color,boolean bold) {
        TextView t=text(caption,size,color,bold);
        t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        t.setLineSpacing(dp(2),1);
        return t;
    }

    private void controls() {
        panel.removeAllViews();
        String uri=prefs.getString(key+"uri","");
        boolean custom=!uri.isEmpty(), moving=prefs.getBoolean(key+"video",false);
        panel.addView(label(lock?"Обои блокировки":"Рабочий стол",21,LIGHT,true),box(-1,-2,0));
        status=label(custom ? (moving ? "Видео без звука" : "Фото с устройства") : "Фон темы «"+NAMES[theme]+"»",14,accent,true);
        panel.addView(status,box(-1,-2,4));
        LinearLayout choices=row();
        Button photo=button("Фото",custom && !moving);
        Button video=button("Видео",custom && moving);
        photo.setOnClickListener(v->choose(PHOTO));
        video.setOnClickListener(v->choose(VIDEO));
        choices.setBaselineAligned(false);
        choices.addView(photo,new LinearLayout.LayoutParams(0,-2,1));
        choices.addView(new Space(this),new LinearLayout.LayoutParams(dp(10),1));
        choices.addView(video,new LinearLayout.LayoutParams(0,-2,1));
        panel.addView(choices,box(-1,-2,14));
        if (custom) {
            effect("Затемнение",false);
            if(Build.VERSION.SDK_INT>=31) effect("Размытие",true);
            TextView reset=text("Вернуть фон темы",15,accent,true);
            touch(reset,0,18,false);
            reset.setMinHeight(dp(48));
            reset.setOnClickListener(v->{ if(!busy) save(null,false,null); });
            panel.addView(reset,box(-1,-2,0));
        }
        panel.addView(label(prefs.getBoolean("eco",false)
                ?"Сейчас включена экономия энергии. Вместо видео будет виден один кадр."
                :"Видео повторяется без звука, пока виден экран. В экономичном режиме остаётся один кадр.",
                13,DIM,false),box(-1,-2,8));

        if (lock) {
            View rule=new View(this);
            rule.setBackgroundColor(0x24ffffff);
            panel.addView(rule,box(-1,dp(1),15));
            Switch welcome=new Switch(this);
            welcome.setText("Показывать на экране блокировки");
            welcome.setTextColor(LIGHT);
            welcome.setTextSize(16);
            welcome.setSwitchPadding(dp(8));
            welcome.setMinHeight(dp(50));
            welcome.setChecked(prefs.getBoolean("lock.enabled",false));
            welcome.setThumbTintList(new ColorStateList(new int[][]{
                    {android.R.attr.state_checked},{}},new int[]{accent,DIM}));
            welcome.setOnCheckedChangeListener((v,on)->prefs.edit().putBoolean("lock.enabled",on).apply());
            panel.addView(welcome,box(-1,-2,5));
            panel.addView(label("Выключи экран с рабочего стола Dымка. При пробуждении появятся часы. Смахни вверх для разблокировки через Android. В других приложениях и на некоторых прошивках останется системный экран.",13,DIM,false),box(-1,-2,1));
            Switch actions=new Switch(this);
            actions.setText("Кнопки камеры и фонарика");
            actions.setTextColor(LIGHT);actions.setTextSize(16);actions.setSwitchPadding(dp(8));
            actions.setMinHeight(dp(50));actions.setChecked(prefs.getBoolean("lock.actions",true));
            actions.setOnCheckedChangeListener((btn,on)->prefs.edit().putBoolean("lock.actions",on).apply());
            panel.addView(actions,box(-1,-2,7));
            if(checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
                Button allow=button("Разрешить камеру и фонарик",false);
                allow.setOnClickListener(v->requestPermissions(new String[]{android.Manifest.permission.CAMERA},96));
                panel.addView(allow,box(-1,-2,4));
            }
            Button clock=button("Настроить часы",false);
            clock.setOnClickListener(v->startActivity(new Intent(this,ClockEditor.class).putExtra("lock",true)));
            panel.addView(clock,box(-1,-2,13));
            Button preview=button("Предпросмотр блокировки",true);
            preview.setOnClickListener(v->startActivity(new Intent(this,LockActivity.class)));
            panel.addView(preview,box(-1,-2,9));
            if (custom) {
                Button set=button("Обои для блокировки Android",false);
                set.setOnClickListener(v->{ if(!busy) confirmSystemWallpaper(Uri.parse(uri),moving); });
                panel.addView(set,box(-1,-2,9));
            }
        } else {
            Button lockEditor=button("Экран блокировки",false);
            lockEditor.setOnClickListener(v->startActivity(new Intent(this,WallpaperEditor.class).putExtra("lock",true)));
            panel.addView(lockEditor,box(-1,-2,15));
        }
    }

    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==96)controls();
    }
    private void effect(String name,boolean blur) {
        boolean disabled=blur && prefs.getBoolean("eco",false);
        String field=key+(blur?"blur":"shade");
        int amount=prefs.getInt(field,blur?0:22);
        TextView tint=label(name+(disabled?" · отключено для экономии":" · "+amount+"%"),15,disabled?DIM:LIGHT,true);
        panel.addView(tint,box(-1,-2,10));
        SeekBar slider=new SeekBar(this);
        slider.setContentDescription(name+" обоев");
        slider.setMax(blur?100:80);
        slider.setProgress(disabled?0:amount);
        slider.setEnabled(!disabled);
        slider.setAlpha(disabled ? 0.4f : 1f);
        slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setThumbTintList(ColorStateList.valueOf(accent));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s,int value,boolean user) {
                if(!user)return;
                tint.setText(name+" · "+value+"%");
                if(blur) wallpaper.setBlur(value);
                else wallpaper.setShade(value);
                prefs.edit().putInt(field,value).apply();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        panel.addView(slider,box(-1,dp(48),0));
    }

    private void choose(int request) {
        if(busy) return;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType(request==PHOTO?"image/*":"video/*")
                .putExtra(Intent.EXTRA_LOCAL_ONLY,true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try { startActivityForResult(picker,request); }
        catch (RuntimeException unavailable) { note("Не удалось открыть приложение «Файлы»"); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if ((request!=PHOTO && request!=VIDEO) || result!=RESULT_OK || data==null) return;
        Uri uri=data.getData();
        if (uri==null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            note("Выбери файл из памяти телефона");
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (RuntimeException denied) {
            note("Не удалось сохранить доступ. Выбери файл в памяти телефона.");
            return;
        }
        busy=true;
        status.setText("Подготовка обоев…");
        boolean moving=request==VIDEO;
        Context app=getApplicationContext();
        WallpaperLayer.IO.execute(()->{
            Bitmap bitmap=WallpaperLayer.read(app,uri,moving);
            runOnUiThread(()->{
                busy=false;
                if (isFinishing() || isDestroyed() || bitmap==null) {
                    revokeUnused(uri.toString());
                    if(!isFinishing() && !isDestroyed()) {
                        controls();
                        note("Файл не открылся. Попробуй другое фото или видео.");
                    }
                    return;
                }
                save(uri,moving,bitmap);
            });
        });
    }

    private void save(Uri selected,boolean moving,Bitmap bitmap) {
        String previous=prefs.getString(key+"uri","");
        if(selected!=null) WallpaperLayer.remember(selected,moving,bitmap);
        prefs.edit().putString(key+"uri",selected==null?"":selected.toString())
                .putBoolean(key+"video",moving).apply();
        revokeUnused(previous);
        wallpaper.selectionChanged();
        controls();
    }

    private void revokeUnused(String uri) {
        if (uri.isEmpty() || uri.equals(prefs.getString(WallpaperLayer.prefix(true)+"uri",""))
                || uri.equals(prefs.getString(WallpaperLayer.prefix(false)+"uri",""))) return;
        try { getContentResolver().releasePersistableUriPermission(Uri.parse(uri),Intent.FLAG_GRANT_READ_URI_PERMISSION); }
        catch (RuntimeException ignored) {}
    }

    private void confirmSystemWallpaper(Uri uri,boolean video) {
        new AlertDialog.Builder(this).setTitle("Сменить обои блокировки?")
                .setMessage("На экране блокировки Android будет "+(video?"статичный кадр видео":"выбранное фото")+
                        " с затемнением, без размытия. Часы и защита Android останутся прежними.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Установить",(d,w)->applySystemWallpaper(uri,video))
                .show();
    }

    private void applySystemWallpaper(Uri uri,boolean video) {
        busy=true;
        status.setText("Установка обоев…");
        Context app=getApplicationContext();
        int dim=prefs.getInt(key+"shade",22);
        int width=Math.max(1,base.getWidth()),height=Math.max(1,base.getHeight());
        WallpaperLayer.IO.execute(()->{
            String result;
            try {
                WallpaperManager manager=WallpaperManager.getInstance(app);
                if (!manager.isWallpaperSupported() || !manager.isSetWallpaperAllowed())
                    throw new SecurityException();
                Bitmap original=WallpaperLayer.read(app,uri,video);
                if(original==null) throw new IllegalStateException();
                float ratio=Math.min(1f,2304f/Math.max(width,height));
                int w=Math.max(1,Math.round(width*ratio)),h=Math.max(1,Math.round(height*ratio));
                Bitmap cover=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(cover);
                canvas.drawColor(INK);
                float zoom=Math.max((float)w/original.getWidth(),(float)h/original.getHeight());
                float x=(w-original.getWidth()*zoom)/2f,y=(h-original.getHeight()*zoom)/2f;
                canvas.drawBitmap(original,null,new RectF(x,y,w-x,h-y),new Paint(Paint.FILTER_BITMAP_FLAG));
                canvas.drawColor(Color.argb(255*dim/100,0,0,0));
                int id=manager.setBitmap(cover,null,false,WallpaperManager.FLAG_LOCK);
                result=id==0 ? "Устройство не приняло обои" : "Обои блокировки установлены";
            } catch (SecurityException denied) { result="На этом устройстве смена обоев запрещена"; }
            catch (Exception | OutOfMemoryError problem) { result="Не удалось установить обои блокировки"; }
            String message=result;
            runOnUiThread(()->{
                if(isDestroyed() || isFinishing())return;
                busy=false;
                controls();
                note(message);
            });
        });
    }
}
