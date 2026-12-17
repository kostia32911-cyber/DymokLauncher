package com.dymok.lauher;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.ArrayList;
import java.util.Locale;

public final class ClockEditor extends Screen {
    private static final int[] COLORS = {
        Color.WHITE,0xffd5c7ff,0xffffb9de,0xffff9a97,0xffffc98c,0xffffef9e,
        0xffacffbf,0xff8ff6ec,0xff96cfff,0xff8493ff,0xff19192d
    };
    private static final String[] STYLES = {
        "Средний","Тончайший","Лёгкий","Плотный","Узкий","Сжатый жирный",
        "Книжный","Курсив","Моно","Моно жирный","Наклонный","Плотный наклонный","Скруглённый"
    };
    private boolean lock;
    private String prefix;
    private ClockFace preview;
    private LinearLayout panel;
    private SeekBar horizontal,vertical;
    private final ArrayList<View> swatches = new ArrayList<>();
    private TextView custom;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        lock = getIntent().getBooleanExtra("lock",false);
        prefix = ClockFace.prefix(lock);
        build();
    }
    private int read(String name,int fallback) { return prefs.getInt(prefix+name,fallback); }
    private void save(String name,int value) {
        prefs.edit().putInt(prefix+name,value).apply();
        preview.refresh();
    }
    private TextView action(String label, boolean primary, Runnable fn) {
        TextView t = text(label,15,primary?INK:LIGHT,true);
        pad(t,14,9);
        touch(t,primary?accent:0x21ffffff,21,!primary);
        t.setMinHeight(dp(44));
        t.setOnClickListener(v->fn.run());
        return t;
    }
    private void build() {
        canvas();
        LinearLayout bar = row();
        pad(bar,14,6);
        TextView title = text(lock?"Часы блокировки":"Часы на главном",20,LIGHT,true);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        bar.addView(action("Готово",true,this::finish));
        body.addView(bar,box(-1,-2,0));
        preview = new ClockFace(this,lock);
        draggable();
        // Keep the result visible while scrolling through the controls.
        int screen = getResources().getConfiguration().screenHeightDp;
        int height = Math.max(82,Math.min(lock?270:205, Math.round(screen*.30f)));
        body.addView(preview,box(-1,dp(height),0));
        TextView hint = text("Перетащи часы, чтобы изменить положение",13,LIGHT,false);
        pad(hint,12,8);
        body.addView(hint,box(-1,-2,0));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(glass(30));
        panel = column();
        panel.setPadding(dp(18),dp(17),dp(18),dp(26));
        scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));

        if(lock)panel.addView(action("Вернуть стеклянные часы",false,this::resetClock),box(-1,-2,0));
        group("Шрифт",lock?12:0);
        fonts();
        slider("Размер","size",38,180,ClockFace.defaultSize(lock));
        slider("Высота цифр, %","height",70,215,ClockFace.defaultHeight(lock));
        slider("Толщина","weight",0,100,ClockFace.defaultWeight(lock));
        group("Цвет и свет",22);
        palette();
        options("effect",ClockFace.defaultEffect(lock),"Матовый","Тень","Стекло","Неон");
        slider("Непрозрачность, %","opacity",15,100,100);
        group("Время",22);
        options("layout",0,"В строку","В два ряда");
        options("format",0,"24 часа","12 часов");
        group("Дата",22);
        options("date",lock?1:2,"Скрыть","Сверху","Снизу");
        options("dateStyle",0,"День недели","Месяц","Цифры");
        slider("Размер даты","dateSize",10,30,ClockFace.defaultDateSize(lock));
        group("Положение",22);
        horizontal = slider("По горизонтали","x",0,100,50);
        vertical = slider("По вертикали","y",0,100,ClockFace.defaultY(lock));
        panel.addView(action("По центру",false,()->position(50,50,true)),box(-1,-2,10));
        if(!lock)panel.addView(action("Вернуть начальный вид",false,this::resetClock),box(-1,-2,12));
    }
    private void group(String name,int top) {
        TextView v = text(name,18,LIGHT,true);
        v.setGravity(Gravity.START);
        panel.addView(v,box(-1,-2,top));
    }
    private LinearLayout strip() {
        HorizontalScrollView scroller = new HorizontalScrollView(this);
        scroller.setHorizontalScrollBarEnabled(false);
        LinearLayout list = row();
        scroller.addView(list,new HorizontalScrollView.LayoutParams(-2,-2));
        panel.addView(scroller,box(-1,-2,10));
        return list;
    }
    private void highlight(LinearLayout list,int selected,int radius) {
        for(int i=0;i<list.getChildCount();i++) {
            TextView t = (TextView)list.getChildAt(i);
            boolean on = i==selected;
            t.setSelected(on);
            t.setTextColor(on?INK:LIGHT);
            touch(t,on?accent:0x19ffffff,radius,!on);
        }
    }
    private TextView roundedSample() {
        return new TextView(this){
            final Path path=ClockFace.rounded("09",ClockFace.defaultWeight(true));
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
            final RectF rect=new RectF();
            @Override protected void onDraw(Canvas canvas){
                path.computeBounds(rect,true);
                float factor=Math.min(getWidth()*.66f/rect.width(),getHeight()*.6f/rect.height());
                int saved=canvas.save();
                canvas.translate(getWidth()*.5f,getHeight()*.5f);
                canvas.scale(factor,factor);
                canvas.translate(-rect.centerX(),-rect.centerY());
                paint.setColor(getCurrentTextColor());
                canvas.drawPath(path,paint);
                canvas.restoreToCount(saved);
            }
        };
    }
    private void fonts() {
        LinearLayout list = strip();
        for(int i=0;i<ClockFace.FONT_COUNT;i++) {
            final int choice = lock?(i==0?ClockFace.ROUND:i-1):i;
            final int index = i;
            TextView t = choice==ClockFace.ROUND?roundedSample():text("09",31,LIGHT,false);
            t.setTypeface(ClockFace.font(choice));
            t.setContentDescription(STYLES[choice]);
            t.setOnClickListener(v->{ save("font",choice); highlight(list,index,18); });
            LinearLayout.LayoutParams lp = box(dp(64),dp(58),0);
            lp.setMarginEnd(dp(8));
            list.addView(t,lp);
        }
        int selected = Math.max(0,Math.min(ClockFace.FONT_COUNT-1,read("font",ClockFace.defaultFont(lock))));
        int current = lock?(selected==ClockFace.ROUND?0:selected+1):selected;
        highlight(list,current,18);
        list.post(()->((HorizontalScrollView)list.getParent()).scrollTo(
                Math.max(0,list.getChildAt(current).getLeft()-dp(70)),0));
    }
    private void options(String key,int fallback,String... labels) {
        LinearLayout list = row();
        list.setBaselineAligned(false);
        for(int i=0;i<labels.length;i++) {
            final int choice = i;
            TextView t = text(labels[i],14,LIGHT,true);
            pad(t,2,9);
            t.setMinHeight(dp(46));
            t.setOnClickListener(v->{save(key,choice); highlight(list,choice,16);});
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,-2,1);
            if(i!=0) lp.setMarginStart(dp(5));
            list.addView(t,lp);
        }
        highlight(list,read(key,fallback),16);
        panel.addView(list,box(-1,-2,11));
    }
    private SeekBar track(String name,int max,int value,int tint) {
        SeekBar s = new SeekBar(this);
        s.setMax(max);
        s.setProgress(value);
        s.setContentDescription(name);
        s.setProgressTintList(ColorStateList.valueOf(tint));
        s.setThumbTintList(ColorStateList.valueOf(tint));
        s.setProgressBackgroundTintList(ColorStateList.valueOf(0x55ffffff));
        return s;
    }
    private abstract static class Change implements SeekBar.OnSeekBarChangeListener {
        public void onStartTrackingTouch(SeekBar s) {}
        public void onStopTrackingTouch(SeekBar s) {}
    }
    private SeekBar slider(String title,String key,int min,int max,int fallback) {
        int initial = read(key,fallback);
        LinearLayout labels = row();
        TextView label = text(title,15,LIGHT,false);
        label.setGravity(Gravity.START);
        labels.addView(label,new LinearLayout.LayoutParams(0,-2,1));
        TextView value = text(Integer.toString(initial),15,accent,true);
        labels.addView(value);
        panel.addView(labels,box(-1,-2,15));
        SeekBar slider = track(title,max-min,initial-min,accent);
        slider.setOnSeekBarChangeListener(new Change() {
            @Override public void onProgressChanged(SeekBar s,int progress,boolean user) {
                value.setText(Integer.toString(progress+min));
                if(user) save(key,progress+min);
            }
        });
        panel.addView(slider,box(-1,dp(42),0));
        return slider;
    }
    private void palette() {
        LinearLayout list = strip();
        custom = action("Свой цвет",false,this::colorDialog);
        list.addView(custom);
        swatches.clear();
        for(int color:COLORS) {
            View dot = new View(this);
            dot.setContentDescription(hex(color));
            dot.setFocusable(true);
            dot.setOnClickListener(v->{save("color",color); markColor();});
            LinearLayout.LayoutParams lp = box(dp(44),dp(44),0);
            lp.setMarginStart(dp(8));
            list.addView(dot,lp);
            swatches.add(dot);
        }
        markColor();
    }
    private static String hex(int color) {
        return String.format(Locale.US,"#%06X",color & 0x00ffffff);
    }
    private void markColor() {
        int current = read("color",Color.WHITE);
        boolean own = true;
        for(int i=0;i<COLORS.length;i++) {
            boolean on = current==COLORS[i];
            if(on) own=false;
            GradientDrawable fill = shape(COLORS[i],22,false);
            fill.setStroke(dp(on?4:1),on?0xff6961ce:0x4cffffff);
            swatches.get(i).setBackground(fill);
            swatches.get(i).setSelected(on);
        }
        custom.setText(own?hex(current):"Свой цвет");
        custom.setTextColor(own?INK:LIGHT);
        touch(custom,own?accent:0x21ffffff,21,!own);
    }
    private void colorDialog() {
        int c = read("color",Color.WHITE);
        int[] rgb = {Color.red(c),Color.green(c),Color.blue(c)};
        int[] tint = {0xffff9292,0xff96eeb4,0xff85beff};
        String[] channels = {"Красный","Зелёный","Синий"};
        LinearLayout layout = column();
        pad(layout,20,16);
        layout.setBackgroundColor(INK);
        TextView sample = text("",22,LIGHT,true);
        layout.addView(sample,box(-1,dp(64),0));
        Runnable refresh = ()->{
            int current = Color.rgb(rgb[0],rgb[1],rgb[2]);
            sample.setBackground(shape(current,18,true));
            sample.setTextColor(Color.luminance(current)>.32f?INK:LIGHT);
            sample.setText(hex(current));
        };
        refresh.run();
        for(int i=0;i<3;i++) {
            final int index = i;
            layout.addView(text(channels[i],14,tint[i],true),box(-1,-2,12));
            SeekBar ch = track(channels[i],255,rgb[i],tint[i]);
            ch.setOnSeekBarChangeListener(new Change() {
                @Override public void onProgressChanged(SeekBar s,int progress,boolean user) {
                    rgb[index]=progress;
                    refresh.run();
                }
            });
            layout.addView(ch,box(-1,dp(44),0));
        }
        new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                .setView(layout).setNegativeButton("Отмена",null)
                .setPositiveButton("Применить",(dialog,id)->{
                    save("color",Color.rgb(rgb[0],rgb[1],rgb[2]));
                    markColor();
                }).show();
    }
    private void position(int x,int y,boolean persist) {
        horizontal.setProgress(x);
        vertical.setProgress(y);
        preview.move(x,y);
        if(persist) prefs.edit().putInt(prefix+"x",x).putInt(prefix+"y",y).apply();
    }
    private static int shift(int initial,float delta,float travel) {
        if(travel<1) return initial;
        return Math.max(0,Math.min(100,initial+Math.round(delta*100/travel)));
    }
    private void draggable() {
        preview.setOnTouchListener(new View.OnTouchListener() {
            float downX,downY;
            int x,y;
            @Override public boolean onTouch(View view,MotionEvent event) {
                switch(event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX=event.getX();
                        downY=event.getY();
                        x=horizontal.getProgress();
                        y=vertical.getProgress();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                    case MotionEvent.ACTION_UP:
                        position(shift(x,event.getX()-downX,preview.travelX()),
                                 shift(y,event.getY()-downY,preview.travelY()),
                                 event.getActionMasked()==MotionEvent.ACTION_UP);
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        position(x,y,false);
                        return true;
                    default: return true;
                }
            }
        });
    }
    private void resetClock() {
        new AlertDialog.Builder(this).setTitle("Сбросить вид часов?")
                .setMessage(lock?"Вернётся исходный стиль с крупными скруглёнными цифрами и датой над ними. Обои и часы на рабочем столе сохранятся.":"Изменятся только часы на главном экране.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Сбросить",(dialog,id)->{
                    android.content.SharedPreferences.Editor edit = prefs.edit();
                    for(String k:prefs.getAll().keySet()) if(k.startsWith(prefix)) edit.remove(k);
                    edit.apply();
                    build();
                }).show();
    }
}
