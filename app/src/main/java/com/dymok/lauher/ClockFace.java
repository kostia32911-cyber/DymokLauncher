package com.dymok.lauher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One clock for home, the optional curtain and both editors. No wakeups when hidden. */
public final class ClockFace extends View {
    private static final String[] FAMILIES = {
        "sans-serif-medium", "sans-serif-thin", "sans-serif-light", "sans-serif-black",
        "sans-serif-condensed", "sans-serif-condensed", "serif", "serif",
        "monospace", "monospace", "sans-serif", "sans-serif-black"
    };
    private static final int[] STYLES = {0,0,0,0,0,1,0,2,0,1,2,2};
    private static final Locale RU = new Locale("ru");
    static final int FONT_COUNT = FAMILIES.length;
    static Typeface font(int index) {
        return Typeface.create(FAMILIES[index],STYLES[index]);
    }
    static String prefix(boolean lock) { return lock ? "lockclock." : "clock."; }
    static int defaultSize(boolean lock) { return lock ? 112 : 96; }
    static int defaultY(boolean lock) { return lock ? 18 : 50; }

    private final boolean lock;
    private final String key;
    private final SharedPreferences prefs;
    private final float density;
    private final Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint caption = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect a = new Rect(), b = new Rect(), d = new Rect();
    private String first = "", second = "", date = "";
    private int x, y, size, thickness, color, effect, dateSize, dateMode, dateStyle;
    private boolean stacked, h12, dirty = true;
    private float scale, dx, dy, firstY, secondY, dateY, travelX, travelY;
    private final Runnable minute = this::tick;

