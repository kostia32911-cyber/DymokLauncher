package com.dymok.lauher;

import android.app.Activity;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

abstract class Screen extends Activity {
    static final int LIGHT = 0xfff7f6fe, DIM = 0xffd0cfe4, INK = 0xff151328;
    static final int[] TINT = {0xffcfbaff,0xff85e5db,0xffffbf99,0xffffb1d3,0xffdee4f3};
    static final String[] NAMES = {"Аметист","Океан","Закат","Роза","Графит"};
    SharedPreferences prefs;
    int theme, accent;
    FrameLayout base;
    LinearLayout body;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("home",MODE_PRIVATE);
        if (Build.VERSION.SDK_INT>=30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE|View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    void canvas() {
        theme=Math.max(0,Math.min(TINT.length-1,prefs.getInt("theme",0)));
        accent=TINT[theme];
        base=new FrameLayout(this);
        base.setBackgroundColor(0xff100f1f);
        base.addView(new SmokeBackdrop(this,theme),new FrameLayout.LayoutParams(-1,-1));
        body=column();
        base.addView(body,new FrameLayout.LayoutParams(-1,-1));
        body.setOnApplyWindowInsetsListener((v,i)->{
            if (Build.VERSION.SDK_INT>=30) {
                Insets in=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(in.left,in.top,in.right,in.bottom);
            } else v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),
                                i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        setContentView(base);
        body.requestApplyInsets();
    }

    int dp(int n) {return Math.round(n*getResources().getDisplayMetrics().density);}
    LinearLayout column() {LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row() {LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    LinearLayout.LayoutParams box(int w,int h,int top) {
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h); p.topMargin=dp(top); return p;
    }
    void pad(View v,int x,int y) {v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    void spacer(LinearLayout parent,float amount) {parent.addView(new Space(this),new LinearLayout.LayoutParams(1,0,amount));}
    TextView text(String value,int sp,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(value);t.setTextColor(color);t.setTextSize(sp);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
        return t;
    }
    GradientDrawable shape(int color,int radius,boolean border) {
        GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));
        if(border)g.setStroke(Math.max(1,dp(1)),0x2cffffff);
        return g;
    }
    void touch(View v,int bg,int radius,boolean border) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),
                   shape(bg,radius,border),shape(Color.WHITE,radius,false)));
        v.setFocusable(true);
    }
    Button button(String title,boolean primary) {
        Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setTextSize(15);
        b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        b.setTextColor(primary?INK:LIGHT); b.setMinHeight(dp(52)); b.setMinimumHeight(dp(52));
        b.setStateListAnimator(null);b.setBackgroundTintList(null);
        touch(b,primary?accent:0x29ffffff,20,!primary);pad(b,12,10);
        return b;
    }
    void note(String s) {Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
