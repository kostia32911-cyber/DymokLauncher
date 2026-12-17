package com.dymok.lauher;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

/** Local widgets. Neither the calendar nor the notes require access to another app. */
public final class WidgetsActivity extends Screen {
    private static final Locale RU = new Locale("ru");
    private static final String[] IDS = {"month","note","shade"};
    private static final String[] NAMES = {"Календарь","Быстрая заметка","Управление"};
    private static final String[] WEEK = {"Пн","Вт","Ср","Чт","Пт","Сб","Вс"};
    private static final String ORDER="widget.order", SUNDAY="widget.sunday",
            SMALL="widget.compact", NOTE="widget.text";
    private final ArrayList<Integer> order = new ArrayList<>();
    private boolean fromSettings, edit, compact, sunday, swiping;
    private ScrollView scroll;
    private LinearLayout page;
    private TextView title, action;
    private int monthOffset;
    private float downX,downY;
    private String pendingKey, pendingTitle;
    private EditText draft;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        fromSettings = getIntent().getBooleanExtra("edit",false);
        edit = state==null?fromSettings:state.getBoolean("edit");
        if(state!=null) monthOffset=state.getInt("month");
        compact=prefs.getBoolean(SMALL,false);
        sunday=prefs.getBoolean(SUNDAY,false);
        for(String id:prefs.getString(ORDER,"").split(",")) {
            for(int i=0;i<IDS.length;i++) if(IDS[i].equals(id) && !order.contains(i)) order.add(i);
        }
        for(int i=0;i<IDS.length;i++) if(!order.contains(i)) order.add(i);

