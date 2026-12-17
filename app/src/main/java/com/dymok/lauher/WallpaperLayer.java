package com.dymok.lauher;

import android.content.*;
import android.graphics.*;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.concurrent.*;

/** Owned by one screen. A player exists only while its video surface is visible. */
final class WallpaperLayer extends FrameLayout implements TextureView.SurfaceTextureListener {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int LIMIT = 2304;
    private static String cacheKey;
    private static WeakReference<Bitmap> cached = new WeakReference<>(null);

    private final SharedPreferences prefs;
    private final String key;
    private final ImageView still;
    private final View shade;
    private TextureView movie;
    private MediaPlayer player;
    private Bitmap frame;
    private String source = "";
    private boolean video, active, economy, closed, failed, reload;
    private int generation;

    static String prefix(boolean lock) { return lock ? "wall.lock." : "wall.home."; }

    WallpaperLayer(Context context, boolean lock) {
        super(context);
        prefs=context.getSharedPreferences("home",Context.MODE_PRIVATE);
        key=prefix(lock);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        still=new ImageView(context);
        still.setScaleType(ImageView.ScaleType.CENTER_CROP);
        addView(still,new LayoutParams(-1,-1));
        shade=new View(context);
        addView(shade,new LayoutParams(-1,-1));
    }

    void selectionChanged() {
        // A reselected URI can point to an edited or newly accessible document.
        reload=true;
        if (active) resume();
    }

    void resume() {
        if (closed) return;
        active=true;
        economy=prefs.getBoolean("eco",false);
        String next=prefs.getString(key+"uri","");
        boolean moving=prefs.getBoolean(key+"video",false);
        if (reload || !next.equals(source) || moving!=video) {
            reload=false;
            clearMovie();
            source=next;
            video=moving;
            failed=false;
            int request=++generation;
            String id=moving+"|"+next;
            setFrame(id.equals(cacheKey) ? cached.get() : null);
            if (!next.isEmpty() && frame==null) {
                Context app=getContext().getApplicationContext();
                IO.execute(()->{
                    Bitmap bitmap=read(app,Uri.parse(next),moving);
                    MAIN.post(()->{
                        if (closed || generation!=request) return;
                        if (bitmap!=null) {
                            cacheKey=id;
                            cached=new WeakReference<>(bitmap);
                            setFrame(bitmap);
                        } else if (active && getContext() instanceof WallpaperEditor) {
                            Toast.makeText(getContext(),"Файл недоступен. Выбери обои заново.",Toast.LENGTH_LONG).show();
                        }
                        updateMovie();
                    });
                });
            }
        }
        setShade(prefs.getInt(key+"shade",22));
        setBlur(prefs.getInt(key+"blur",0));
        updateMovie();
    }

    static void remember(Uri uri, boolean moving, Bitmap bitmap) {
        cacheKey=moving+"|"+uri;
        cached=new WeakReference<>(bitmap);
    }

    void setShade(int percent) {
        int value=source.isEmpty() ? 0 : Math.max(0, Math.min(80,percent));
        shade.setBackgroundColor(Color.argb(255*value/100,0,0,0));
    }

    void setBlur(int percent) {
        if (Build.VERSION.SDK_INT<31) return;
        float radius=getResources().getDisplayMetrics().density * Math.min(100,percent)*.18f;
        setRenderEffect(economy || source.isEmpty() || radius<=0f ? null :
                RenderEffect.createBlurEffect(radius,radius,Shader.TileMode.CLAMP));
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (active) updateMovie();
    }

    private void setFrame(Bitmap bitmap) {
        frame=bitmap;
        still.setImageBitmap(bitmap);
    }

    void pause() {
        active=false;
        clearMovie();
    }

    void release() {
        closed=true;
        generation++;
        pause();
        setFrame(null);
    }

