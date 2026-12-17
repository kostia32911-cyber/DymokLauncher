package com.dymok.lauher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;
import java.lang.ref.WeakReference;

/** A static, resolution-bounded wallpaper. No draw-time allocation or animation. */
public final class SmokeBackdrop extends View {
    // Midnight, reflected light, lit glass, highlight.
    private static final int[][] PALETTES = {
        {0x03082C, 0x422ACC, 0x0A9FE7, 0xACF3FF},
        {0x05131B, 0x074D63, 0x16B8BD, 0xBCF7F1},
        {0x190F1D, 0x76345B, 0xF27657, 0xFFE0AE},
        {0x190D20, 0x722A66, 0xDE579E, 0xFFCEEA},
        {0x0C1015, 0x3B424B, 0x8B99A8, 0xECF3FB}
    };
    private final int[] palette;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Rect bounds = new Rect();
    private Bitmap cache;
    // Screens share the last surface while visible. No activity is retained.
    private static WeakReference<Bitmap> lastBitmap = new WeakReference<>(null);
    private static int[] lastPalette;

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
        Bitmap prior = lastBitmap.get();
        if (palette==lastPalette && prior!=null && prior.getWidth()==w && prior.getHeight()==h) {
            cache=prior;
            return;
        }
        int[] pixels = new int[w*h];
        float[][] rgb = new float[4][3];
        for (int i=0; i<4; i++) {
            for (int j=0; j<3; j++) rgb[i][j]=(palette[i] >> (16-8*j)) & 255;
        }
        float[] dark=rgb[0], haze=rgb[1], light=rgb[2], pearl=rgb[3];
        int seed = 120113;
        for (int col=0; col<w; col++) {
            float x=(col+0.5f)/w;
            // Each pane has a curved silhouette and its own reflected light.
            float a = 0.282f + 0.186f*x + 0.04f*(float)Math.sin(4.35*x-.12);
            float b = 0.431f - 0.055f*x + .056f*(float)Math.sin(4.8*x+0.02);
            float c = 0.641f - 0.29f*x + 0.038f*(float)Math.sin(5.8*x+0.21);
            float d = 0.37f + 0.366f*x + 0.086f*(float)Math.sin(4.6*x-0.13);
            float e = 0.752f - 0.031f*x - 0.241f*x*x + .037f*(float)Math.sin(5.6*x);
            float left = bell((x-0.02f)*1.8f), right = bell((x-1.08f)*2.1f);
            float refract = bell((x-0.48f)*3.1f);
            float source = bell((x-0.63f)*2.7f);
            float wa = 0.021f + 0.065f*left;
            float wb = 0.025f + 0.073f*source;
            float wc = 0.018f + 0.157f*bell((x-0.94f)*2.4f);
            float wd = 0.031f + 0.131f*bell((x-0.09f)*2.3f);
            float we = 0.033f + 0.137f*source;
            float fa=1f/wa, fb=1f/wb, fc=1f/wc, fd=1f/wd, fe=1f/we;
            for (int row=0; row<h; row++) {
                float y=(row+0.5f)/h;
                float u=y-a, v=y-b, z=y-c, t=y-d, p=y-e;
                float hazeAmt=0.087f+0.26f*bell(y*3.4f)*left + 0.31f*bell((y-.17f)*4.1f)*right;
                float blue=0.24f*bell((y-.225f)*6.9f)*left+0.38f*bell((y-.41f)*4.7f);
                float edge=0f;
                // Reflected gradients; narrow caustics on the lit edge of each plane.
                float mask=smooth(u*360f+.5f);
                hazeAmt+=mask*(.4f*bell(u*6f)-hazeAmt*.67f);
                blue+=mask*((.15f+.60f*left)*bell(u*fa)-blue*.7f);
                edge+=(.11f+.16f*left)*bell(u*280f)+.065f*bell(u*58f);

                mask=smooth(v*360f+.5f);
                hazeAmt+=mask*((.52f+.28f*left)*bell((v-.09f)*6.5f)-hazeAmt*.91f);
                blue+=mask*((.23f+.71f*source)*bell(v*fb)-blue*.81f);
                edge=edge*(1-.8f*mask)+(.09f+.38f*source)*bell(v*330f)
                        +source*.21f*bell(v*52f)+.066f*bell((v-.36f*wb)*110f);

                mask=smooth(z*360f+.5f);
                hazeAmt+=mask*((.33f+.35f*right)*bell((z-.09f)*7.3f)-hazeAmt*.82f);
                blue+=mask*((.20f+.85f*right)*bell(z*fc)-blue*.74f);
                edge=edge*(1-.62f*mask)+(.045f+.61f*right)*bell(z*300f)
                        +right*.27f*bell((z-.004f)*52f)+.074f*bell((z-.24f*wc)*178f);

                mask=smooth(t*360f+.5f);
                hazeAmt+=mask*((.06f+.54f*source)*bell((t-.05f)*4.4f)-hazeAmt*.83f);
                blue+=mask*((.26f+.61f*left)*bell(t*fd)-blue*.75f);
                edge=edge*(1-.73f*mask)+(.14f+.61f*left)*bell(t*285f)
                        +(.05f+.28f*left)*bell(t*55f)+.14f*bell((t-.21f*wd)*180f)+.21f*left*bell((t-.49f*wd)*31f);

                mask=smooth(p*360f+.5f);
                hazeAmt+=mask*((.08f+.58f*right)*bell((p-.11f)*4.2f)-hazeAmt*.88f);
                blue+=mask*((.035f+.71f*right)*bell(p*fe)-blue*.77f);
                edge=edge*(1-.71f*mask)+(.03f+.38f*right)*bell(p*320f)
                        +right*.16f*bell(p*57f) + refract*.036f*bell((p+.22f*we)*220f);

                seed=seed*1664525+1013904223;
                float grain=((seed>>>24)-127.5f)*.011f;
                int r=channel(dark[0]+haze[0]*hazeAmt+light[0]*blue+pearl[0]*edge+grain);
                int g=channel(dark[1]+haze[1]*hazeAmt+light[1]*blue+pearl[1]*edge+grain);
                int bl=channel(dark[2]+haze[2]*hazeAmt+light[2]*blue+pearl[2]*edge+grain);
                pixels[row*w+col]=0xff000000|(r<<16)|(g<<8)|bl;
            }
        }
        cache=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);
        lastBitmap=new WeakReference<>(cache);
        lastPalette=palette;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (cache == null) canvas.drawColor(0xff000000 | palette[0]);
        else canvas.drawBitmap(cache,null,bounds,paint);
    }
}
