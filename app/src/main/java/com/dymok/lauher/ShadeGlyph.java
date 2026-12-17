package com.dymok.lauher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Small line icons drawn in a 24 x 24 viewport. */
final class ShadeGlyph extends View {
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();

    ShadeGlyph(Context context, String glyph, int color) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        stroke.setColor(color);
        stroke.setStrokeWidth(1.9f);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        switch (glyph) {
            case "wifi":
                for (int r = 14; r > 3; r -= 4)
                    path.addArc(12-r, 19-r, 12+r, 19+r, 224, 92);
                dot(12,19,0.65f);
                break;
            case "bluetooth":
                line(6,7, 17,17, 11,22, 11,2, 17,7, 6,17);
                break;
            case "sound":
                line(3,9, 7,9, 12,5, 12,19, 7,15, 3,15, 3,9);
                path.addArc(7,7,17,17,-42,84);
                path.addArc(3,3,21,21,-45,90);
                break;
            case "display":
                dot(12,12,4.2f);
                for (int i=0; i<8; i++) {
                    float x=(float)Math.cos(i*Math.PI/4), y=(float)Math.sin(i*Math.PI/4);
                    line(12+7.8f*x,12+7.8f*y,12+10*x,12+10*y);
                }
                break;
            case "location":
                path.moveTo(12,22);
                path.cubicTo(10,19,4,14,4,10);
                path.addArc(4,2,20,18,180,180);
                path.cubicTo(20,14,14,19,12,22);
                dot(12,10,2.7f);
                break;
            case "settings":
                line(3,7,6,7); line(12,7,21,7); dot(9,7,3);
                line(3,17,12,17); line(18,17,21,17); dot(15,17,3);
                break;
            case "plane":
                line(12,2, 14,4, 14,9, 21,14, 21,16, 14,14, 14,18, 16,21,
                        8,21, 10,18, 10,14, 3,16, 3,14, 10,9, 10,4, 12,2);
                break;
            case "apps":
                for (int x=4; x<=14; x+=10)
                    for (int y=4; y<=14; y+=10)
                        path.addRoundRect(x,y,x+6,y+6,1.7f,1.7f,Path.Direction.CW);
                break;
            case "bell":
                path.moveTo(5,12);
                path.lineTo(5,10);
                path.addArc(5,3,19,17,180,180);
                line(19,10,19,12,21,17,3,17,5,12);
                path.addArc(9,16,15,22,42,96);
                break;
            case "open":
                line(6,18, 18,6); line(6,6, 18,6, 18,18);
                break;
        }
    }

    private void dot(float x,float y,float radius) {
        path.addCircle(x,y,radius,Path.Direction.CW);
    }

    private void line(float... xy) {
        path.moveTo(xy[0],xy[1]);
        for (int i=2;i<xy.length;i+=2) path.lineTo(xy[i],xy[i+1]);
    }

    @Override protected void onDraw(Canvas canvas) {
        canvas.save();
        int scale = Math.min(getWidth(), getHeight());
        canvas.translate((getWidth()-scale)/2f, (getHeight()-scale)/2f);
        canvas.scale(scale/24f, scale/24f);
        canvas.drawPath(path,stroke);
        canvas.restore();
    }
}
