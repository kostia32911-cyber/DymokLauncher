package com.dymok.lauher;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import com.dymok.lauher.AppCatalog.Entry;

/** Customize icons inside the launcher, without retaining access to the selected photos. */
public class IconEditor extends Screen {
    private static final int PICK = 205;
    private static final int SIDE = 256;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final List<Entry> apps=new ArrayList<>(), shown=new ArrayList<>();
    private final Set<String> custom=new HashSet<>();
    private AppCatalog catalog;
    private AppRows adapter;
    private TextView empty, detail;
    private EditText search;
    private ListView list;
    private boolean ready, saving;
    private String pending, autoPick;
    private int refresh;
    private final SharedPreferences.OnSharedPreferenceChangeListener changes=(prefs,key)->{
        if("iconsRev".equals(key) || "hidden".equals(key)) load();
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        canvas();
        catalog=new AppCatalog(this);
        if(state==null) autoPick=getIntent().getStringExtra("package");
        else {
            pending=state.getString("pending");
            autoPick=state.getString("autoPick");
        }
        LinearLayout title=row();
        pad(title,16,6);
        TextView heading=text("Значки",25,LIGHT,true);
        heading.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        title.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("Готово",15,accent,true);
        touch(close,0x24ffffff,22,false);pad(close,18,8);
        close.setOnClickListener(v->finish());
        title.addView(close,box(-2,dp(48),0));
        body.addView(title,box(-1,-2,0));
        detail=text("",14,DIM,false);pad(detail,18,8);
        setBusy(false);
        body.addView(detail,box(-1,-2,0));
        search=new EditText(this);
        search.setHint("Поиск приложений");search.setHintTextColor(DIM);
        search.setTextColor(LIGHT);search.setTextSize(16);search.setSingleLine(true);
        search.setBackground(shape(0x24ffffff,18,true));
        search.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        pad(search,16,10);search.setMinHeight(dp(50));
        LinearLayout.LayoutParams params=box(-1,-2,6);
        params.leftMargin=params.rightMargin=dp(16);
        body.addView(search,params);
        list=new ListView(this);list.setDivider(null);
        list.setSelector(shape(Color.TRANSPARENT,0,false));
        list.setPadding(dp(12),dp(10),dp(12),dp(10));list.setClipToPadding(false);
        list.setItemsCanFocus(true);
        adapter=new AppRows();list.setAdapter(adapter);
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        empty=text("Загрузка…",15,DIM,false);
        body.addView(empty,new LinearLayout.LayoutParams(-1,0,1));list.setEmptyView(empty);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(Editable value){}
            public void onTextChanged(CharSequence t,int a,int b,int c){filter();list.setSelection(0);}
        });
        if(state!=null)search.setText(state.getString("query",""));
        title.setFocusableInTouchMode(true);title.requestFocus();
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN|
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    @Override protected void onStart(){
        super.onStart();
        prefs.registerOnSharedPreferenceChangeListener(changes);
        load();
    }
    @Override protected void onStop(){
        prefs.unregisterOnSharedPreferenceChangeListener(changes);
        super.onStop();
    }
    @Override protected void onDestroy(){
        refresh++;catalog.close();super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putString("query",search.getText().toString());
        out.putString("pending",pending);
        out.putString("autoPick",autoPick);
        super.onSaveInstanceState(out);
    }

    private boolean hidden(String name) {
        return prefs.getStringSet("hidden",Collections.emptySet()).contains(name);
    }

    private void load() {
        int id=++refresh;
        catalog.read(entries->{
            if(isFinishing() || isDestroyed() || id!=refresh)return;
            Set<String> seen=new HashSet<>();
            apps.clear();
            for(Entry e:entries){
                String pkg=e.id.getPackageName();
                if(!hidden(pkg) && seen.add(pkg))apps.add(e);
            }
            File dir=AppCatalog.directory(this);
            IO.execute(()->{
                String[] files=dir.list();
                runOnUiThread(()->{
                    if(isFinishing() || isDestroyed() || id!=refresh)return;
                    custom.clear();
                    if(files!=null)Collections.addAll(custom,files);
                    catalog.invalidate();
                    ready=true;filter();
                    if(autoPick!=null && pending==null) {
                        String pkg=autoPick;autoPick=null;
                        for(int i=0;i<apps.size();i++) {
                            Entry e=apps.get(i);
                            if(e.id.getPackageName().equals(pkg)) {
                                list.setSelection(i);
                                choose(pkg);
                                return;
                            }
                        }
                    }
                });
            });
        });
    }

    private void setBusy(boolean value) {
        saving=value;
        detail.setText(value?"Сохраняю значок…":"Нажми на приложение и выбери фото. Значок изменится только в этом лаунчере.");
    }

    private void filter() {
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for(Entry e:apps)
            if(!hidden(e.id.getPackageName()) && e.query.contains(q))shown.add(e);
        empty.setText(ready?"Приложения не найдены":"Загрузка…");
        adapter.notifyDataSetChanged();
    }

    private void choose(String pkg) {
        if(saving || pending!=null || hidden(pkg))return;
        pending=pkg;
        Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {startActivityForResult(picker,PICK);}
        catch(RuntimeException unable){
            try {startActivityForResult(new Intent(picker).setAction(Intent.ACTION_GET_CONTENT),PICK);}
            catch(RuntimeException ignored){pending=null;note("Не удалось открыть выбор фото");}
        }
    }

    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=PICK)return;
        String pkg=pending;pending=null;
        if(pkg==null || hidden(pkg) || resultCode!=RESULT_OK)return;
        Uri uri=data==null?null:data.getData();
        if(uri==null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())){
            note("Выбери другое изображение");return;
        }
        update(pkg,uri);
    }

    // Writes run sequentially, including across screen rotations. No URI is kept after import.
    private void update(String pkg,Uri photo) {
        if(saving || pending!=null || hidden(pkg))return;
        setBusy(true);
        Context app=getApplicationContext();
        IO.execute(()->{
            File dir=AppCatalog.directory(app);
            File file=AppCatalog.customFile(dir,pkg);
            boolean ok=false;
            try {
                if(photo==null)ok=!file.exists() || file.delete();
                else {writeIcon(app,photo,file);ok=true;}
            } catch(Exception | OutOfMemoryError ignored) {}
            final boolean done=ok;
            if(done)prefs.edit().putInt("iconsRev",prefs.getInt("iconsRev",0)+1).apply();
            runOnUiThread(()->{
                if(isDestroyed() || isFinishing())return;
                setBusy(false);
                if(done) {
                    if(photo==null)custom.remove(file.getName());else custom.add(file.getName());
                    catalog.invalidate();adapter.notifyDataSetChanged();
                }
                note(done?(photo==null?"Значок восстановлен":"Значок изменён"):
                        (photo==null?"Не удалось вернуть значок":"Не удалось сохранить фото. Попробуй другое изображение."));
            });
        });
    }

    private static void writeIcon(Context app,Uri uri,File target) throws IOException {
        File dir=target.getParentFile();
        if(!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory())throw new IOException();
        Bitmap src;
        if(Build.VERSION.SDK_INT>=28){
            src=ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.getContentResolver(),uri),(decoder,info,s)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                float scale=Math.min(1f,1024f/Math.max(w,h));
                decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } else {
            // The common still-image decoder also corrects EXIF orientation on API 24–27.
            src=WallpaperLayer.read(app,uri,false);
        }
        if(src==null)throw new IOException();
        Bitmap out=Bitmap.createBitmap(SIDE,SIDE,Bitmap.Config.ARGB_8888);
        File tmp=null;
        try {
            int w=src.getWidth(),h=src.getHeight(),size=Math.min(w,h);
            int x=(w-size)/2, y=(h-size)/2;
            new Canvas(out).drawBitmap(src,new Rect(x,y,x+size,y+size),
                    new Rect(0,0,SIDE,SIDE),new Paint(Paint.FILTER_BITMAP_FLAG));
            tmp=File.createTempFile("icon-", ".tmp", dir);
            try(FileOutputStream stream=new FileOutputStream(tmp)){
                if(!out.compress(Bitmap.CompressFormat.PNG,100,stream)) throw new IOException();
                stream.getFD().sync();
            }
            if(!tmp.renameTo(target))throw new IOException();
        } finally {
            if(tmp!=null && tmp.exists())tmp.delete();
            src.recycle();out.recycle();
        }
    }

    private class AppRows extends BaseAdapter {
        @Override public int getCount(){return shown.size();}
        @Override public Entry getItem(int i){return shown.get(i);}
        @Override public long getItemId(int i){return i;}
        @Override public View getView(int i,View recycled,ViewGroup parent){
            Item holder;
            if(recycled==null)holder=new Item();
            else holder=(Item)recycled.getTag();
            Entry e=getItem(i);
            String pkg=e.id.getPackageName();
            boolean changed=custom.contains(AppCatalog.customFile(AppCatalog.directory(IconEditor.this),pkg).getName());
            holder.label.setText(e.label);
            holder.action.setText(changed?"Заменить фото":"Выбрать фото");
            holder.reset.setVisibility(changed?View.VISIBLE:View.GONE);
            holder.choose.setContentDescription(e.label+", "+holder.action.getText());
            holder.reset.setContentDescription("Вернуть исходный значок для "+e.label);
            holder.choose.setOnClickListener(v->choose(pkg));
            holder.reset.setOnClickListener(v->update(pkg,null));
            catalog.icon(e,holder.icon);
            return holder.container;
        }
    }

    private class Item {
        final LinearLayout container=row(),choose=row();
        final TextView label=text("",16,LIGHT,true),action=text("",13,accent,false);
        final TextView reset=text("Сбросить",14,DIM,true);
        final ImageView icon=new ImageView(IconEditor.this);
        Item(){
            container.setTag(this);pad(container,0,3);
            pad(choose,12,10);touch(choose,0x14ffffff,18,false);
            container.addView(choose,new LinearLayout.LayoutParams(0,-2,1));
            choose.addView(icon,box(dp(46),dp(46),0));
            LinearLayout words=column();
            LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(12);
            choose.addView(words,wp);
            label.setSingleLine(true);label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.START);action.setGravity(Gravity.START);
            words.addView(label,box(-1,-2,0));
            words.addView(action,box(-1,-2,3));
            pad(reset,10,8);touch(reset,0x20ffffff,18,false);
            reset.setMinHeight(dp(48));
            LinearLayout.LayoutParams rp=box(-2,-2,0);rp.leftMargin=dp(6);
            container.addView(reset,rp);
        }
    }
}