    public ClockFace(Context context, boolean lock) {
        super(context);
        this.lock = lock;
        key = prefix(lock);
        prefs = context.getSharedPreferences("home",Context.MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
        caption.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        digits.setStrokeJoin(Paint.Join.ROUND);
        refresh();
    }
    private int read(String name, int fallback, int min, int max) {
        return Math.max(min, Math.min(max,prefs.getInt(key+name,fallback)));
    }
    public void refresh() {
        x = read("x",50,0,100);
        y = read("y",defaultY(lock),0,100);
        size = read("size",defaultSize(lock),38,180);
        thickness = read("weight",12,0,100);
        color = prefs.getInt(key+"color",Color.WHITE) | 0xff000000;
        effect = read("effect",1,0,3);
        stacked = prefs.getInt(key+"layout",0)==1;
        h12 = prefs.getInt(key+"format",0)==1;
        dateMode = read("date",lock?1:2,0,2);
        dateStyle = read("dateStyle",0,0,2);
        dateSize = read("dateSize",17,10,30);
        digits.setTypeface(font(read("font",0,0,FONT_COUNT-1)));
        tick();
    }

    private void tick() {
        removeCallbacks(minute);
        Date now = new Date();
        String hours = new SimpleDateFormat(h12?"hh":"HH",RU).format(now);
        String minutes = new SimpleDateFormat("mm",RU).format(now);
        String period = h12 ? new SimpleDateFormat("a",Locale.US).format(now) : "";
        first = stacked ? hours : hours+":"+minutes;
        second = stacked ? minutes : "";
        date = "";
        if(dateMode!=0) {
            String pattern = dateStyle==1 ? "d MMMM" : dateStyle==2 ? "dd.MM.yyyy" : "EEEE, d MMMM";
            date = new SimpleDateFormat(pattern,RU).format(now);
            date = date.substring(0,1).toUpperCase(RU) + date.substring(1);
        }
        if(h12) date += (date.isEmpty() ? "" : "   ·   ") + period;
        setContentDescription(hours+":"+minutes+" "+date);
        dirty = true;
        invalidate();
        if(isAttachedToWindow() && isShown() && getWindowVisibility()==VISIBLE)
            postDelayed(minute,60050L - System.currentTimeMillis()%60000L);
    }
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if(visible) refresh();
        else removeCallbacks(minute);
    }
    @Override protected void onDetachedFromWindow() {
        removeCallbacks(minute);
        super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
        dirty = true;
    }
    private static int mix(int c, int end, float amount) {
        return Color.rgb((int)(Color.red(c)*(1-amount)+Color.red(end)*amount),
                (int)(Color.green(c)*(1-amount)+Color.green(end)*amount),
                (int)(Color.blue(c)*(1-amount)+Color.blue(end)*amount));
    }
    private void layoutFace() {
        float s = size*density, outline = s*thickness*0.00072f;
        digits.setTextSize(s);
        digits.setLetterSpacing(-0.025f);
        digits.setStyle(thickness==0 ? Paint.Style.FILL : Paint.Style.FILL_AND_STROKE);
        digits.setStrokeWidth(outline);
        digits.getTextBounds(first,0,first.length(),a);
        b.setEmpty();
        if(stacked) digits.getTextBounds(second,0,second.length(),b);
        caption.setTextSize(dateSize*density);
        d.setEmpty();
        if(!date.isEmpty()) caption.getTextBounds(date,0,date.length(),d);

        float width = Math.max(d.width(),Math.max(a.width(),b.width())+outline);
        float rowsGap = stacked ? s*0.072f+outline : 0;
        float rowsHeight = a.height()+b.height()+rowsGap+outline;
        float dateHeight = date.isEmpty() ? 0 : d.height()+density*13;
        float height = rowsHeight+dateHeight;
        float inset = Math.min(density*12,Math.min(getWidth(),getHeight())*.07f);
        float freeWidth = getWidth()-2*inset, freeHeight = getHeight()-2*inset;
        scale = Math.min(1f,Math.min(freeWidth/Math.max(1f,width),freeHeight/Math.max(1f,height)));
        travelX = Math.max(0,freeWidth-width*scale);
        travelY = Math.max(0,freeHeight-height*scale);
        dx = inset+width*scale*.5f;
        dy = inset;
        float top = dateMode==1 ? dateHeight : 0;
        firstY = top+outline*.5f-a.top;
        secondY = top+outline*.5f+a.height()+rowsGap-b.top;
        dateY = (dateMode==1 ? 0 : height-d.height())-d.top;
        digits.setShader(null);
        digits.clearShadowLayer();
        digits.setColor(color);
        caption.setColor(color);
        caption.clearShadowLayer();
        if(effect!=0) {
            caption.setShadowLayer(3*density,0,density,0x77000000);
            digits.setShadowLayer(6*density,0,2*density,0x66000000);
        }
        if(effect==2) {
            // Alternating transparent and reflective bands catch the wallpaper beneath.
            int light = mix(color,Color.WHITE,.52f);
            int soft = (mix(color,0xffc7d8ff,.32f)&0xffffff)|0x9f000000;
            digits.setShader(new LinearGradient(0,top,0,top+Math.max(1,rowsHeight),
                    new int[]{light,color,soft,light,color},new float[]{0,.25f,.56f,.82f,1}, Shader.TileMode.CLAMP));
        } else if(effect==3) {
            digits.setShadowLayer(10*density,0,0,color);
            digits.setColor(mix(color,Color.WHITE,.45f));
        }
        dirty = false;
    }
    // The editor moves only the preview until the gesture finishes.
    void move(int horizontal, int vertical) {
        x = horizontal;
        y = vertical;
        invalidate();
    }
    float travelX() { return travelX; }
    float travelY() { return travelY; }

    @Override protected void onDraw(Canvas canvas) {
        if(getWidth()<=0 || getHeight()<=0) return;
        if(dirty) layoutFace();
        int mark = canvas.save();
        canvas.translate(dx+travelX*x/100f,dy+travelY*y/100f);
        canvas.scale(scale,scale);
        canvas.drawText(first,-a.exactCenterX(),firstY,digits);
        if(stacked) canvas.drawText(second,-b.exactCenterX(),secondY,digits);
        if(!date.isEmpty()) canvas.drawText(date,-d.exactCenterX(),dateY,caption);
        canvas.restoreToCount(mark);
    }
}
