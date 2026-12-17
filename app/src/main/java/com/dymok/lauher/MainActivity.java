package com.dymok.lauher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private LinearLayout root, content, dock;
    private int accent = Color.rgb(167,139,250);
    private int background = Color.rgb(16,16,27);
    private boolean drawerOpen = false;
    private final int[] accents = new int[]{Color.rgb(167,139,250), Color.rgb(45,212,191), Color.rgb(251,146,60), Color.rgb(244,114,182), Color.rgb(96,165,250)};
    private final String[] accentNames = new String[]{"Аметист", "Мята", "Закат", "Розовый", "Лёд"};

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(background);
        getWindow().getDecorView().setSystemUiVisibility(0);
        accent=getPreferences(0).getInt("accent",accent);
        background=getPreferences(0).getInt("bg",background);
        renderHome();
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private Button button(String label) {
        Button b = new Button(this); b.setText(label); b.setTextColor(Color.WHITE); b.setAllCaps(false);
        b.setBackground(shape(0x24FFFFFF, 36)); b.setPadding(22, 8, 22, 8); return b;
    }
    private LinearLayout row() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    private void renderHome() {
        drawerOpen = false;
        getPreferences(0).edit().putInt("accent",accent).putInt("bg",background).apply();
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setPadding(24, 22, 24, 18);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{background, 0xFF25213A, 0xFF111827}));
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(24+i.getSystemWindowInsetLeft(),22+i.getSystemWindowInsetTop(),24+i.getSystemWindowInsetRight(),18+i.getSystemWindowInsetBottom());return i;});
        setContentView(root);
        LinearLayout top = row();
        TextView brand = text("Dымок lauher", 21, Color.WHITE, true); top.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView dots = text("•••", 23, accent, true); dots.setPadding(14, 0, 4, 8); dots.setOnClickListener(v -> showSettings()); top.addView(dots);
        root.addView(top);
        TextView subtitle = text("ТВОЁ ПРОСТРАНСТВО", 10, 0xFFB8B4C9, true); subtitle.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(-2,-2); sp.topMargin=8; root.addView(subtitle,sp);
        android.widget.TextClock clock=new android.widget.TextClock(this);
        clock.setFormat12Hour("HH:mm"); clock.setFormat24Hour("HH:mm"); clock.setTextSize(64); clock.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1,-2); cp.topMargin=48; root.addView(clock,cp);
        TextView date = text(new SimpleDateFormat("EEEE, d MMMM", new Locale("ru")).format(new Date()), 16, 0xFFD0CCDE, false);
        LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(-1,-2); dp.topMargin=0; root.addView(date,dp);
        LinearLayout quick = row(); quick.setPadding(0,24,0,24);
        quick.addView(chip("Поиск"), new LinearLayout.LayoutParams(0,dp(46),1));
        View gap = new View(this); quick.addView(gap,new LinearLayout.LayoutParams(10,1));
        quick.addView(chip("Настроить"), new LinearLayout.LayoutParams(0,dp(46),1));
        quick.getChildAt(0).setOnClickListener(v->renderDrawer());
        quick.getChildAt(2).setOnClickListener(v -> showSettings());
        root.addView(quick);
        TextView section = text("БЫСТРЫЙ ДОСТУП", 11, 0xFFB8B4C9, true); section.setLetterSpacing(0.12f); root.addView(section);
        LinearLayout apps = row(); apps.setGravity(Gravity.CENTER); apps.setPadding(0,16,0,16);
        addAppShortcut(apps, "Телефон", "☎", "com.android.dialer");
        addAppShortcut(apps, "Сообщения", "✉", "com.google.android.apps.messaging");
        addAppShortcut(apps, "Камера", "◉", "com.android.camera2");
        addAppShortcut(apps, "Настройки", "⚙", "com.android.settings");
        root.addView(apps);
        View spacer = new View(this); root.addView(spacer,new LinearLayout.LayoutParams(1,0,1));
        TextView hint = text("Нажми «•••», чтобы изменить оформление", 11, 0xFF9D99B0, false); hint.setGravity(Gravity.CENTER); root.addView(hint);
        Button all = button("Все приложения   ↑"); all.setBackground(shape(accent, 48));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-1,dp(54)); ap.topMargin=12; root.addView(all,ap); all.setOnClickListener(v -> renderDrawer());
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private View chip(String s) { TextView t=text(s,14,Color.WHITE,true); t.setGravity(Gravity.CENTER); t.setBackground(shape(0x22FFFFFF,40)); return t; }
    private void addAppShortcut(LinearLayout parent, String label, String glyph, String pkg) {
        LinearLayout item = new LinearLayout(this); item.setOrientation(LinearLayout.VERTICAL); item.setGravity(Gravity.CENTER);
        TextView icon=text(glyph,25,Color.WHITE,true); icon.setGravity(Gravity.CENTER); icon.setBackground(shape(0x26FFFFFF,22));
        item.addView(icon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        TextView name=text(label,11,0xFFE5E1EF,false); name.setGravity(Gravity.CENTER); LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2); np.topMargin=7; item.addView(name,np);
        parent.addView(item,new LinearLayout.LayoutParams(0,-2,1));
        item.setOnClickListener(v -> launchPackage(pkg));
    }
    private void launchPackage(String pkg) {
        Intent i=getPackageManager().getLaunchIntentForPackage(pkg);
        if(i!=null) startActivity(i); else Toast.makeText(this,"Приложение не найдено — открой его из списка",Toast.LENGTH_SHORT).show();
    }
    private void renderDrawer() {
        drawerOpen=true; root.removeAllViews(); 
        LinearLayout header=row(); TextView title=text("Приложения",28,Color.WHITE,true); header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("✕",24,accent,true); header.addView(close); close.setOnClickListener(v->renderHome()); root.addView(header);
        TextView sub=text("Все установленные приложения",13,0xFFB8B4C9,false); LinearLayout.LayoutParams sm=new LinearLayout.LayoutParams(-1,-2); sm.topMargin=6; root.addView(sub,sm);
        ScrollView scroll=new ScrollView(this); LinearLayout list=new LinearLayout(this); list.setOrientation(LinearLayout.VERTICAL); list.setPadding(0,18,0,0);
        PackageManager pm=getPackageManager(); List<ApplicationInfo> apps=new ArrayList<>(pm.getInstalledApplications(PackageManager.GET_META_DATA));
        java.util.Collections.sort(apps,(a,b)->pm.getApplicationLabel(a).toString().compareToIgnoreCase(pm.getApplicationLabel(b).toString()));
        for(ApplicationInfo info:apps) {
            if(pm.getLaunchIntentForPackage(info.packageName)==null) continue;
            LinearLayout item=row(); item.setPadding(12,10,12,10); item.setBackground(shape(0x18FFFFFF,18));
            TextView icon=text("◆",18,accent,true); item.addView(icon,new LinearLayout.LayoutParams(42,42));
            TextView name=text(pm.getApplicationLabel(info).toString(),15,Color.WHITE,false); LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(0,-2,1); np.leftMargin=10; item.addView(name,np);
            TextView arrow=text("›",24,0xFFB8B4C9,false); item.addView(arrow);
            item.setOnClickListener(v->{Intent launch=pm.getLaunchIntentForPackage(info.packageName); if(launch!=null) startActivity(launch);});
            LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2); ip.bottomMargin=7; list.addView(item,ip);
        }
        android.widget.EditText search=new android.widget.EditText(this);
        search.setHint("Поиск приложений");search.setHintTextColor(0xffcccccc);search.setTextColor(Color.WHITE);search.setSingleLine(true);
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence a,int b,int c,int d){}
            public void afterTextChanged(android.text.Editable e){}
            public void onTextChanged(CharSequence a,int b,int c,int d){
                String q=a.toString().trim().toLowerCase(Locale.ROOT);
                for(int j=0;j<list.getChildCount();j++){
                    LinearLayout l=(LinearLayout)list.getChildAt(j);
                    l.setVisibility(((TextView)l.getChildAt(1)).getText().toString().toLowerCase(Locale.ROOT).contains(q)?View.VISIBLE:View.GONE);
                }
                scroll.scrollTo(0,0);
            }
        });
        root.addView(search);
        scroll.addView(list); root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        Button back=button("На рабочий стол"); LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,dp(54)); bp.topMargin=10; root.addView(back,bp); back.setOnClickListener(v->renderHome());
    }
    private void showSettings() {
        String[] options={"Цвет интерфейса", "Тёмный фон", "Светлый фон", "О приложении", "Выбор домашнего экрана"};
        new AlertDialog.Builder(this).setTitle("Настройки Dымок lauher").setItems(options,(d,which)->{
            if(which==0) new AlertDialog.Builder(this).setTitle("Выбери акцент").setItems(accentNames,(dd,n)->{accent=accents[n]; renderHome();}).show();
            if(which==1){background=Color.rgb(16,16,27);renderHome();}
            if(which==2){background=Color.rgb(42,43,59);renderHome();}
            if(which==4) startActivity(new Intent(this, SetupActivity.class));
            if(which==3) new AlertDialog.Builder(this).setTitle("Dымок lauher").setMessage("Версия 1.1\nКастомный Android-лаунчер. Совместимость: Android 6.0 и новее, включая Android 16.").setPositiveButton("ОК",null).show();
        }).show();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        renderHome();
    }
    @Override public void onBackPressed() {
        if(drawerOpen) renderHome();
        else if(!SetupActivity.isDefaultHome(this)) super.onBackPressed();
    }
}
