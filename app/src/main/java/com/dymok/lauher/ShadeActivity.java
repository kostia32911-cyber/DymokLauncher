package com.dymok.lauher;

import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/** A control panel scoped to the launcher. Each shortcut opens a real Android panel. */
public final class ShadeActivity extends Screen {
    private static final String OPACITY="shade.opacity", PREVIEW="shade.preview",
            FEED="shade.feed", ORDER="shade.order", COMPACT="shade.compact";
    private static final String[] IDS={"wifi","bluetooth","sound","display","location","settings","plane","apps"};
    private static final String[] LABELS={"Wi-Fi","Bluetooth","Звук","Экран","Геолокация","Настройки","Авиарежим","Приложения"};
    private static final String[] SYSTEM_ACTIONS={Settings.ACTION_WIFI_SETTINGS,Settings.ACTION_BLUETOOTH_SETTINGS,
            Settings.ACTION_SOUND_SETTINGS,Settings.ACTION_DISPLAY_SETTINGS,Settings.ACTION_LOCATION_SOURCE_SETTINGS,
            Settings.ACTION_SETTINGS,Settings.ACTION_AIRPLANE_MODE_SETTINGS,Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS};

    private final List<Integer> order = new ArrayList<>();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable refresh = this::renderNotifications;
    private LinearLayout page, feed, controls;
    private boolean edit, listening, refreshPending;
    private int opacity;
    private float downY;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        edit = getIntent().getBooleanExtra("edit",false);
        canvas();
        body.setBackgroundColor(0x88131122);
        LinearLayout header=row();
        pad(header,16,6);
        TextView title=label(edit?"Шторка":"Управление",24,LIGHT,true);
        title.setLetterSpacing(-0.035f);
        header.addView(title,flex());
        TextView action=text(edit?"Готово":"Настроить",14,accent,true);
        action.setMinHeight(dp(48));
        pad(action,12,4);
        touch(action,0x8217142c,22,true);
        action.setOnClickListener(v->{
            if (edit) finish();
            else startActivity(new Intent(this,ShadeActivity.class).putExtra("edit",true));
        });
        header.addView(action);
        body.addView(header,box(-1,-2,6));
        if (!edit) {
            header.setOnTouchListener((v,e)->{
                if (e.getActionMasked()==MotionEvent.ACTION_DOWN) downY=e.getRawY();
                if (e.getActionMasked()==MotionEvent.ACTION_UP && downY-e.getRawY()>dp(44)) finish();
                return true;
            });
        }
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page=column();
        pad(page,16,10);
        scroll.addView(page,new ScrollView.LayoutParams(-1,-2));
    }

    @Override protected void onResume() {
        super.onResume();
        order.clear();
        for (String id : prefs.getString(ORDER,"").split(",")) {
            for (int i=0;i<IDS.length;i++) if (id.equals(IDS[i]) && !order.contains(i)) order.add(i);
        }
        for (int i=0;i<IDS.length;i++) if (!order.contains(i)) order.add(i);
        opacity=Math.max(25,Math.min(95,prefs.getInt(OPACITY,65)));
        page.removeAllViews();
        if (edit) editor();
        else {
            tileGrid();
            if (prefs.getBoolean(FEED,true)) {
                section("Уведомления");
                feed=column();
                page.addView(feed,box(-1,-2,0));
                listening=true;
                DymokNotifications.attach(this);
                renderNotifications();
            }
            TextView close=text("Закрыть",15,LIGHT,true);
            touch(close,0x6a19172d,22,true);
            close.setMinHeight(dp(48));
            close.setOnClickListener(v->finish());
            page.addView(close,box(-1,-2,20));
        }
    }

    @Override protected void onPause() {
        listening=false;
        refreshPending=false;
        DymokNotifications.detach(this);
        main.removeCallbacks(refresh);
        if (feed!=null) feed.removeAllViews();
        feed=null;
        super.onPause();
    }

    private TextView label(String value,int sp,int color,boolean bold) {
        TextView t=text(value,sp,color,bold);
        t.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        return t;
    }

    private LinearLayout.LayoutParams flex() {
        return new LinearLayout.LayoutParams(0,-2,1);
    }

    private void section(String value) {
        TextView title=label(value,19,LIGHT,true);
        title.setShadowLayer(dp(4),0,1,0xaa0e0b1c);
        page.addView(title,box(-1,-2,20));
    }

    private GradientDrawable glass() {
        GradientDrawable g=glass(24);
        if (!prefs.getBoolean("eco",false)) g.setAlpha(255*opacity/100);
        return g;
    }

    private void tileFinish(View v) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                glass(),shape(Color.WHITE,24,false)));
        v.setFocusable(true);
    }

    private LinearLayout block() {
        LinearLayout b=column();
        pad(b,16,14);
        b.setBackground(glass());
        return b;
    }

    private boolean enabled(int id) { return prefs.getBoolean("shade.tile."+IDS[id],id<6); }

    private void tileGrid() {
        boolean narrow=getResources().getConfiguration().screenWidthDp<320 ||
                getResources().getConfiguration().fontScale>1.3f;
        int cols=narrow?1:(getResources().getConfiguration().screenWidthDp>=600?3:2);
        int n=0;
        LinearLayout line=null;
        for (int id : order) if (enabled(id)) {
            if (n%cols==0) {
                line=row();
                page.addView(line,box(-1,-2,n==0?0:10));
            }
            LinearLayout.LayoutParams p=flex();
            p.height=-1;
            if (n%cols!=0) p.leftMargin=dp(10);
            line.addView(tile(id),p);
            n++;
        }
    }

    private LinearLayout tile(int id) {
        boolean compact=prefs.getBoolean(COMPACT,false);
        LinearLayout b=column(), top=row();
        pad(b,compact?10:14,12);
        tileFinish(b);
        ShadeGlyph icon=new ShadeGlyph(this,IDS[id],accent);
        icon.setBackground(shape(0x281e1a36,18,false));
        pad(icon,6,6);
        top.addView(icon,box(dp(36),dp(36),0));
        b.addView(top,box(-1,-2,0));
        TextView label=label(LABELS[id],compact?14:16,LIGHT,true);
        if (compact) {
            pad(label,5,0);
            top.addView(label,flex());
        } else {
            top.addView(new View(this),flex());
            top.addView(new ShadeGlyph(this,"open",DIM),box(dp(18),dp(18),0));
            b.addView(label,box(-1,-2,8));
        }
        b.setContentDescription(LABELS[id]+", открыть системные настройки");
        b.setOnClickListener(v->openShortcut(id));
        return b;
    }

    private void openShortcut(int id) {
        if (Build.VERSION.SDK_INT>=29) {
            if ("wifi".equals(IDS[id]) && launch(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) return;
            if ("sound".equals(IDS[id]) && launch(Settings.Panel.ACTION_VOLUME)) return;
        }
        if (!launch(SYSTEM_ACTIONS[id])) {
            note("На этом телефоне раздел недоступен");
            launch(Settings.ACTION_SETTINGS);
        }
    }

    private boolean launch(String action) {
        try {
            startActivity(new Intent(action));
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private void editor() {
        LinearLayout sample=block();
        page.addView(sample,box(-1,-2,0));
        LinearLayout line=row();
        line.addView(label("Плотность стекла",16,LIGHT,true),flex());
        TextView number=text(opacity+"%",15,accent,true);
        line.addView(number);
        sample.addView(line,box(-1,-2,0));
        SeekBar slider=new SeekBar(this);
        slider.setMax(70);
        slider.setProgress(opacity-25);
        slider.setProgressTintList(ColorStateList.valueOf(accent));
        slider.setThumbTintList(ColorStateList.valueOf(accent));
        slider.setContentDescription("Плотность стекла");
        slider.setEnabled(!prefs.getBoolean("eco",false));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar,int progress,boolean fromUser) {
                if (!fromUser) return;
                opacity=progress+25;
                number.setText(opacity+"%");
                sample.setBackground(glass());
                if (!bar.isPressed()) prefs.edit().putInt(OPACITY,opacity).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {
                prefs.edit().putInt(OPACITY,opacity).apply();
            }
        });
        sample.addView(slider,box(-1,dp(48),3));
        if (!slider.isEnabled()) sample.addView(label(
                "В экономичном режиме стекло отключено.",13,DIM,false),box(-1,-2,0));
        sample.addView(toggle("Компактные плитки",COMPACT,false),box(-1,-2,0));
        section("Уведомления");
        LinearLayout b=block();
        b.addView(toggle("Показывать раздел",FEED,true),box(-1,-2,0));
        b.addView(toggle("Текст уведомлений",PREVIEW,false),box(-1,-2,0));
        b.addView(label("Текст виден, только если приложение разрешает показывать его всем.",13,DIM,false),box(-1,-2,3));
        b.addView(accessButton(DymokNotifications.allowed(this)),box(-1,-2,12));
        page.addView(b,box(-1,-2,10));
        section("Быстрые действия");
        page.addView(label("Выбери плитки и измени их порядок стрелками.",14,DIM,false),box(-1,-2,5));
        controls=column();
        page.addView(controls,box(-1,-2,3));
        editControls();
    }

    private Switch toggle(String title,String key,boolean defaultValue) {
        Switch toggle=new Switch(this);
        toggle.setText(title);
        toggle.setTextColor(LIGHT);
        toggle.setTextSize(15);
        toggle.setMinHeight(dp(48));
        toggle.setSwitchPadding(dp(6));
        toggle.setChecked(prefs.getBoolean(key,defaultValue));
        toggle.setOnCheckedChangeListener((v,checked)->prefs.edit().putBoolean(key,checked).apply());
        return toggle;
    }

    private void editControls() {
        controls.removeAllViews();
        for (int id : order) {
            LinearLayout line=row();
            line.setBackground(glass());
            pad(line,10,5);
            Switch visible=toggle(LABELS[id],"shade.tile."+IDS[id],id<6);
            visible.setOnCheckedChangeListener((v,on)->{
                if (!on) {
                    int count=0;
                    for (int value : order) if (enabled(value)) count++;
                    if (count<=1) {
                        v.setChecked(true);
                        note("Оставь хотя бы одну плитку");
                        return;
                    }
                }
                prefs.edit().putBoolean("shade.tile."+IDS[id],on).apply();
            });
            line.addView(visible,flex());
            for (int direction : new int[]{-1,1}) {
                int from=order.indexOf(id), to=from+direction;
                TextView arrow=text(direction<0?"↑":"↓",22,accent,true);
                touch(arrow,0,18,false);
                arrow.setContentDescription(LABELS[id]+(direction<0?" выше":" ниже"));
                if (to<0 || to>=order.size()) arrow.setVisibility(View.INVISIBLE);
                else arrow.setOnClickListener(v->{
                    Collections.swap(order,from,to);
                    List<String> ids=new ArrayList<>();
                    for (int key : order) ids.add(IDS[key]);
                    prefs.edit().putString(ORDER,TextUtils.join(",",ids)).apply();
                    editControls();
                });
                line.addView(arrow,box(dp(48),dp(48),0));
            }
            controls.addView(line,box(-1,-2,6));
        }
    }

    private Button accessButton(boolean granted) {
        Button button=button(granted?"Управлять доступом":"Подключить",!granted);
        button.setOnClickListener(v->new AlertDialog.Builder(this)
                .setTitle("Доступ к уведомлениям")
                .setMessage("Android разрешит Дымку читать уведомления, включая личные сообщения и коды, и убирать их. Дымок показывает их только в открытой шторке, не сохраняет и не отправляет. Скрытые приложения исключены. Отключить доступ можно в том же разделе Android.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("К настройкам",(d,w)->{
                    if (!launch(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        note("Открой в настройках Android раздел «Доступ к уведомлениям»");
                }).show());
        return button;
    }

    void notificationsChanged() {
        if (listening && !refreshPending) {
            refreshPending=true;
            main.postDelayed(refresh,180);
        }
    }

    private void renderNotifications() {
        refreshPending=false;
        if (!listening || feed==null) return;
        feed.removeAllViews();
        if (!DymokNotifications.unlocked(this)) return;
        if (!DymokNotifications.allowed(this)) {
            LinearLayout b=block();
            LinearLayout top=row();
            top.addView(new ShadeGlyph(this,"bell",accent),box(dp(26),dp(26),0));
            TextView t=label("Чтобы видеть уведомления здесь, разреши доступ в Android.",14,LIGHT,false);
            pad(t,10,0);
            top.addView(t,flex());
            b.addView(top,box(-1,-2,0));
            b.addView(accessButton(false),box(-1,-2,14));
            feed.addView(b,box(-1,-2,10));
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ArrayList<StatusBarNotification> items=DymokNotifications.current(this);
        if (items==null || items.isEmpty()) {
            LinearLayout b=block();
            b.addView(label(items==null?"Служба уведомлений пока недоступна":"Новых уведомлений нет",15,LIGHT,false));
            if (items==null) b.addView(accessButton(true),box(-1,-2,10));
            feed.addView(b,box(-1,-2,10));
            return;
        }
        java.text.DateFormat clock=DateFormat.getTimeFormat(this);
        for (StatusBarNotification item : items) {
            if (feed.getChildCount()>=40) {
                feed.addView(text("Показаны 40 последних уведомлений",13,DIM,false),box(-1,-2,12));
                break;
            }
            feed.addView(notification(item,clock.format(new Date(item.getPostTime()))),box(-1,-2,8));
        }
    }

    private View notification(StatusBarNotification item,String time) {
        String key=item.getKey(), name=item.getPackageName();
        try {
            name=getPackageManager().getApplicationLabel(
                    getPackageManager().getApplicationInfo(name,0)).toString();
        } catch (Exception ignored) { }
        LinearLayout card=row(), info=column(), line=row();
        pad(card,8,6);
        card.setBackground(glass());
        pad(info,8,8);
        info.setMinimumHeight(dp(48));
        info.setGravity(Gravity.CENTER_VERTICAL);
        TextView app=label(name,15,LIGHT,true);
        app.setSingleLine(true);
        app.setEllipsize(TextUtils.TruncateAt.END);
        line.addView(app,flex());
        line.addView(text(time,13,DIM,false));
        info.addView(line,box(-1,-2,0));
        Notification notice=item.getNotification();
        if (prefs.getBoolean(PREVIEW,false) && notice.visibility==Notification.VISIBILITY_PUBLIC) {
            String preview=preview(notice);
            if (!preview.isEmpty()) {
                TextView text=label(preview,14,DIM,false);
                text.setMaxLines(3);
                text.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(text,box(-1,-2,4));
            }
        }
        if (notice.contentIntent!=null) {
            touch(info,0,18,false);
            info.setOnClickListener(v->openNotification(key));
        }
        card.addView(info,flex());
        if (item.isClearable()) {
            TextView close=text("×",24,LIGHT,false);
            close.setContentDescription("Убрать уведомление из Android · "+name);
            touch(close,0,22,false);
            close.setOnClickListener(v->{
                if (!DymokNotifications.dismiss(this,key)) note("Не удалось убрать уведомление");
                notificationsChanged();
            });
            card.addView(close,box(dp(48),dp(48),0));
        }
        return card;
    }

    private String preview(Notification notice) {
        try {
            CharSequence value=notice.extras.getCharSequence(Notification.EXTRA_TEXT);
            return value==null?"":value.subSequence(0,Math.min(value.length(),240)).toString().trim();
        } catch (RuntimeException ignored) {
            return "";
        }
    }

    private void openNotification(String key) {
        if (!hasWindowFocus()) return;
        ArrayList<StatusBarNotification> items=DymokNotifications.current(this);
        if (items==null) return;
        for (StatusBarNotification item : items) {
            if (!item.getKey().equals(key)) continue;
            PendingIntent action=item.getNotification().contentIntent;
            if (action==null) break;
            try {
                if (Build.VERSION.SDK_INT>=34 && action.isActivity()) {
                    ActivityOptions options=ActivityOptions.makeBasic();
                    options.setPendingIntentBackgroundActivityStartMode(Build.VERSION.SDK_INT>=36
                            ?ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE
                            :ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED);
                    action.send(this,0,null,null,null,null,options.toBundle());
                } else action.send();
                return;
            } catch (PendingIntent.CanceledException | RuntimeException ignored) {
                break;
            }
        }
        note("Уведомление уже недоступно");
        notificationsChanged();
    }
}
