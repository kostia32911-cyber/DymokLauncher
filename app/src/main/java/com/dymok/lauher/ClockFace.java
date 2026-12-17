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
    static final int ROUND = FAMILIES.length, FONT_COUNT = ROUND+1;
    static Typeface font(int index) {
        return index==ROUND ? Typeface.DEFAULT_BOLD : Typeface.create(FAMILIES[index],STYLES[index]);
    }
    static String prefix(boolean lock) { return lock ? "lockclock." : "clock."; }
    static int defaultSize(boolean lock) { return lock ? 140 : 96; }
    static int defaultY(boolean lock) { return lock ? 3 : 50; }
    static int defaultFont(boolean lock) { return lock ? ROUND : 0; }
    static int defaultWeight(boolean lock) { return lock ? 54 : 12; }
    static int defaultHeight(boolean lock) { return lock ? 114 : 100; }
    static int defaultEffect(boolean lock) { return lock ? 2 : 1; }
    static int defaultDateSize(boolean lock) { return lock ? 21 : 17; }

    private final boolean lock;
    private final String key;
    private final SharedPreferences prefs;
    private final float density;
    private final Paint digits = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint caption = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Rect d = new Rect();
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path time = new Path();
    private String first = "", second = "", date = "";
    private int x, y, size, thickness, color, effect, dateSize, dateMode, dateStyle;
    private int face, stretch, opacity;
    private boolean stacked, h12, dirty = true;
    private float scale, dx, dy, dateY, travelX, travelY;
    private final Runnable minute = this::tick;

    public ClockFace(Context context, boolean lock) {
        super(context);
        this.lock = lock;
        key = prefix(lock);
        prefs = context.getSharedPreferences("home",Context.MODE_PRIVATE);
        density = getResources().getDisplayMetrics().density;
        caption.setTypeface(Typeface.create(lock?"sans-serif":"sans-serif-medium",Typeface.NORMAL));
        caption.setLetterSpacing(lock?-.013f:0f);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeJoin(Paint.Join.ROUND);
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
        thickness = read("weight",defaultWeight(lock),0,100);
        stretch = read("height",defaultHeight(lock),70,215);
        opacity = read("opacity",100,15,100);
        color = prefs.getInt(key+"color",Color.WHITE) | 0xff000000;
        effect = read("effect",defaultEffect(lock),0,3);
        stacked = prefs.getInt(key+"layout",0)==1;
        h12 = prefs.getInt(key+"format",0)==1;
        dateMode = read("date",lock?1:2,0,2);
        dateStyle = read("dateStyle",0,0,2);
        dateSize = read("dateSize",defaultDateSize(lock),10,30);
        face = read("font",defaultFont(lock),0,FONT_COUNT-1);
        digits.setTypeface(font(face));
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
    // Custom monoline figures with an adjustable stroke, built once per change.
    private static Path figure(char digit) {
        Path p = new Path();
        switch(digit) {
            case '0':
                p.addRoundRect(14,14,86,150,36,39,Path.Direction.CW);
                break;
            case '1':
                p.moveTo(20,40); p.lineTo(53,14); p.lineTo(53,150);
                break;
            case '2':
                p.moveTo(15,46); p.cubicTo(17,26,30,14,50,14);
                p.cubicTo(72,14,86,29,86,48);
                p.cubicTo(86,65,78,75,64,91);
                p.lineTo(14,149); p.lineTo(87,149);
                break;
            case '3':
                p.moveTo(17,38); p.cubicTo(21,22,32,14,49,14);
                p.cubicTo(70,14,83,27,83,46);
                p.cubicTo(83,66,69,78,49,78);
                p.cubicTo(73,78,87,91,87,113);
                p.cubicTo(87,135,72,150,49,150);
                p.cubicTo(31,150,18,141,14,123);
                break;
            case '4':
                p.moveTo(71,150); p.lineTo(71,14); p.lineTo(62,14);
                p.lineTo(11,104); p.lineTo(90,104);
                break;
            case '5':
                p.moveTo(81,15); p.lineTo(21,15); p.lineTo(16,79);
                p.cubicTo(25,70,34,65,49,65);
                p.cubicTo(71,65,86,80,86,107);
                p.cubicTo(86,134,73,150,50,150);
                p.cubicTo(32,150,20,141,15,124);
                break;
            case '6':
            case '9':
                p.moveTo(83,39); p.cubicTo(80,24,69,14,51,14);
                p.cubicTo(23,14,14,35,14,77); p.lineTo(14,109);
                p.cubicTo(14,134,28,150,50,150);
                p.cubicTo(72,150,86,134,86,109);
                p.cubicTo(86,85,72,69,50,69);
                p.cubicTo(28,69,14,85,14,109);
                if(digit=='9') {
                    Matrix m=new Matrix(); m.setRotate(180,50,82); p.transform(m);
                }
                break;
            case '7':
                p.moveTo(14,15); p.lineTo(87,15); p.lineTo(32,150);
                break;
            case '8':
                p.addOval(18,14,82,78,Path.Direction.CW);
                p.addOval(13,78,87,150,Path.Direction.CW);
                break;
            default: break;
        }
        return p;
    }
    static Path rounded(String value,int weight) {
        Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        float stroke = 8f + weight*.24f;
        pen.setStyle(Paint.Style.STROKE);
        pen.setStrokeCap(Paint.Cap.ROUND);
        pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStrokeWidth(stroke);
        Path row = new Path();
        float left=0;
        for(int i=0;i<value.length();i++) {
            char c=value.charAt(i);
            if(c==':') {
                float radius=stroke*.56f;
                row.addCircle(left+15,55,radius,Path.Direction.CW);
                row.addCircle(left+15,117,radius,Path.Direction.CW);
                left+=45;
            } else {
                Path line=figure(c), solid=new Path();
                pen.getFillPath(line,solid);
                // Merge joins before painting the lit edge on the outline.
                if(c=='4'||c=='6'||c=='8'||c=='9')solid.op(new Path(),Path.Op.UNION);
                row.addPath(solid,left,0);
                left+=112;
            }
        }
        return row;
    }
    private Path line(String value,float s) {
        Path result=new Path();
        if(face==ROUND) {
            result=rounded(value,thickness);
            // Adapt the width to the phone while preserving the size slider and equal-width digits.
            float base=Math.min(getWidth(),density*540f)*.88f*size/140f/477f;
            if(!lock)base=s/183f;
            Matrix m=new Matrix(); m.setScale(base,base*stretch*.01f);
            result.transform(m);
        } else {
            Paint glyph=new Paint(digits);
            glyph.setTextSize(s);
            glyph.setLetterSpacing(-0.025f);
            glyph.getTextPath(value,0,value.length(),0,0,result);
            if(thickness>0) {
                glyph.setStyle(Paint.Style.FILL_AND_STROKE);
                glyph.setStrokeWidth(s*thickness*.00072f);
                Path expanded=new Path();
                if(glyph.getFillPath(result,expanded))result=expanded;
            }
            Matrix m=new Matrix(); m.setScale(1f,stretch*.01f); result.transform(m);
        }
        RectF r=new RectF(); result.computeBounds(r,true);
        result.offset(-r.centerX(),-r.top);
        return result;
    }
    private void layoutFace() {
        float s = size*density;
        time.rewind();
        time.addPath(line(first,s));
        RectF r=new RectF(); time.computeBounds(r,true);
        if(stacked) {
            time.addPath(line(second,s),0,r.height()+s*.08f);
            time.computeBounds(r,true);
        }
        caption.setTextSize(dateSize*density);
        d.setEmpty();
        if(!date.isEmpty())caption.getTextBounds(date,0,date.length(),d);

        float width=Math.max(d.width(),r.width()), rowsHeight=r.height();
        float dateHeight = date.isEmpty() ? 0 : d.height()+density*(lock?15:13);
        float height = rowsHeight+dateHeight;
        float inset = Math.min(density*12,Math.min(getWidth(),getHeight())*.07f);
        boolean full = lock && !(getContext() instanceof ClockEditor);
        float topInset=full?Math.min(48*density,getHeight()*.06f):inset;
        float bottomInset=full?Math.min(110*density,getHeight()*.22f):inset;
        float freeWidth=getWidth()-2*inset, freeHeight=getHeight()-topInset-bottomInset;
        scale = Math.min(1f,Math.min(freeWidth/Math.max(1f,width),freeHeight/Math.max(1f,height)));
        travelX = Math.max(0,freeWidth-width*scale);
        travelY = Math.max(0,freeHeight-height*scale);
        dx = inset+width*scale*.5f;
        dy = topInset;
        float top = dateMode==1 ? dateHeight : 0;
        time.offset(0,top);
        dateY = (dateMode==1 ? 0 : height-d.height())-d.top;
        digits.setShader(null);
        digits.clearShadowLayer();
        digits.setColor(color);
        caption.setColor(color);
        caption.clearShadowLayer();
        if(effect!=0) {
            caption.setShadowLayer(3*density,0,density,0x77000000);
            digits.setShadowLayer(6*density,0,2*density,0x52000000);
        }
        if(effect==2) {
            int light = mix(color,Color.WHITE,.60f);
            int soft = (mix(color,0xffd5e0ff,.24f)&0xffffff)|0x99000000;
            int main = (color&0xffffff)|0xd8000000;
            int reflective=(light&0xffffff)|0xb8000000;
            float bottom=top+Math.max(1f,rowsHeight);
            digits.setShader(new LinearGradient(-width*.075f,top,width*.075f,bottom,
                    new int[]{light,main,soft,reflective,main},new float[]{0,.22f,.62f,.84f,1}, Shader.TileMode.CLAMP));
            rim.setStrokeWidth(Math.max(1f,density*.94f));
            rim.setShader(new LinearGradient(-width*.1f,top,width*.1f,bottom,
                    new int[]{0xffffffff,0x5cffffff,0x33ffffff,0xe5ffffff},new float[]{0,.36f,.59f,1},Shader.TileMode.CLAMP));
        } else if(effect==3) {
            digits.setShadowLayer(10*density,0,0,color);
            digits.setColor(mix(color,Color.WHITE,.45f));
        }
        int alpha=255*opacity/100;
        digits.setAlpha(alpha); rim.setAlpha(alpha); caption.setAlpha(alpha);
        dirty=false;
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
        canvas.drawPath(time,digits);
        if(effect==2) canvas.drawPath(time,rim);
        if(!date.isEmpty()) canvas.drawText(date,-d.exactCenterX(),dateY,caption);
        canvas.restoreToCount(mark);
    }
}
