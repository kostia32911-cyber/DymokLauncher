package com.dymok.lauher;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.LruCache;
import android.widget.ImageView;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.text.Collator;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/** Reads only launchable activities. Labels and icons are loaded off the main thread. */
final class AppCatalog {
    static final class Entry {
        final ComponentName id;
        final String label, query;
        final ResolveInfo info;
        Entry(ResolveInfo info, String title) {
            this.info = info;
            id = new ComponentName(info.activityInfo.packageName, info.activityInfo.name);
            label = title;
            query = (title+" "+id.getPackageName()).toLowerCase(Locale.ROOT);
        }
    }

    private final Screen owner;
    private final File iconDir;
    private final AtomicInteger iconGeneration=new AtomicInteger();
    private int revision;
    private final PackageManager pm;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final ExecutorService icons=Executors.newFixedThreadPool(2);
    private final LruCache<ComponentName,Bitmap> cache=new LruCache<ComponentName,Bitmap>(6*1024*1024) {
        @Override protected int sizeOf(ComponentName key, Bitmap value) {return value.getAllocationByteCount();}
    };
    private final AtomicInteger generation=new AtomicInteger();
    private final int iconPx;
    private boolean closed;
    AppCatalog(Screen owner) {
        this.owner=owner; pm=owner.getPackageManager();
        iconDir=directory(owner);
        revision=owner.prefs.getInt("iconsRev",0);
        iconPx=Math.min(owner.dp(62),180);
    }
    void read(Consumer<List<Entry>> callback) {
        if (closed) return;
        int ticket=generation.incrementAndGet();
        worker.execute(()->{
            ArrayList<Entry> next=new ArrayList<>();
            Set<ComponentName> found=new HashSet<>();
            try {
                Intent main=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                for (ResolveInfo item:pm.queryIntentActivities(main,0)) {
                    ActivityInfo info=item.activityInfo;
                    if(info==null || !info.enabled || !info.exported
                            || "com.dymok.lauher".equals(info.packageName)) continue;
                    try {
                        CharSequence title=item.loadLabel(pm);
                        String label=title==null?info.packageName:title.toString().trim();
                        Entry e=new Entry(item,label.isEmpty()?info.packageName:label);
                        if(found.add(e.id)) next.add(e);
                    } catch(RuntimeException ignored) {}
                }
                Collator col=Collator.getInstance(Locale.getDefault());
                col.setStrength(Collator.PRIMARY);
                Collections.sort(next,(a,b)->col.compare(a.label,b.label));
            } catch(RuntimeException ignored) {next.clear();}
            owner.runOnUiThread(()->{
                if(!closed && generation.get()==ticket)callback.accept(next);
            });
        });
    }

    List<Entry> initial(List<Entry> apps) {
        List<Entry> result=new ArrayList<>();
        Intent[] actions={new Intent(Intent.ACTION_DIAL),new Intent(Intent.ACTION_SENDTO,Uri.parse("smsto:")),
            new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.com")),
            new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALENDAR),
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR),
            new Intent(android.provider.Settings.ACTION_SETTINGS)};
        for(Intent i:actions) {
            try {
                ResolveInfo r=pm.resolveActivity(i,PackageManager.MATCH_DEFAULT_ONLY);
                if(r==null || r.activityInfo==null) continue;
                for(Entry e:apps) if(e.id.getPackageName().equals(r.activityInfo.packageName)) {
                    if(!result.contains(e))result.add(e);
                    break;
                }
            } catch(RuntimeException ignored) {}
        }
        for(Entry e:apps) {
            if(result.size()>=8)break;
            if(!result.contains(e))result.add(e);
        }
        return result;
    }

    static File directory(Context context) {
        return new File(context.getFilesDir(), "icons");
    }

    // One stable, local file per package, shared by all its launchable components.
    static File customFile(File directory,String packageName) {
        String name=UUID.nameUUIDFromBytes(packageName.getBytes(StandardCharsets.UTF_8)).toString();
        return new File(directory,name+".png");
    }

    private Bitmap loadIcon(Entry e) {
        File file=customFile(iconDir,e.id.getPackageName());
        if(file.isFile()) {
            try {
                Bitmap custom=BitmapFactory.decodeFile(file.getPath());
                if(custom!=null) return custom;
            } catch(RuntimeException ignored) {}
        }
        Drawable drawable=e.info.loadIcon(pm).mutate();
        Bitmap bmp=Bitmap.createBitmap(iconPx,iconPx,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bmp);
        if(android.os.Build.VERSION.SDK_INT>=26 && drawable instanceof AdaptiveIconDrawable) {
            // Render both adaptive layers without Android's fixed mask. The home
            // screen supplies its own corner radius, including square and circle.
            AdaptiveIconDrawable adaptive=(AdaptiveIconDrawable)drawable;
            Drawable background=adaptive.getBackground(), foreground=adaptive.getForeground();
            if(background!=null && foreground!=null) {
                int extra=Math.round(iconPx*.25f); // 108 dp adaptive asset with 72 dp visible.
                background.setBounds(-extra,-extra,iconPx+extra,iconPx+extra);
                foreground.setBounds(-extra,-extra,iconPx+extra,iconPx+extra);
                background.draw(canvas);
                foreground.draw(canvas);
                return bmp;
            }
        }
        drawable.setBounds(0,0,iconPx,iconPx);
        drawable.draw(canvas);
        return bmp;
    }

    void icon(Entry e, ImageView view) {
        if(revision!=owner.prefs.getInt("iconsRev",0))invalidate();
        view.setTag(e.id);
        Bitmap bitmap=cache.get(e.id);
        if(bitmap!=null){view.setImageBitmap(bitmap);return;}
        view.setImageDrawable(pm.getDefaultActivityIcon());
        if (closed) return;
        int ticket=iconGeneration.get();
        icons.execute(()->{
            if(ticket!=iconGeneration.get())return;
            try {
                Bitmap bmp=loadIcon(e);
                owner.runOnUiThread(()->{
                    if(closed || ticket!=iconGeneration.get())return;
                    cache.put(e.id,bmp);
                    if(e.id.equals(view.getTag()))view.setImageBitmap(bmp);
                });
            } catch(RuntimeException | OutOfMemoryError ignored) {}
        });
    }
    void invalidate(){
        revision=owner.prefs.getInt("iconsRev",0);
        iconGeneration.incrementAndGet();
        cache.evictAll();
    }
    void close() {
        closed=true;generation.incrementAndGet();worker.shutdownNow();icons.shutdownNow();invalidate();
    }
}
