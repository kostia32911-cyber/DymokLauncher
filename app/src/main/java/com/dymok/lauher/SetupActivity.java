package com.dymok.lauher;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class SetupActivity extends Activity {
    private static final int REQUEST_HOME = 11;
    private static final int ACCENT = 0xffa78bfa;
    private TextView status;
    private Button activate;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff151526, 0xff25213a, 0xff111827}));
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setPadding(dp(24),dp(28),dp(24),dp(28));
        scroll.addView(panel, new ScrollView.LayoutParams(-1,-2));
        scroll.setOnApplyWindowInsetsListener((v,i)-> {
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                    i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(scroll);
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_dymok);
        icon.setContentDescription("Dымок lauher");
        panel.addView(icon, new LinearLayout.LayoutParams(dp(88),dp(88)));
        addText(panel, "Dымок lauher", 30, Color.WHITE, true, 18);
        addText(panel, "Настройка рабочего стола", 16, 0xffc7c0d8, false, 6);
        status=addText(panel, "", 15, ACCENT, true, 26);
        activate=addButton(panel,"Выбрать домашний экран",true,16);
        activate.setOnClickListener(v->requestHome());
        Button preview=addButton(panel,"Открыть лаунчер",false,10);
        preview.setOnClickListener(v-> {
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        });
        Button settings=addButton(panel,"Системные настройки рабочего стола",false,10);
        settings.setOnClickListener(v->openHomeSettings());
        addText(panel,"Если система HONOR разрешает смену домашнего экрана, выбери Dымок lauher в системном окне. Можно вернуться к HONOR Home через те же настройки.",14,0xffc7c0d8,false,22);
        addText(panel,"Версия 1.1",12,0xffaaa4bd,false,18);
    }

    @Override protected void onResume() {
        super.onResume();
        if (status != null) {
            boolean active=isDefaultHome(this);
            status.setText(active?"Рабочий стол активирован":"Рабочий стол пока не активирован");
            activate.setText(active?"Открыть настройки выбора":"Выбрать домашний экран");
        }
    }

    static boolean isDefaultHome(Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                RoleManager manager=activity.getSystemService(RoleManager.class);
                if (manager!=null && manager.isRoleAvailable(RoleManager.ROLE_HOME))
                    return manager.isRoleHeld(RoleManager.ROLE_HOME);
            } catch (RuntimeException ignored) {}
        }
        try {
            Intent intent=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
            ResolveInfo resolved=activity.getPackageManager().resolveActivity(intent,PackageManager.MATCH_DEFAULT_ONLY);
            return resolved!=null && resolved.activityInfo!=null &&
                    activity.getPackageName().equals(resolved.activityInfo.packageName);
        } catch (RuntimeException ignored) {return false;}
    }

    private void requestHome() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !isDefaultHome(this)) {
            try {
                RoleManager manager=getSystemService(RoleManager.class);
                if (manager!=null && manager.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(manager.createRequestRoleIntent(RoleManager.ROLE_HOME),REQUEST_HOME);
                    return;
                }
            } catch (RuntimeException ignored) {}
        }
        openHomeSettings();
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data) {
        super.onActivityResult(requestCode,resultCode,data);
        if (requestCode==REQUEST_HOME && resultCode==RESULT_OK && isDefaultHome(this)) {
            Toast.makeText(this,"Рабочий стол активирован",Toast.LENGTH_SHORT).show();
        }
    }

    private void openHomeSettings() {
        String[] actions={Settings.ACTION_HOME_SETTINGS,Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS,Settings.ACTION_SETTINGS};
        for(String action:actions) {
            try {
                startActivity(new Intent(action));
                return;
            } catch (RuntimeException ignored) {}
        }
        Toast.makeText(this,"Открой настройки приложений по умолчанию вручную",Toast.LENGTH_LONG).show();
    }

    private int dp(int value) {return Math.round(value*getResources().getDisplayMetrics().density);}

    private TextView addText(LinearLayout panel,String value,int size,int color,boolean bold,int top) {
        TextView view=new TextView(this);
        view.setText(value); view.setTextSize(size); view.setTextColor(color);view.setGravity(Gravity.CENTER);
        if(bold)view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(top);panel.addView(view,params);return view;
    }

    private Button addButton(LinearLayout panel,String value,boolean primary,int top) {
        Button button=new Button(this);
        button.setText(value);button.setAllCaps(false);button.setTextSize(15);
        button.setTextColor(primary?0xff151526:Color.WHITE);
        button.setPadding(dp(12),dp(12),dp(12),dp(12));
        button.setMinHeight(dp(52));
        GradientDrawable shape=new GradientDrawable();
        shape.setColor(primary?ACCENT:0x26ffffff);shape.setCornerRadius(dp(18));
        button.setBackground(shape);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=dp(top);panel.addView(button,params);return button;
    }
}
