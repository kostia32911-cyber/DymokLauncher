package com.dymok.lauher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

/** A static, resolution-bounded wallpaper. No draw-time allocation or animation. */
public final class SmokeBackdrop extends View {
    // Midnight, reflected light, lit glass, highlight.
    private static final int[][] PALETTES = {
        {0x090C1C, 0x443086, 0x826AF6, 0xE2D8FF},
        {0x05131B, 0x074D63, 0x16B8BD, 0xBCF7F1},
        {0x190F1D, 0x76345B, 0xF27657, 0xFFE0AE},
        {0x190D20, 0x722A66, 0xDE579E, 0xFFCEEA},
        {0x0C1015, 0x3B424B, 0x8B99A8, 0xECF3FB}
    };
    private final int[] palette;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Rect bounds = new Rect();
    private Bitmap cache;

    public SmokeBackdrop(Context context, int theme) {
        super(context);
        palette = PALETTES[theme >= 0 && theme < PALETTES.length ? theme : 0];
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    // Compact falloff with a soft shoulder and no expensive per-pixel exponentials.
    private static float bell(float t) {
        float a = 1f + t*t;
        return 1f / (a*a);
    }
    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t*t*(3f-2f*t);
    }
    private static int channel(float c) {
        return Math.max(0, Math.min(255, (int)c));
    }
    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        bounds.set(0, 0, width, height);
        if (width <= 0 || height <= 0) return;
        float scale = Math.min(1f, Math.min(880f / Math.max(width,height), 480f / Math.min(width,height)));
        int w = Math.max(1,Math.round(width*scale)), h = Math.max(1,Math.round(height*scale));
        if (cache != null && cache.getWidth()==w && cache.getHeight()==h) return;
        int[] pixels = new int[w*h];
        float[][] rgb = new float[4][3];
        for (int i=0; i<4; i++) {
            for (int j=0; j<3; j++) rgb[i][j]=(palette[i] >> (16-8*j)) & 255;
        }
        float[] dark=rgb[0], haze=rgb[1], light=rgb[2], pearl=rgb[3];
        int seed = 120113;
        for (int col=0; col<w; col++) {
            float x=(col+0.5f)/w;
            // Each glass fold has an independent crest, width, light source and occluded side.
            float a = 0.456f - 0.063f*x + 0.052f*(float)Math.sin(5.85*x-0.64)
                    + 0.015f*(float)Math.sin(10.3*x+0.35);
            float b = 0.315f + 0.172f*x + 0.048f*(float)Math.sin(4.5*x+0.48);
            float c = 0.528f - 0.101f*x + 0.050f*(float)Math.sin(5.0*x+1.25);
            float d = 0.255f + 0.095f*x + 0.075f*(float)Math.sin(3.55*x+0.18);
            float wa = 0.015f + 0.076f*bell((x-0.18f)*3.5f) + 0.043f*bell((x-1.10f)*5f);
            float wb = 0.014f + 0.067f*bell((x-0.84f)*3.65f);
            float wc = 0.020f + 0.05f*bell((x-0.5f)*3f);
            float source = 0.22f + 0.78f*bell((x-0.72f)*3.2f);
            float left = bell((x-0.08f)*2.5f), right = bell((x-0.97f)*2.25f);
            float knot = bell((x-0.56f)*5f);
            float fa = 1f/wa, fb = 1f/wb, fc = 1f/wc;
            for (int row=0; row<h; row++) {
                float y=(row+0.5f)/h;
                float u=y-a, v=y-b, z=y-c;
                // Reflected gradients keep the upper sky and space behind dock icons quiet.
                float fog = 0.055f + 0.30f*bell((y-0.08f)*3.6f)*right
                        + 0.36f*bell((y-0.325f)*5.5f)*left
                        + 0.38f*bell((y-0.50f)*4.2f)*right
                        + 0.12f*bell((y-0.84f)*5f)*left;
                float shade = 0.90f - 0.65f*smooth((y-0.48f)/0.17f);
                float body = 0.13f*bell((y-d)*19f)*(0.35f+left)
                        + (0.32f+0.23f*right)*bell((u+wa*0.32f)*fa)
                        + (0.21f+0.16f*left)*bell((v-wb*0.35f)*fb)
                        + (0.13f+0.26f*left)*bell(z*fc);
                float glow = (0.18f+0.28f*source)*bell(u*fa*2.7f)
                        + (0.06f+0.20f*left)*bell((v-0.004f)*fb*2.15f)
                        + 0.14f*bell((z+0.002f)*fc*2.7f)
                        + 0.066f*bell((u+wa*0.78f)*fa*5.2f);
                float rim = source*(0.175f*bell(u*140f)+0.26f*bell(u*660f))
                        + (0.035f+0.17f*left)*bell(v*330f)
                        + (0.085f+0.075f*knot)*bell(z*370f)
                        + 0.05f*bell((u+wa*0.78f)*430f);
                float occlusion = 1f - 0.57f*bell((u-wa*0.48f)*fa*1.72f)
                        - 0.31f*bell((v+wb*0.58f)*fb*1.95f);
                float mist=fog+shade*body*occlusion;
                float glass=shade*glow*occlusion, edge=shade*rim;
                seed=seed*1664525+1013904223;
                float grain=((seed>>>24)-127.5f)*0.0125f;
                int r=channel(dark[0]+haze[0]*mist+light[0]*glass+pearl[0]*edge+grain);
                int g=channel(dark[1]+haze[1]*mist+light[1]*glass+pearl[1]*edge+grain);
                int bl=channel(dark[2]+haze[2]*mist+light[2]*glass+pearl[2]*edge+grain);
                pixels[row*w+col]=0xff000000|(r<<16)|(g<<8)|bl;
            }
        }
        cache=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
    }

    @Override protected void onDraw(Canvas canvas) {
        if (cache == null) canvas.drawColor(0xff000000 | palette[0]);
        else canvas.drawBitmap(cache,null,bounds,paint);
    }
}
