package com.dymok.lauher;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;

public class SetupActivity extends Screen {
    private static final int REQUEST_HOME=11;
    private Button activate, preview;
    private TextView status;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        showSetup();
        if(state!=null){wantFeed=state.getBoolean("wantFeed");wantHome=state.getBoolean("wantHome");}
        if(!prefs.getBoolean("intro21",false))intro();
    }
    private static final int REQUEST_CAMERA=80,REQUEST_FEED=81;
    private boolean wantHome,wantFeed;
    private boolean granted(){
        return checkSelfPermission(android.Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;
    }
    private Switch step(LinearLayout list,String name,String explanation,boolean checked){
        Switch toggle=new Switch(this);
        toggle.setText(name);toggle.setTextSize(16);toggle.setTextColor(LIGHT);
        toggle.setChecked(checked);toggle.setMinHeight(dp(44));toggle.setSwitchPadding(dp(6));
        list.addView(toggle,box(-1,-2,7));
        TextView info=text(explanation,13,DIM,false);info.setGravity(Gravity.START);
        list.addView(info,box(-1,-2,0));return toggle;
    }
    private void intro(){
        LinearLayout list=column();pad(list,21,6);
        ScrollView scroll=new ScrollView(this);scroll.addView(list,new ScrollView.LayoutParams(-1,-2));
        boolean camera=granted(),feed=DymokNotifications.allowed(this),home=isDefaultHome(this);
        Switch cover=step(list,"Экран блокировки",
            "Если выключить экран на рабочем столе Dымка, при пробуждении появятся часы. PIN и отпечаток проверяет Android.",true);
        Switch tools=step(list,"Камера и фонарик",camera?"Доступ уже есть.":
            "Android запросит камеру для двух кнопок на экране блокировки.",true);
        Switch listener=step(list,"Уведомления",feed?"Доступ уже есть. Текст настраивается отдельно.":
            "Для шторки включи доступ Dымку в настройках Android. Он позволяет читать и удалять уведомления. История не хранится.",true);
        Switch launcher=step(list,"Домашний экран",home?"Dымок уже выбран.":"Выбери Dымок в системном окне. Стандартный лаунчер останется на телефоне.",true);
        if(camera)tools.setEnabled(false);
        if(feed)listener.setEnabled(false);
        if(home)launcher.setEnabled(false);
        Runnable later=()->prefs.edit().putBoolean("intro21",true).apply();
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("Быстрая настройка")
            .setView(scroll).setNegativeButton("Позже",(d,i)->later.run())
            .setPositiveButton("Продолжить",(d,i)->{
                prefs.edit().putBoolean("intro21",true).putBoolean("lock.enabled",cover.isChecked())
                        .putBoolean("lock.actions",tools.isChecked()).apply();
                wantHome=launcher.isChecked()&&!isDefaultHome(this);
                wantFeed=listener.isChecked()&&!DymokNotifications.allowed(this);
                if(tools.isChecked()&&!granted())
                    requestPermissions(new String[]{android.Manifest.permission.CAMERA},REQUEST_CAMERA);
                else nextPermission();
            }).setOnCancelListener(d->later.run()).create();
        dialog.show();
        dialog.getWindow().setBackgroundDrawable(glassPanel(28,16));
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putBoolean("wantFeed",wantFeed);state.putBoolean("wantHome",wantHome);
        super.onSaveInstanceState(state);
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] results){
        super.onRequestPermissionsResult(code,names,results);
        if(code==REQUEST_CAMERA)nextPermission();
    }
    private void nextPermission(){
        if(wantFeed){
            wantFeed=false;
            if(Build.VERSION.SDK_INT>=30)try{
                android.content.ComponentName service=new android.content.ComponentName(this,DymokNotifications.class);
                Intent access=new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,service.flattenToString());
                startActivityForResult(access,REQUEST_FEED);return;
            }catch(RuntimeException ignored){}
            try{startActivityForResult(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),REQUEST_FEED);return;}
            catch(RuntimeException ignored){note("Настройки уведомлений недоступны на этом устройстве");}
        }
        if(wantHome){wantHome=false;requestHome();}
        else updateStatus();
    }


    private ScrollView scroll;
    private int strength=-1;
    private boolean economy;

    private LinearLayout group(LinearLayout panel,String label){
        TextView heading=text(label,14,accent,true);
        heading.setGravity(Gravity.START);pad(heading,9,0);
        panel.addView(heading,box(-1,-2,18));
        LinearLayout group=column();pad(group,10,5);group.setBackground(glass(26));
        panel.addView(group,box(-1,-2,7));
        return group;
    }
    private void option(LinearLayout group,String glyph,String label,int tint,Runnable go){
        if(group.getChildCount()>0){
            View line=new View(this);line.setBackgroundColor(0x20ffffff);
            LinearLayout.LayoutParams lp=box(-1,1,0);lp.leftMargin=dp(49);lp.rightMargin=dp(8);group.addView(line,lp);
        }
        LinearLayout r=row();pad(r,7,9);touch(r,0,15,false);
        TextView symbol=text(glyph,18,INK,true);symbol.setBackground(shape(tint,11,false));
        symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(symbol,box(dp(32),dp(32),0));
        TextView t=text(label,15,LIGHT,true);t.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(t,11,0);
        r.addView(t,new LinearLayout.LayoutParams(0,-2,1));
        TextView arrow=text("›",24,DIM,false);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        r.addView(arrow,box(dp(16),-2,0));r.setOnClickListener(v->go.run());
        group.addView(r,box(-1,-2,0));
    }
    private void go(Class<?> activity){startActivity(new Intent(this,activity));}
    private void extra(Class<?> activity,String key){startActivity(new Intent(this,activity).putExtra(key,true));}
    private void showSetup() {
        int position=scroll==null?0:scroll.getScrollY();
        canvas();
        strength=prefs.getInt("glass",65);economy=prefs.getBoolean("eco",false);
        scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout panel=column();
        pad(panel,17,14);
        scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));
        LinearLayout top=row();
        ImageView mark=new ImageView(this);
        mark.setImageResource(R.drawable.ic_dymok);
        top.addView(mark,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView title=text("Dымок",28,LIGHT,true);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(title,11,0);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView badge=text("2.1",13,accent,true);badge.setBackground(glass(16));pad(badge,12,5);
        top.addView(badge);
        panel.addView(top,box(-1,-2,2));
        LinearLayout actions=column();
        actions.setBackground(glass(27));pad(actions,13,12);
        status=text("",14,LIGHT,false);
        actions.addView(status,box(-1,-2,1));
        activate=button("Выбрать домашний экран",true);
        activate.setOnClickListener(v->requestHome());
        actions.addView(activate,box(-1,-2,11));
        preview=button("Открыть лаунчер",false);
        preview.setOnClickListener(v->launchHome());
        actions.addView(preview,box(-1,-2,8));
        panel.addView(actions,box(-1,-2,16));

        LinearLayout desktop=group(panel,"Рабочий стол");
        option(desktop,"▦","Значки, сетка и стекло",TINT[0],()->go(CustomizeActivity.class));
        option(desktop,"◩","Фото и видеообои",TINT[1],()->go(WallpaperEditor.class));
        option(desktop,"◷","Стиль часов",TINT[2],()->go(ClockEditor.class));
        option(desktop,"✦","Свои иконки",TINT[3],()->go(IconEditor.class));
        LinearLayout lock=group(panel,"Блокировка");
        option(lock,"◇","Экран блокировки",TINT[1],()->extra(WallpaperEditor.class,"lock"));
        option(lock,"◷","Часы блокировки",TINT[2],()->extra(ClockEditor.class,"lock"));
        option(lock,"▷","Предпросмотр блокировки",TINT[0],()->go(LockActivity.class));
        LinearLayout control=group(panel,"Управление");
        option(control,"↓","Шторка и уведомления",TINT[0],()->extra(ShadeActivity.class,"edit"));
        option(control,"↕","Жесты и свайпы",TINT[4],()->extra(CustomizeActivity.class,"gestures"));
        option(control,"⊙","Скрытые приложения",TINT[3],()->go(HiddenActivity.class));
        option(control,"▤","Мои виджеты",TINT[1],()->extra(WidgetsActivity.class,"edit"));
        LinearLayout system=group(panel,"Система");
        Switch eco=new Switch(this);
        eco.setTextColor(LIGHT);eco.setTextSize(15);eco.setText("Экономичный режим");eco.setChecked(economy);
        eco.setMinHeight(dp(54));pad(eco,8,7);
        eco.setOnCheckedChangeListener((btn,value)->{
            prefs.edit().putBoolean("eco",value).apply();showSetup();updateStatus();
        });
        system.addView(eco,box(-1,-2,0));
        TextView help=text("Ставит видео на паузу, упрощает стекло и отключает анимации рабочего стола.",13,DIM,false);
        help.setGravity(Gravity.START);pad(help,8,5);system.addView(help,box(-1,-2,0));
        option(system,"✓","Разрешения и доступ",TINT[1],this::intro);
        option(system,"↓","Копия оформления",TINT[4],this::backup);
        option(system,"⌂","Домашний экран Android",TINT[2],this::openHomeSettings);
        TextView hint=text("Чтобы вернуться к HONOR Home, выбери его в настройках домашнего экрана Android.",13,DIM,false);
        pad(hint,8,5);panel.addView(hint,box(-1,-2,12));
        if(position>0)scroll.post(()->scroll.scrollTo(0,position));
    }

    private boolean include(String k){
        return !k.startsWith("lock.") && !k.equals("intro21") && !k.startsWith("wall.") && !k.startsWith("shade") && !k.startsWith("notif")
            && !k.startsWith("widget") && !k.equals("hidden") && !k.equals("secret") && !k.equals("welcome") && !k.equals("iconsRev");
    }
    private void copySettings(android.content.SharedPreferences from, android.content.SharedPreferences to) {
        android.content.SharedPreferences.Editor writer=to.edit();
        for(String key:to.getAll().keySet()) if(include(key))writer.remove(key);
        for(java.util.Map.Entry<String,?> entry:from.getAll().entrySet()){
            String key=entry.getKey(); Object value=entry.getValue();
            if(!include(key))continue;
            if(value instanceof Integer)writer.putInt(key,(Integer)value);
            else if(value instanceof Boolean)writer.putBoolean(key,(Boolean)value);
            else if(value instanceof String)writer.putString(key,(String)value);
            else if(value instanceof Float)writer.putFloat(key,(Float)value);
            else if(value instanceof Long)writer.putLong(key,(Long)value);
        }
        writer.apply();
    }
    private void backup(){
        android.content.SharedPreferences store=getSharedPreferences("savedLook",MODE_PRIVATE);
        android.app.AlertDialog.Builder d=new android.app.AlertDialog.Builder(this).setTitle("Копия оформления")
            .setMessage("На этом телефоне хранится одна копия настроек рабочего стола, папок, часов и жестов. Фото, видео, файлы иконок и скрытые приложения сохраняются отдельно.")
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",(dialog,i)->{
                copySettings(prefs,store);store.edit().putInt("theme",theme).apply();note("Оформление сохранено");
            });
        if(store.contains("theme"))d.setNeutralButton("Вернуть",(dialog,i)->{copySettings(store,prefs);showSetup();updateStatus();note("Оформление восстановлено");});
        d.show();
    }
    private void launchHome() {
        startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    @Override protected void onResume() {
        super.onResume();
        if(theme!=prefs.getInt("theme",0)||strength!=prefs.getInt("glass",65)||economy!=prefs.getBoolean("eco",false))showSetup();
        updateStatus();
    }
    private void updateStatus(){
        boolean active=isDefaultHome(this);
        status.setText(active?"Dымок выбран по умолчанию":"Можно попробовать до выбора по умолчанию");
        activate.setText(active?"Открыть рабочий стол":"Выбрать домашний экран");
        preview.setVisibility(active?View.GONE:View.VISIBLE);
    }
    static boolean isDefaultHome(Activity a) {
        if(Build.VERSION.SDK_INT>=29) {
            try {
                RoleManager rm=a.getSystemService(RoleManager.class);
                if(rm!=null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) return rm.isRoleHeld(RoleManager.ROLE_HOME);
            } catch(RuntimeException ignored) {}
        }
        try {
            ResolveInfo r=a.getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME),PackageManager.MATCH_DEFAULT_ONLY);
            return r!=null && r.activityInfo!=null && a.getPackageName().equals(r.activityInfo.packageName);
        } catch(RuntimeException e) {return false;}
    }
    private void requestHome() {
        if(isDefaultHome(this)) {launchHome(); return;}
        if(Build.VERSION.SDK_INT>=29) {
            try {
                RoleManager rm=getSystemService(RoleManager.class);
                if(rm!=null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME),REQUEST_HOME);
                    return;
                }
            } catch(RuntimeException ignored) {}
        }
        openHomeSettings();
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode==REQUEST_FEED){nextPermission();return;}
        if(requestCode==REQUEST_HOME && resultCode==RESULT_OK && isDefaultHome(this)) launchHome();
    }
    private void openHomeSettings() {
        for(String action:new String[]{Settings.ACTION_HOME_SETTINGS,Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,Settings.ACTION_SETTINGS}) {
            try {startActivity(new Intent(action));return;} catch(RuntimeException ignored) {}
        }
        note("Открой настройки приложений по умолчанию");
    }
}