        canvas();
        LinearLayout header=row();
        pad(header,16,6);
        title = label("",25,LIGHT,true);
        title.setLetterSpacing(-.035f);
        header.addView(title,flex());
        action = pill("",()->{
            if(edit && fromSettings) finish();
            else {edit=!edit; render(); scroll.scrollTo(0,0);}
        });
        header.addView(action);
        body.addView(header,box(-1,-2,6));
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        page=column();
        pad(page,16,4);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        render();
        if(state!=null && state.containsKey("draft")) {
            editNote(state.getString("key"),state.getString("title"),state.getString("draft"));
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("month",monthOffset);
        state.putBoolean("edit",edit);
        if(draft!=null) {
            state.putString("draft",draft.getText().toString());
            state.putString("key",pendingKey);
            state.putString("title",pendingTitle);
        }
        super.onSaveInstanceState(state);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        switch(e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX=e.getX(); downY=e.getY(); swiping=true; break;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                swiping=false; break;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                float dx=downX-e.getX(), dy=Math.abs(downY-e.getY());
                if(dy>dp(24) && dy>Math.abs(dx)) swiping=false;
                if(swiping && dx>dp(74) && dx>1.8f*dy) {
                    swiping=false;
                    MotionEvent cancel=MotionEvent.obtain(e);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(cancel);
                    cancel.recycle();
                    finish();
                    return true;
                }
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    private LinearLayout.LayoutParams flex() {return new LinearLayout.LayoutParams(0,-2,1);}
    private TextView label(String name,int size,int color,boolean bold) {
        TextView t=text(name,size,color,bold);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return t;
    }
    private TextView pill(String name,Runnable run) {
        TextView t=text(name,15,accent,true);
        t.setMinHeight(dp(46));
        pad(t,14,6);
        touch(t,0x971c1a34,22,true);
        t.setOnClickListener(v->run.run());
        return t;
    }
    private TextView arrow(String symbol,String description,Runnable run) {
        TextView t=text(symbol,23,accent,false);
        t.setContentDescription(description);
        t.setMinWidth(dp(44)); t.setMinHeight(dp(44));
        touch(t,0x17ffffff,19,false);
        t.setOnClickListener(v->run.run());
        return t;
    }
    private LinearLayout card() {
        LinearLayout c=column();
        c.setBackground(glass(27));
        pad(c,16,compact?9:14);
        page.addView(c,box(-1,-2,compact?8:13));
        return c;
    }
    private String visibleKey(int id) {return "widget.show."+IDS[id];}
    private void render() {
        page.removeAllViews();
        title.setText(edit?"Настройка":"Виджеты");
        action.setText(edit?"Готово":"Изменить");
        if(edit) {
            editor();
            return;
        }
        for(int id:order) {
            if(!prefs.getBoolean(visibleKey(id),true)) continue;
            if(id==0) month();
            else if(id==1) quickNote();
            else controls();
        }
        if(page.getChildCount()==0) {
            LinearLayout empty=card();
            empty.addView(label("Выбери виджеты для этого экрана",19,LIGHT,true));
            empty.addView(pill("Добавить виджет",()->{edit=true;render();}),box(-1,-2,14));
        }
        TextView close=pill("К рабочему столу",this::finish);
        page.addView(close,box(-1,-2,18));
        page.addView(new Space(this),box(-1,dp(18),0));
    }
    private void editor() {
        TextView hint=label("Включи нужные виджеты и расставь их по порядку.",15,DIM,false);
        page.addView(hint,box(-1,-2,6));
        LinearLayout list=card();
        for(int i=0;i<order.size();i++) {
            final int pos=i, id=order.get(i);
            LinearLayout line=row();
            line.addView(toggle(NAMES[id],visibleKey(id),true),flex());
            TextView up=arrow("↑","Поднять "+NAMES[id],()->swap(pos,pos-1));
            TextView down=arrow("↓","Опустить "+NAMES[id],()->swap(pos,pos+1));
            if(i==0) up.setVisibility(View.INVISIBLE);
            if(i==order.size()-1) down.setVisibility(View.INVISIBLE);
            line.addView(up);
            line.addView(down,withGap(6));
            list.addView(line,box(-1,-2,i==0?0:8));
        }
        LinearLayout options=card();
        options.addView(label("Вид и календарь",18,LIGHT,true));
        options.addView(toggle("Компактный вид",SMALL,false),box(-1,-2,6));
        options.addView(toggle("Неделя с воскресенья",SUNDAY,false));
        TextView about=label("Нажми на число в календаре, чтобы оставить заметку на этот день. Записи хранятся на устройстве.",14,DIM,false);
        about.setLineSpacing(dp(2),1);
        pad(about,6,12);
        page.addView(about,box(-1,-2,4));
    }
    private LinearLayout.LayoutParams withGap(int n) {
        LinearLayout.LayoutParams p=box(-2,-2,0);
        p.setMarginStart(dp(n));
        return p;
    }
    private Switch toggle(String text,String key,boolean fallback) {
        Switch s=new Switch(this);
        s.setText(text); s.setTextSize(15); s.setTextColor(LIGHT);
        s.setMinHeight(dp(52)); s.setSwitchPadding(dp(6));
        s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{accent,DIM}));
        s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked},{}},new int[]{(accent&0xffffff)|0x77000000,0x44ffffff}));
        s.setChecked(prefs.getBoolean(key,fallback));
        s.setOnCheckedChangeListener((btn,on)->{
            prefs.edit().putBoolean(key,on).apply();
            if(key.equals(SMALL)) compact=on;
            else if(key.equals(SUNDAY)) sunday=on;
        });
        return s;
    }
    private void swap(int from,int to) {
        java.util.Collections.swap(order,from,to);
        ArrayList<String> ids=new ArrayList<>();
        for(int id:order) ids.add(IDS[id]);
        prefs.edit().putString(ORDER,TextUtils.join(",",ids)).apply();
        render();
    }

    private void changeMonth(int delta) {
        monthOffset=delta==0?0:Math.min(1200,Math.max(-1200,monthOffset+delta));
        render();
    }
    private void month() {
        LinearLayout card=card();
        Calendar today=Calendar.getInstance();
        Calendar cal=(Calendar)today.clone();
        cal.set(Calendar.DAY_OF_MONTH,1);
        cal.set(Calendar.HOUR_OF_DAY,12);
        cal.add(Calendar.MONTH,monthOffset);
        String name=new SimpleDateFormat("LLLL yyyy",RU).format(cal.getTime());
        name=name.substring(0,1).toUpperCase(RU)+name.substring(1);
        LinearLayout bar=row();
        TextView caption=label(name,19,LIGHT,true);
        bar.addView(caption,flex());
        bar.addView(arrow("‹","Предыдущий месяц",()->changeMonth(-1)));
        bar.addView(arrow("›","Следующий месяц",()->changeMonth(1)),withGap(6));
        card.addView(bar);
        LinearLayout weekdays=row();
        int start=sunday?6:0;
        for(int i=0;i<7;i++) {
            int index=(i+start)%7;
            weekdays.addView(text(WEEK[index],12,index>=5?accent:DIM,true),flex());
        }
        card.addView(weekdays,box(-1,-2,8));
        int padDays=(cal.get(Calendar.DAY_OF_WEEK)-(sunday?Calendar.SUNDAY:Calendar.MONDAY)+7)%7;
        int days=cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        SimpleDateFormat keyFormat=new SimpleDateFormat("yyyy-MM-dd",Locale.US);
        SimpleDateFormat dayFormat=new SimpleDateFormat("d MMMM yyyy",RU);
        for(int week=0;week*7<padDays+days;week++) {
            LinearLayout line=row();
            line.setBaselineAligned(false);
            for(int i=0;i<7;i++) {
                int n=week*7+i+1-padDays;
                LinearLayout.LayoutParams slot=new LinearLayout.LayoutParams(0,dp(compact?31:39),1);
                if(n<1 || n>days) {line.addView(new Space(this),slot);continue;}
                cal.set(Calendar.DAY_OF_MONTH,n);
                String key="widget.day."+keyFormat.format(cal.getTime());
                String date=dayFormat.format(cal.getTime());
                boolean selected=monthOffset==0 && n==today.get(Calendar.DAY_OF_MONTH);
                boolean marked=prefs.contains(key);
                FrameLayout cell=new FrameLayout(this);
                TextView day=text(Integer.toString(n),15,selected?INK:(i+start)%7>=5?accent:LIGHT,selected||marked);
                if(selected) day.setBackground(shape(accent,19,false));
                int size=dp(compact?29:36);
                cell.addView(day,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
                if(marked) {
                    View dot=new View(this);
                    dot.setBackground(shape(selected?INK:accent,2,false));
                    FrameLayout.LayoutParams dotPos=new FrameLayout.LayoutParams(dp(4),dp(4),Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
                    dotPos.bottomMargin=dp(3);
                    cell.addView(dot,dotPos);
                }
                cell.setContentDescription(date+(selected?", сегодня":"")+(marked?", есть заметка":""));
                cell.setOnClickListener(v->editNote(key,date,prefs.getString(key,"")));
                line.addView(cell,slot);
            }
            card.addView(line,box(-1,-2,week==0?6:0));
        }
        if(monthOffset!=0) card.addView(pill("К сегодняшнему дню",()->changeMonth(0)),box(-1,-2,6));
    }
    private void quickNote() {
        LinearLayout box=card(), line=row();
        line.addView(new Glyph(false),box(dp(38),dp(38),0));
        TextView name=label(NAMES[1],17,LIGHT,true);
        name.setPadding(dp(10),0,0,0);
        line.addView(name,flex());
        String value=prefs.getString(NOTE,"");
        line.addView(text(value.isEmpty()?"+":"›",24,accent,false));
        box.addView(line);
        TextView content=label(value.isEmpty()?"Нажми, чтобы записать мысль":value,15,value.isEmpty()?DIM:LIGHT,false);
        content.setMaxLines(compact?2:5);
        content.setEllipsize(TextUtils.TruncateAt.END);
        content.setLineSpacing(dp(2),1);
        box.addView(content,box(-1,-2,9));
        box.setFocusable(true);
        box.setOnClickListener(v->editNote(NOTE,NAMES[1],value));
    }
    private void editNote(String key,String heading,String value) {
        pendingKey=key; pendingTitle=heading;
        EditText input=new EditText(this);
        draft=input;
        input.setTextColor(LIGHT);
        input.setHintTextColor(DIM);
        input.setHint("Текст заметки");
        input.setTextSize(17);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(3); input.setMaxLines(8);
        input.setGravity(Gravity.TOP | Gravity.START);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(2000)});
        input.setText(value);
        input.setSelection(input.length());
        LinearLayout wrapper=column();
        pad(wrapper,20,12);
        wrapper.addView(input,box(-1,-2,0));
        AlertDialog dialog=new AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(heading).setView(wrapper).setNegativeButton("Отмена",null)
                .setPositiveButton("Сохранить",(d,id)->{
                    String content=input.getText().toString().trim();
                    if(content.isEmpty()) prefs.edit().remove(key).apply();
                    else prefs.edit().putString(key,content).apply();
                    render();
                }).create();
        dialog.setOnDismissListener(d->draft=null);
        dialog.setOnShowListener(d->input.requestFocus());
        if(dialog.getWindow()!=null) dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
    }
    private void controls() {
        LinearLayout card=card(), bar=row();
        bar.addView(new Glyph(true),box(dp(42),dp(42),0));
        LinearLayout words=column();
        words.setPadding(dp(12),0,dp(6),0);
        words.addView(label(NAMES[2],17,LIGHT,true));
        if(!compact) words.addView(label("Панель и уведомления",14,DIM,false));
        bar.addView(words,flex());
        bar.addView(text("›",24,accent,false));
        card.addView(bar);
        card.setFocusable(true);
        card.setOnClickListener(v->startActivity(new Intent(this,ShadeActivity.class)));
    }
    private final class Glyph extends View {
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final boolean controls;
        Glyph(boolean controls) {
            super(WidgetsActivity.this);
            this.controls=controls;
            setBackground(shape((accent&0xffffff)|0x30_000000,15,false));
            p.setColor(accent); p.setStrokeWidth(1.7f);
            p.setStrokeCap(Paint.Cap.ROUND); p.setStyle(Paint.Style.STROKE);
        }
        @Override protected void onDraw(Canvas canvas) {
            int mark=canvas.save();
            canvas.scale(getWidth()/36f,getHeight()/36f);
            if(controls) {
                canvas.drawLine(9,14,12,14,p); canvas.drawCircle(15,14,2.7f,p);
                canvas.drawLine(18,14,27,14,p);
                canvas.drawLine(9,22,18,22,p); canvas.drawCircle(21,22,2.7f,p);
                canvas.drawLine(24,22,27,22,p);
            } else {
                canvas.drawRoundRect(10,9,26,27,4,4,p);
                canvas.drawLine(14,15,22,15,p); canvas.drawLine(14,20,19,20,p);
            }
            canvas.restoreToCount(mark);
        }
    }
}
