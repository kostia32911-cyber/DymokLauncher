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
    }

    private void showSetup() {
        canvas();
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        LinearLayout panel=column();
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        pad(panel,22,18);
        scroll.addView(panel,new ScrollView.LayoutParams(-1,-2));
        LinearLayout top=row();
        ImageView mark=new ImageView(this);
        mark.setImageResource(R.drawable.ic_dymok);
        top.addView(mark,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView title=text("Dымок lauher",19,LIGHT,true);
        title.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);pad(title,10,0);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        top.addView(text("1.2",14,DIM,false));
        panel.addView(top,box(-1,-2,0));
        spacer(panel,1.3f);
        TextView headline=text("Рабочий стол",34,LIGHT,true);
        headline.setLetterSpacing(-0.035f);
        headline.setShadowLayer(dp(9),0,1,0x99000000);
        panel.addView(headline,box(-1,-2,36));
        status=text("",15,LIGHT,false);
        status.setShadowLayer(dp(5),0,1,0xff101020);
        panel.addView(status,box(-1,-2,6));
        spacer(panel,2.4f);
        LinearLayout actions=column();
        actions.setBackground(shape(0xcc141326,28,true));pad(actions,16,16);
        activate=button("Выбрать домашний экран",true);
        activate.setOnClickListener(v->requestHome());
        actions.addView(activate,box(-1,-2,0));
        preview=button("Открыть лаунчер",false);
        preview.setOnClickListener(v->launchHome());
        actions.addView(preview,box(-1,-2,10));
        TextView settings=text("Системные настройки",15,accent,true);
        settings.setMinHeight(dp(48));touch(settings,0,14,false);
        settings.setOnClickListener(v->openHomeSettings());
        actions.addView(settings,box(-1,-2,4));
        panel.addView(actions,box(-1,-2,48));
        TextView hint=text("Вернуть HONOR Home можно в системных настройках рабочего стола.",13,DIM,false);
        hint.setLineSpacing(dp(2),1);
        pad(hint,8,2);
        panel.addView(hint,box(-1,-2,14));
    }

    private void launchHome() {
        startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
    @Override protected void onResume() {
        super.onResume();
        if(theme!=prefs.getInt("theme",0))showSetup();
        boolean active=isDefaultHome(this);
        status.setText(active?"Dымок выбран по умолчанию":"Сначала можно попробовать без замены");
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
        if(requestCode==REQUEST_HOME && resultCode==RESULT_OK && isDefaultHome(this)) launchHome();
    }
    private void openHomeSettings() {
        for(String action:new String[]{Settings.ACTION_HOME_SETTINGS,Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,Settings.ACTION_SETTINGS}) {
            try {startActivity(new Intent(action));return;} catch(RuntimeException ignored) {}
        }
        note("Открой настройки приложений по умолчанию");
    }
}