    @Override protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (active) updateMovie();
    }

    @Override protected void onDetachedFromWindow() {
        clearMovie();
        super.onDetachedFromWindow();
    }

    private void updateMovie() {
        if (!active || !video || economy || failed || frame==null ||
                getWindowVisibility()!=VISIBLE || !isAttachedToWindow()) {
            clearMovie();
            return;
        }
        if (movie!=null) return;
        movie=new TextureView(getContext());
        movie.setOpaque(false);
        movie.setAlpha(0.01f);
        movie.setSurfaceTextureListener(this);
        addView(movie,1,new LayoutParams(-1,-1));
    }

    private void stopPlayer() {
        MediaPlayer old=player;
        player=null;
        if (old!=null) {
            try { old.release(); } catch (RuntimeException ignored) {}
        }
    }

    private void clearMovie() {
        stopPlayer();
        if (movie!=null) {
            movie.setSurfaceTextureListener(null);
            removeView(movie);
            movie=null;
        }
    }

    private void playbackError() {
        failed=true;
        clearMovie();
        if (active && getContext() instanceof WallpaperEditor)
            Toast.makeText(getContext(),"Видео не воспроизводится. Оставлен статичный кадр.",Toast.LENGTH_LONG).show();
    }

    @Override public void onSurfaceTextureAvailable(SurfaceTexture texture,int width,int height) {
        if (!active || movie==null) return;
        stopPlayer();
        Surface surface=new Surface(texture);
        try {
            player=new MediaPlayer();
            player.setSurface(surface);
            player.setOnErrorListener((mp,what,extra)->{
                if (player==mp) playbackError();
                return true;
            });
            player.setOnPreparedListener(mp->{
                if (player!=mp || !active) return;
                try {
                    mp.setVolume(0f,0f);
                    mp.setLooping(true);
                    cropMovie();
                    mp.start();
                } catch (RuntimeException e) { playbackError(); }
            });
            player.setDataSource(getContext(),Uri.parse(source));
            player.prepareAsync();
        } catch (Exception e) {
            MediaPlayer broken=player;
            post(()->{ if (player==broken) playbackError(); });
        }
        finally { surface.release(); }
    }

    private void cropMovie() {
        if (frame==null || movie==null || movie.getWidth()<1 || movie.getHeight()<1) return;
        int w=movie.getWidth(),h=movie.getHeight();
        float ratio=frame.getWidth()*(float)h/(frame.getHeight()*(float)w);
        Matrix matrix=new Matrix();
        matrix.setScale(Math.max(1f,ratio),Math.max(1f,1f/ratio),w*.5f,h*.5f);
        movie.setTransform(matrix);
    }

    @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface,int w,int h) { cropMovie(); }
    @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) {
        stopPlayer();
        return true;
    }
    @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) {
        if (movie!=null && movie.getAlpha()<1f) movie.setAlpha(1f);
    }

    /** Decode off the UI thread, cap both dimensions, and respect EXIF rotation. */
    static Bitmap read(Context app,Uri uri,boolean video) {
        if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) return null;
        ContentResolver resolver=app.getContentResolver();
        try {
            if (video) {
                MediaMetadataRetriever reader=new MediaMetadataRetriever();
                try {
                    reader.setDataSource(app,uri);
                    if (Build.VERSION.SDK_INT>=27)
                        return reader.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,LIMIT,LIMIT);
                    int w=Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                    int h=Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                    if ((long)w*h>8500000L) return null;
                    Bitmap b=reader.getFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if(b==null || Math.max(b.getWidth(),b.getHeight())<=LIMIT) return b;
                    float ratio=(float)LIMIT/Math.max(b.getWidth(),b.getHeight());
                    return Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*ratio)),
                             Math.max(1,Math.round(b.getHeight()*ratio)),true);
                } finally { reader.release(); }
            }
            if (Build.VERSION.SDK_INT>=28) {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri),(decoder,info,src)->{
                    int w=info.getSize().getWidth(), h=info.getSize().getHeight();
                    float scale=Math.min(1f,(float)LIMIT/Math.max(w,h));
                    decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            }
            BitmapFactory.Options opts=new BitmapFactory.Options();
            opts.inJustDecodeBounds=true;
            try (InputStream input=resolver.openInputStream(uri)) { BitmapFactory.decodeStream(input,null,opts); }
            if (opts.outWidth<=0 || opts.outHeight<=0) return null;
            opts.inSampleSize=1;
            while (Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>LIMIT) opts.inSampleSize*=2;
            opts.inJustDecodeBounds=false;
            Bitmap bitmap;
            try (InputStream input=resolver.openInputStream(uri)) { bitmap=BitmapFactory.decodeStream(input,null,opts); }
            if(bitmap==null) return null;
            try (InputStream input=resolver.openInputStream(uri)) {
                ExifInterface exif=new ExifInterface(input);
                int orientation=exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
                Matrix m=new Matrix();
                switch (orientation) {
                    case 2: m.setScale(-1,1); break;
                    case 3: m.setRotate(180); break;
                    case 4: m.setScale(1,-1); break;
                    case 5: m.setRotate(90); m.postScale(-1,1); break;
                    case 6: m.setRotate(90); break;
                    case 7: m.setRotate(-90); m.postScale(-1,1); break;
                    case 8: m.setRotate(-90); break;
                    default: return bitmap;
                }
                return Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);
            } catch (Exception ignored) { return bitmap; }
        } catch (Exception | OutOfMemoryError unavailable) { return null; }
    }
}
