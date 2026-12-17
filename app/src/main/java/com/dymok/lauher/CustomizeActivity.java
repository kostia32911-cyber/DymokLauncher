package com.dymok.lauher;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/** Live appearance preview and remappable home gestures. */
public final class CustomizeActivity extends Screen {
    static final String[] ACTIONS = {"Все приложения","Шторка","Поиск","Виджеты",
        "Следующая страница","Предыдущая страница","Настройки Dымка","Экран блокировки",
        "Обзор страниц","Ничего"};
    static final String[] SECRET = {"Двумя пальцами вверх","Двумя пальцами вниз",
        "Двумя пальцами влево","Двумя пальцами вправо","Касание двумя пальцами"};

    private LinearLayout panel, group, rowChoices;
    private ScrollView scroll;
    private Sample sample;
    private boolean gestures;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        gestures=getIntent().getBooleanExtra("gestures",false);
        canvas();
        body.setBackgroundColor(0x39060a1a);
        LinearLayout bar=row();
        pad(bar,16,6);
        TextView title=label(gestures?"Жесты":"Оформление",22,LIGHT,true);
        title.setShadowLayer(dp(4),0,1,0xc0000000);
        bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView done=text("Готово",15,INK,true);
        touch(done,accent,24,false);
        pad(done,17,9);
        done.setMinHeight(dp(48));
        done.setOnClickListener(v->finish());
        bar.addView(done);
        body.addView(bar,box(-1,-2,0));

        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        panel=column();
        panel.setPadding(dp(14),dp(4),dp(14),dp(32));
        scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));
        if(gestures) gestureSettings();
        else {
            // Keep the sample visible above the sliders, except in compact landscape windows.
            sample=new Sample();
            LinearLayout.LayoutParams p=box(-1,dp(88),6);
            if(getResources().getConfiguration().screenHeightDp>=520) {
                p.leftMargin=p.rightMargin=dp(16);
                p.bottomMargin=dp(10);
                body.addView(sample,p);
            } else panel.addView(sample,p);
            refreshSample();
            appearance();
        }
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(state!=null) scroll.post(()->scroll.scrollTo(0,state.getInt("scroll",0)));
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("scroll",scroll.getScrollY());
        super.onSaveInstanceState(state);
    }

    private TextView label(String name,int size,int color,boolean bold) {
        TextView t=text(name,size,color,bold);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return t;
    }

    private void section(String name) {
        group=column();
        group.setBackground(shape(0xda121427,26,true));
        pad(group,16,14);
        panel.addView(group,box(-1,-2,panel.getChildCount()==0?0:12));
        group.addView(label(name,18,LIGHT,true),box(-1,-2,0));
    }

    private void hint(String value) {
        TextView t=label(value,13,DIM,false);
        t.setLineSpacing(dp(2),1);
        group.addView(t,box(-1,-2,7));
    }

    private void appearance() {
        section("Палитра  ·  "+NAMES[theme]);
        LinearLayout palette=row();
        palette.setBaselineAligned(false);
        for(int i=0;i<TINT.length;i++) {
            int value=i;
            TextView swatch=text(i==theme?"✓":"",20,INK,true);
            swatch.setSelected(i==theme);
            swatch.setContentDescription(NAMES[i]);
            touch(swatch,TINT[i],21,false);
            swatch.setOnClickListener(v->{
                if(value!=theme) {
                    prefs.edit().putInt("theme",value).apply();
                    recreate();
                }
            });
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);
            if(i>0) p.setMarginStart(dp(6));
            palette.addView(swatch,p);
        }
        group.addView(palette,box(-1,-2,12));
        slider("Стеклянный эффект","glass",65,0,100,1,"%");
        slider("Стекло папок","folderGlass",65,0,100,1,"%");

        section("Рабочий стол");
        count("Столбцы","columns",4,3,6);
        count("Ряды","rows",prefs.getBoolean("clock",false)?4:6,1,6);
        toggle("Часы на главном","clock",false);
        toggle("Подписи значков","labels",true);

        section("Значки");
        slider("Размер","iconSize",60,34,68,1,"");
        slider("Скругление","iconRadius",14,0,36,1,"");
        toggle("Нижняя панель","dock",true);
        count("Мест на панели","dockCount",4,3,5);

        section("Движение");
        slider("Длительность перехода","motion",220,0,500,10," мс");
        toggle("Экономичный режим","eco",false);
        hint("В этом режиме видеообои замирают, переходы отключаются, а стеклянные эффекты упрощаются.");
    }

    private void refreshSample() {
        sample.setBackground(glass(27));
        sample.folder=glassPanel(prefs.getInt("iconRadius",14),prefs.getInt("folderGlass",65));
        sample.invalidate();
    }

    private void toggle(String name,String key,boolean fallback) {
        Switch toggle=new Switch(this);
        toggle.setText(name);
        toggle.setTextColor(LIGHT);
        toggle.setTextSize(15);
        toggle.setMinHeight(dp(50));
        toggle.setSwitchPadding(dp(10));
        toggle.setChecked(prefs.getBoolean(key,fallback));
        toggle.setThumbTintList(new ColorStateList(new int[][]{
            {android.R.attr.state_checked},{}},new int[]{accent,DIM}));
        toggle.setOnCheckedChangeListener((button,checked)->{
            prefs.edit().putBoolean(key,checked).apply();
            if("eco".equals(key) && wallpaper!=null) wallpaper.resume();
            if("clock".equals(key) && rowChoices!=null && !prefs.contains("rows"))
                highlight(rowChoices,checked?3:5);
            refreshSample();
        });
        group.addView(toggle,box(-1,-2,3));
    }

    private void count(String name,String key,int fallback,int low,int high) {
        group.addView(label(name,15,DIM,false),box(-1,-2,13));
        LinearLayout choices=row();
        choices.setBaselineAligned(false);
        for(int i=low;i<=high;i++) {
            int value=i;
            TextView item=text(String.valueOf(i),16,LIGHT,true);
            item.setContentDescription(name+" · "+i);
            item.setMinHeight(dp(48));
            item.setOnClickListener(v->{
                prefs.edit().putInt(key,value).apply();
                highlight(choices,value-low);
                refreshSample();
            });
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);
            if(i>low) p.setMarginStart(dp(6));
            choices.addView(item,p);
        }
        if("rows".equals(key))rowChoices=choices;
        highlight(choices,prefs.getInt(key,fallback)-low);
        group.addView(choices,box(-1,-2,7));
    }

    private void highlight(LinearLayout choices,int index) {
        for(int i=0;i<choices.getChildCount();i++) {
            TextView item=(TextView)choices.getChildAt(i);
            boolean on=i==index;
            item.setSelected(on);
            item.setTextColor(on?INK:LIGHT);
            touch(item,on?accent:0x1dffffff,16,!on);
        }
    }

    private void slider(String name,String key,int fallback,int low,int high,int step,String unit) {
        LinearLayout line=row();
        int current=Math.max(low,Math.min(high,prefs.getInt(key,fallback)));
        line.addView(label(name,15,LIGHT,false),new LinearLayout.LayoutParams(0,-2,1));
        TextView value=text(current+unit,15,accent,true);
        value.setPadding(dp(8),0,0,0);
        line.addView(value);
        group.addView(line,box(-1,-2,14));
        SeekBar control=new SeekBar(this);
        control.setContentDescription(name);
        control.setMax((high-low)/step);
        control.setProgress((current-low)/step);
        control.setProgressTintList(ColorStateList.valueOf(accent));
        control.setThumbTintList(ColorStateList.valueOf(accent));
        control.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean user) {
                if(!user) return;
                int next=low+step*progress;
                value.setText(next+unit);
                prefs.edit().putInt(key,next).apply();
                if("glass".equals(key) || "folderGlass".equals(key) || "iconRadius".equals(key)) refreshSample();
                else sample.invalidate();
            }
        });
        group.addView(control,box(-1,dp(48),0));
    }

    private void gestureSettings() {
        section("На рабочем столе");
        action("↑","Смахнуть вверх","swipeUp",0,ACTIONS);
        action("↓","Смахнуть вниз","swipeDown",1,ACTIONS);
        action("→","Смахнуть вправо","swipeRight",3,ACTIONS);
        action("←","Смахнуть влево","swipeLeft",4,ACTIONS);
        action("×2","Двойное касание","doubleTap",2,ACTIONS);
        action("→←","Свести пальцы","pinch",8,ACTIONS);
        hint("Действие «Виджеты» открывает центр виджетов с первой страницы. На остальных страницах оно возвращает на предыдущую.");
        section("Скрытые приложения");
        action("••","Жест открытия","secret",0,SECRET);
        hint("Выбранный жест работает на рабочем столе Dымка. Список приложений меняется в разделе «Скрытые приложения».");
    }

    private void action(String glyph,String title,String key,int fallback,String[] options) {
        LinearLayout line=row();
        pad(line,7,9);
        touch(line,0x0affffff,17,false);
        TextView icon=text(glyph,glyph.length()>1?15:20,accent,true);
        icon.setSingleLine(true);
        icon.setBackground(shape(0x18ffffff,14,false));
        line.addView(icon,box(dp(38),dp(38),0));
        LinearLayout names=column();
        pad(names,10,0);
        names.addView(label(title,15,LIGHT,true),box(-1,-2,0));
        TextView current=label(options[choice(key,fallback,options.length)],14,accent,false);
        names.addView(current,box(-1,-2,2));
        line.addView(names,new LinearLayout.LayoutParams(0,-2,1));
        line.addView(text("›",24,DIM,false),box(dp(18),-2,0));
        line.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(title)
            .setSingleChoiceItems(options,choice(key,fallback,options.length),(dialog,index)->{
                prefs.edit().putInt(key,index).apply();
                current.setText(options[index]);
                dialog.dismiss();
            }).setNegativeButton("Отмена",null).show());
        group.addView(line,box(-1,-2,7));
    }

    private int choice(String key,int fallback,int count) {
        int value=prefs.getInt(key,fallback);
        return value>=0 && value<count?value:fallback;
    }

    /** The first tile previews a folder. Remaining tiles are decorative icon samples. */
    private final class Sample extends View {
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] colors={0xff5d92fa,0xff3ccbb1,0xffff9874,0xffac7cff,0xffff6eac};
        private GradientDrawable folder;
        Sample() {
            super(CustomizeActivity.this);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            boolean dock=prefs.getBoolean("dock",true);
            int items=dock?prefs.getInt("dockCount",4):prefs.getInt("columns",4);
            float cell=(getWidth()-dp(16))/(float)Math.max(1,items);
            float size=Math.max(1,Math.min(cell-dp(6),dp(prefs.getInt("iconSize",60))));
            float radius=Math.min(size*.5f,dp(prefs.getInt("iconRadius",14)));
            for(int i=0;i<items;i++) {
                c.save();
                c.translate(dp(8)+cell*(i+.5f)-size/2,(getHeight()-size)/2);
                if(i==0) {
                    folder.setBounds(0,0,Math.round(size),Math.round(size));
                    folder.draw(c);
                    for(int j=0;j<4;j++) {
                        float x=size*(.20f+.34f*(j%2)), y=size*(.20f+.34f*(j/2));
                        brush.setColor(colors[j]);
                        c.drawRoundRect(x,y,x+size*.26f,y+size*.26f,size*.08f,size*.08f,brush);
                    }
                } else {
                    brush.setColor(colors[(i-1)%colors.length]);
                    c.drawRoundRect(0,0,size,size,radius,radius,brush);
                    brush.setColor(Color.WHITE);
                    c.translate(size*.5f,size*.5f);
                    if(i%3==1) {
                        c.drawRoundRect(-size*.28f,-size*.21f,size*.28f,size*.19f,size*.17f,size*.17f,brush);
                        c.drawCircle(-size*.14f,size*.18f,size*.06f,brush);
                    } else if(i%3==2) {
                        c.drawCircle(0,0,size*.25f,brush);
                        brush.setColor(colors[(i-1)%colors.length]);
                        c.drawCircle(size*.05f,-size*.06f,size*.12f,brush);
                    } else {
                        c.rotate(45);
                        c.drawRoundRect(-size*.21f,-size*.21f,size*.21f,size*.21f,size*.09f,size*.09f,brush);
                    }
                }
                c.restore();
            }
        }
    }
}
