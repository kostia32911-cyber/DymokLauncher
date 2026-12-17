package com.dymok.lauher;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;
import com.dymok.lauher.AppCatalog.Entry;

public class MainActivity extends Screen {
    private AppCatalog catalog;
    private List<Entry> allApps=new ArrayList<>(), apps=new ArrayList<>(), pins=new ArrayList<>();
    private boolean drawer,secret,loaded,watching;
    private SleepCover cover;
    private GridAdapter gridAdapter;
    private EditText search;
    private TextView empty;
    private GridView grid;
    private ScrollView desktop;
    private long refreshed;
    private int page, pages=1;
    private Map<String,?> snapshot;
    private AlertDialog folderDialog;
    private final BroadcastReceiver changes=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent intent) {
            catalog.invalidate();reload();
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        catalog=new AppCatalog(this);
        canvas();
        if(Build.VERSION.SDK_INT>=33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,this::back);
        if(state!=null)page=state.getInt("page",0);
        if(state!=null && state.getBoolean("drawer")) openDrawer(state.getString("q",""));
        else home();
        cover=new SleepCover(this);
        reload();
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        try {
            if(Build.VERSION.SDK_INT>=33) registerReceiver(changes,filter,Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(changes,filter);
            watching=true;
        }catch(RuntimeException ignored){}
        if(loaded && SystemClock.elapsedRealtime()-refreshed>15000)reload();
    }
    @Override protected void onResume(){
        super.onResume();
        cover.resume();
        if(!cover.showing())updateAfterCover();
    }
    void prepareCover(){
        if(drawer||folderDialog!=null)home();
        body.animate().cancel();body.setAlpha(1);body.setTranslationX(0);body.setTranslationY(0);
    }
    @Override public void onWindowFocusChanged(boolean hasFocus){
        super.onWindowFocusChanged(hasFocus);
        if(cover!=null)cover.focus(hasFocus);
        if(hasFocus && cover!=null&&!cover.showing()&&!prefs.getBoolean("intro21",false)){
            android.app.KeyguardManager k=getSystemService(android.app.KeyguardManager.class);
            if(k!=null&&!k.isKeyguardLocked()&&!k.isDeviceLocked()&&getIntent().hasCategory(Intent.CATEGORY_HOME)){
                settings();
            }
        }
    }
    void updateAfterCover(){
        if(snapshot!=null && !snapshot.equals(prefs.getAll())){
            if(theme!=prefs.getInt("theme",0)) canvas();
            applyCatalog();
            if(drawer) openDrawer(search.getText().toString());
            else home();
        }
        snapshot=null;
    }
    @Override protected void onPause(){
        if(secret)home();
        cover.pause();
        snapshot=prefs.getAll();
        super.onPause();
    }
    @Override protected void onStop(){
        if(watching){unregisterReceiver(changes);watching=false;}
        super.onStop();
    }
    @Override protected void onDestroy(){
        if(cover!=null)cover.close();
        if(folderDialog!=null)folderDialog.dismiss();
        catalog.close();super.onDestroy();
    }
    @Override protected void onSaveInstanceState(Bundle state){
        state.putInt("page",page);
        state.putBoolean("drawer",drawer&&!secret);
        if(search!=null&&!secret)state.putString("q",search.getText().toString());
        super.onSaveInstanceState(state);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(!cover.showing()){page=0;home();}}
    @Override public void onBackPressed(){back();}
    private void back(){
        if(cover.showing()){cover.unlock();return;}
        if(drawer)home();
        else if(page!=0)turn(0);
        else if(!getIntent().hasCategory(Intent.CATEGORY_HOME))finish();
    }
    private int columns(){return prefs.getInt("columns",4);}
    private int rows(){return prefs.getInt("rows",prefs.getBoolean("clock",false)?4:6);}
    private int capacity(){return columns()*rows();}
    private void reload() {
        catalog.read(list->{
            refreshed=SystemClock.elapsedRealtime();
            loaded=true;allApps=list;applyCatalog();
            if(drawer)filter();else home();
        });
    }
    private boolean hidden(Entry e){
        return prefs.getStringSet("hidden",Collections.emptySet()).contains(e.id.getPackageName());
    }
    private void applyCatalog(){
        apps=new ArrayList<>();
        for(Entry e:allApps)if(!hidden(e))apps.add(e);
        String saved=prefs.getString("pins",null);
        pins=new ArrayList<>();
        if(saved==null && !apps.isEmpty()){
            pins=catalog.initial(apps);
        }else if(saved!=null){
            Map<String,Entry> index=new HashMap<>();
            for(Entry e:allApps)index.put(e.id.flattenToString(),e);
            for(String id:saved.split("\\|")){
                Entry e=index.get(id);if(e!=null && !pins.contains(e))pins.add(e);
            }
        }
        // A newly installed app gets a home slot, unless its owner previously
        // chose to keep only the drawer entry. Existing slots keep their order.
        boolean changed=saved==null && !apps.isEmpty();
        Set<Entry> placed=new HashSet<>(pins);
        for(Entry e:apps){
            if(placed.contains(e)||prefs.getBoolean("drawer."+e.id.flattenToString(),false))continue;
            if(e.id.getPackageName().equals(getPackageName()))
                pins.add(Math.min(8,pins.size()),e);
            else pins.add(e);
            changed=true;
        }
        if(changed)save();
    }
    private void save(){
        List<String> ids=new ArrayList<>();
        for(Entry e:pins)ids.add(e.id.flattenToString());
        prefs.edit().putString("pins",TextUtils.join("|",ids)).apply();
    }
    private String folder(Entry e){return prefs.getString("folder."+e.id.flattenToString(),"");}
    private String folderName(String id){return prefs.getString("name."+id,"Папка");}
    private final class Slot{
        String id;
        List<Entry> members=new ArrayList<>();
        Slot(String id,Entry first){this.id=id;members.add(first);}
        String label(){return id.isEmpty()?members.get(0).label:folderName(id);}
    }
    private final ArrayList<Slot> slots=new ArrayList<>();
    private int dockSize;
    private void layoutPins(){
        slots.clear();
        Map<String,Slot> groups=new LinkedHashMap<>();
        for(Entry e:pins) {
            if(hidden(e))continue;
            String id=folder(e);
            if(!id.isEmpty()&&groups.containsKey(id))groups.get(id).members.add(e);
            else {
                Slot s=new Slot(id,e);
                slots.add(s);if(!id.isEmpty())groups.put(id,s);
            }
        }
        dockSize=prefs.getBoolean("dock",true)?Math.min(slots.size(),prefs.getInt("dockCount",4)):0;
        pages=Math.max(1,(slots.size()-dockSize+capacity()-1)/capacity());
        if(loaded) page=Math.max(0,Math.min(pages-1,page));
    }
    private void home(){
        if(folderDialog!=null){folderDialog.dismiss();folderDialog=null;}
        if(search!=null){
            InputMethodManager im=getSystemService(InputMethodManager.class);
            if(im!=null)im.hideSoftInputFromWindow(search.getWindowToken(),0);
        }
        if(secret)getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        secret=false;search=null;grid=null;gridAdapter=null;empty=null;
        drawer=false;body.removeAllViews();body.setBackgroundColor(Color.TRANSPARENT);
        layoutPins();
        desktop=new ScrollView(this);desktop.setFillViewport(true);
        desktop.setVerticalScrollBarEnabled(false);
        LinearLayout content=column();
        content.setPadding(dp(10),dp(10),dp(10),dp(2));
        desktop.addView(content,new ScrollView.LayoutParams(-1,-2));
        body.addView(desktop,new LinearLayout.LayoutParams(-1,0,1));
        content.setOnLongClickListener(v->{settings();return true;});
        if(prefs.getBoolean("clock",false)){
            ClockFace face=new ClockFace(this,false);
            int height=Math.max(138,Math.min(200,getResources().getConfiguration().screenHeightDp/4));
            content.addView(face,box(-1,dp(height),0));
            face.setOnLongClickListener(v->{go(ClockEditor.class);return true;});
        }
        if(loaded && slots.size()==dockSize){
            TextView hint=text("Удерживай значок в списке приложений, чтобы закрепить его здесь",14,LIGHT,false);
            pad(hint,18,16);hint.setBackground(glass(24));hint.setOnClickListener(v->openDrawer(""));
            content.addView(hint,box(-1,-2,0));
        }else{
            int cols=columns(), first=dockSize+page*capacity();
            int pitch=iconPx(cols)+dp(4);
            if(prefs.getBoolean("labels",true))pitch+=caption("A").getLineHeight()+dp(3);
            // Equal vertical rhythm on every page, including a partial final page.
            for(int r=0;r<rows();r++){
                LinearLayout strip=row();strip.setMinimumHeight(pitch);
                for(int j=0;j<cols;j++){
                    int index=first+r*cols+j;
                    View view=index<slots.size()?slotView(slots.get(index),false):new Space(this);
                    strip.addView(view,new LinearLayout.LayoutParams(0,-2,1));
                }
                content.addView(strip,new LinearLayout.LayoutParams(-1,-2,1));
            }
        }
        if(pages>1){
            LinearLayout dots=row();dots.setGravity(Gravity.CENTER);
            int start=Math.max(0,Math.min(page-3,pages-7));
            for(int n=start;n<Math.min(pages,start+7);n++){
                View dot=new View(this);dot.setBackground(shape(n==page?0xffffffff:0x78ffffff,5,false));
                int size=dp((n==start&&start>0||n==start+6&&pages>start+7)?4:6);
                LinearLayout.LayoutParams lp=box(size,size,0);
                lp.leftMargin=lp.rightMargin=dp(3);
                dots.addView(dot,lp);
            }
            dots.setContentDescription("Обзор страниц, "+(page+1)+" из "+pages);
            dots.setOnClickListener(v->overview());body.addView(dots,box(-1,dp(19),0));
        }
        LinearLayout actions=row();actions.setGravity(Gravity.CENTER);
        TextView searchButton=text("Поиск",13,Color.WHITE,true);
        searchButton.setContentDescription("Все приложения");
        searchButton.setCompoundDrawables(new Magnifier(),null,null,null);
        searchButton.setCompoundDrawablePadding(dp(4));
        searchButton.setShadowLayer(dp(2),0,1,0x88000000);
        searchButton.setBackground(frost(18,true));pad(searchButton,12,5);
        searchButton.setOnClickListener(v->{capsuleTap=lastTap;openDrawer("");});
        searchButton.setOnLongClickListener(v->{overview();return true;});
        actions.addView(searchButton);
        actions.setOnLongClickListener(v->{settings();return true;});
        body.addView(actions,box(-1,dp(47),0));
        if(dockSize>0){
            LinearLayout dock=row();dock.setBackground(frost(32,false));pad(dock,6,11);
            for(int i=0;i<dockSize;i++)dock.addView(slotView(slots.get(i),true),new LinearLayout.LayoutParams(0,-2,1));
            LinearLayout.LayoutParams lp=box(-1,-2,2);
            lp.leftMargin=lp.rightMargin=dp(11);lp.bottomMargin=dp(8);body.addView(dock,lp);
        }
    }

    private GradientDrawable frost(int radius,boolean dark){
        int strength=prefs.getInt("glass",65);
        if(strength==0||prefs.getBoolean("eco",false))return glass(radius);
        int a=190-strength*3/2;
        int[] stops=dark?new int[]{Color.argb(a+16,80,81,105),Color.argb(a,27,27,44)}
            :new int[]{Color.argb(a+18,245,248,255),Color.argb(a,198,200,224),Color.argb(a+8,236,242,255)};
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TL_BR,stops);
        g.setCornerRadius(dp(radius));g.setStroke(Math.max(1,dp(1)),Color.argb(24+strength,255,255,255));
        return g;
    }
    private final class Magnifier extends Drawable{
        private final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
        Magnifier(){
            setBounds(0,0,dp(13),dp(13));
            brush.setColor(Color.WHITE);brush.setStyle(Paint.Style.STROKE);brush.setStrokeCap(Paint.Cap.ROUND);
        }
        @Override public void draw(Canvas canvas){
            Rect r=getBounds();float unit=r.width()/13f;
            brush.setStrokeWidth(1.65f*unit);
            canvas.drawCircle(r.left+5.4f*unit,r.top+5.4f*unit,4.15f*unit,brush);
            canvas.drawLine(r.left+8.5f*unit,r.top+8.5f*unit,r.left+11.8f*unit,r.top+11.8f*unit,brush);
        }
        @Override public void setAlpha(int alpha){brush.setAlpha(alpha);}
        @Override public void setColorFilter(ColorFilter filter){brush.setColorFilter(filter);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }

    private int iconPx(int n){
        int width=getResources().getConfiguration().screenWidthDp;
        int size=Math.min(prefs.getInt("iconSize",60),Math.max(28,(width-34)/n-8));
        if(!prefs.contains("iconSize")&&!drawer && getResources().getConfiguration().screenHeightDp>width){
            int height=getResources().getConfiguration().screenHeightDp;
            int reserve=165+(prefs.getBoolean("dock",true)?70:0);
            if(prefs.getBoolean("clock",false))reserve+=Math.max(138,Math.min(200,height/4));
            size=Math.min(size,Math.max(36,(height-reserve)/rows()-21));
        }
        return dp(size);
    }
    private ImageView image(Entry e,int size){
        ImageView icon=new ImageView(this);
        int radius=Math.min(size/2,dp(prefs.getInt("iconRadius",14)));
        icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        icon.setBackground(shape(0x24ffffff,prefs.getInt("iconRadius",14),false));
        GradientDrawable edge=new GradientDrawable();
        edge.setColor(Color.TRANSPARENT);edge.setCornerRadius(radius);edge.setStroke(1,0x46ffffff);
        icon.setForeground(edge);
        icon.setOutlineProvider(new ViewOutlineProvider(){
            @Override public void getOutline(View view,Outline out){out.setRoundRect(0,0,view.getWidth(),view.getHeight(),radius);}
        });
        icon.setClipToOutline(true);catalog.icon(e,icon);return icon;
    }
    private TextView caption(String label){
        TextView t=text(label,12,Color.WHITE,true);t.setIncludeFontPadding(false);t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);
        t.setShadowLayer(dp(4),0,1,0xff0a0817);return t;
    }
    private LinearLayout slotView(Slot slot,boolean dock){
        Entry e=slot.members.get(0);
        if(slot.id.isEmpty())return tile(e,true,dock);
        LinearLayout item=column();item.setGravity(Gravity.CENTER);pad(item,2,2);
        item.setContentDescription("Папка "+slot.label());
        int side=iconPx(dock?dockSize:columns());
        LinearLayout mosaic=column();mosaic.setGravity(Gravity.CENTER);
        mosaic.setBackground(glassPanel(17,prefs.getInt("folderGlass",65)));
        for(int i=0;i<4;i+=2){
            LinearLayout r=row();
            for(int j=i;j<i+2;j++){
                int length=(int)(side*.37f);
                View child=j<slot.members.size()?image(slot.members.get(j),length):new Space(this);
                LinearLayout.LayoutParams lp=box(length,length,0);lp.setMargins(2,2,2,2);r.addView(child,lp);
            }
            mosaic.addView(r,box(-2,-2,0));
        }
        item.addView(mosaic,box(side,side,0));
        if(!dock&&prefs.getBoolean("labels",true))item.addView(caption(slot.label()),box(-1,-2,3));
        touch(item,0,16,false);
        item.setOnClickListener(v->folderPopup(slot));
        item.setOnLongClickListener(v->{nameFolder(slot.id,null);return true;});
        return item;
    }
    private LinearLayout tile(Entry app,boolean home,boolean dock){
        LinearLayout item=column();item.setGravity(Gravity.CENTER);pad(item,2,home?2:7);
        item.setContentDescription(app.label);
        int size=iconPx(dock?dockSize:columns());
        item.addView(image(app,size),box(size,size,0));
        if(!dock&&(!home||prefs.getBoolean("labels",true)))item.addView(caption(app.label),box(-1,-2,3));
        if(home){
            touch(item,0,16,false);
            item.setOnClickListener(v->launch(app));
            item.setOnLongClickListener(v->{options(app);return true;});
        }
        return item;
    }
    private void go(Class<?> activity){startActivity(new Intent(this,activity));}
    private void settings(){
        startActivity(new Intent(this,SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    }
    private void launch(Entry e){
        if(!secret&&hidden(e))return;
        if(folderDialog!=null)folderDialog.dismiss();
        try {
            if(getPackageName().equals(e.id.getPackageName()))settings();
            else startActivity(Intent.makeMainActivity(e.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            if(drawer)home();
        }catch(RuntimeException error){note("Не удалось открыть приложение");reload();}
    }
    private void folderPopup(Slot slot){
        LinearLayout panel=column();pad(panel,16,16);
        panel.setBackground(glassPanel(28,prefs.getInt("folderGlass",65)));
        TextView heading=text(slot.label(),21,LIGHT,true);pad(heading,4,9);panel.addView(heading,box(-1,-2,0));
        for(int i=0;i<slot.members.size();i+=3){
            LinearLayout strip=row();
            for(int j=0;j<3;j++){
                View v=i+j<slot.members.size()?tile(slot.members.get(i+j),true,false):new Space(this);
                strip.addView(v,new LinearLayout.LayoutParams(0,-2,1));
            }
            panel.addView(strip,box(-1,-2,4));
        }
        Button edit=button("Изменить название",false);
        edit.setOnClickListener(v->{folderDialog.dismiss();nameFolder(slot.id,null);});
        panel.addView(edit,box(-1,-2,8));
        Button add=button("Добавить приложения",true);
        add.setOnClickListener(v->{folderDialog.dismiss();fillFolder(slot);});
        panel.addView(add,box(-1,-2,8));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        folderDialog=new AlertDialog.Builder(this).setView(scroll).create();
        folderDialog.show();
        folderDialog.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
    }
    private void fillFolder(Slot slot){
        ArrayList<Entry> list=new ArrayList<>(apps);list.removeAll(slot.members);
        if(list.isEmpty()){note("Все приложения уже в папке");return;}
        String[] labels=new String[list.size()];boolean[] checked=new boolean[list.size()];
        for(int i=0;i<labels.length;i++)labels[i]=list.get(i).label;
        new AlertDialog.Builder(this).setTitle(slot.label()).setMultiChoiceItems(labels,checked,(d,n,on)->checked[n]=on)
            .setNegativeButton("Отмена",null).setPositiveButton("Добавить",(d,n)->{
                SharedPreferences.Editor editor=prefs.edit();
                for(int i=0;i<checked.length;i++)if(checked[i]){
                    Entry e=list.get(i);if(!pins.contains(e))pins.add(e);
                    editor.remove("drawer."+e.id.flattenToString());
                    editor.putString("folder."+e.id.flattenToString(),slot.id);
                }
                editor.apply();save();home();
            }).show();
    }
    private void assign(Entry e,String id){
        if(!pins.contains(e))pins.add(e);
        prefs.edit().remove("drawer."+e.id.flattenToString()).putString("folder."+e.id.flattenToString(),id).apply();
        save();layoutPins();if(!drawer)home();else note("Рабочий стол обновлён");
    }
    private void nameFolder(String id,Entry entry){
        EditText input=new EditText(this);input.setSingleLine(true);input.setHint("Название папки");
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        if(entry==null)input.setText(folderName(id));
        new AlertDialog.Builder(this).setTitle(entry==null?"Название":"Новая папка").setView(input)
            .setNegativeButton("Отмена",null).setPositiveButton("Готово",(d,n)->{
                String name=input.getText().toString().trim();
                prefs.edit().putString("name."+id,name.isEmpty()?"Папка":name).apply();
                if(entry!=null)assign(entry,id);else home();
            }).show();
    }
    private void folders(Entry e){
        layoutPins();List<String> names=new ArrayList<>(),ids=new ArrayList<>();
        names.add("+   Создать папку");
        for(Slot s:slots)if(!s.id.isEmpty()){names.add(s.label());ids.add(s.id);}
        if(ids.isEmpty()){nameFolder(UUID.randomUUID().toString(),e);return;}
        new AlertDialog.Builder(this).setTitle("Добавить в папку").setItems(names.toArray(new String[0]),
            (d,n)->{if(n==0)nameFolder(UUID.randomUUID().toString(),e);else assign(e,ids.get(n-1));}).show();
    }
    private void options(Entry e){
        if(secret)return;
        if(folderDialog!=null)folderDialog.dismiss();
        int idx=pins.indexOf(e);
        LinkedHashMap<String,Runnable> items=new LinkedHashMap<>();
        items.put(idx<0?"Закрепить на рабочем столе":"Убрать с рабочего стола",()->{
            if(idx<0)pins.add(e);else pins.remove(e);
            prefs.edit().remove("folder."+e.id.flattenToString())
                .putBoolean("drawer."+e.id.flattenToString(),idx>=0).apply();
            save();if(!drawer)home();else note(idx<0?"Закреплено":"Убрано с рабочего стола");
        });
        if(idx!=0||!folder(e).isEmpty())items.put(prefs.getBoolean("dock",true)?"В начало дока":"В начало",()->{
            pins.remove(e);pins.add(0,e);assign(e,"");
        });
        if(idx>=0)items.put("Переместить в конец",()->{pins.remove(e);pins.add(e);assign(e,"");});
        if(!folder(e).isEmpty())items.put("Вынести из папки",()->assign(e,""));
        items.put("Добавить в папку",()->folders(e));
        items.put("Изменить значок",()->startActivity(new Intent(this,IconEditor.class).putExtra("package",e.id.getPackageName())));
        if(!getPackageName().equals(e.id.getPackageName()))items.put("Скрыть приложение",()->{
            String gesture=CustomizeActivity.SECRET[prefs.getInt("secret",0)];
            new AlertDialog.Builder(this).setTitle("Скрыть в Dымке?").setMessage("Жест на рабочем столе для открытия списка\n"+gesture+
                "\n\nВ настройках Android приложение останется видимым.").setNegativeButton("Отмена",null).setPositiveButton("Скрыть",(d,n)->{
                    Set<String> copy=new HashSet<>(prefs.getStringSet("hidden",Collections.emptySet()));copy.add(e.id.getPackageName());
                    prefs.edit().putStringSet("hidden",copy).apply();applyCatalog();if(drawer)filter();else home();
                }).show();
        });
        items.put("О приложении",()->{
            try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+e.id.getPackageName())));}
            catch(RuntimeException ex){note("Настройки недоступны");}
        });
        String[] labels=items.keySet().toArray(new String[0]);
        new AlertDialog.Builder(this).setTitle(e.label).setItems(labels,(d,n)->{
            if(!apps.contains(e)){note("Список обновился, выбери значок ещё раз");return;}
            items.get(labels[n]).run();
        }).show();
    }
    private void findApps(){
        openDrawer("");search.requestFocus();
        EditText field=search;
        field.post(()->{if(field==search)getSystemService(InputMethodManager.class).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);});
    }
    private void openDrawer(String query){
        drawer=true; desktop=null; body.removeAllViews();body.setBackgroundColor(0xe5101022);
        LinearLayout title=row();pad(title,14,8);
        TextView heading=text(secret?"Скрытые":"Приложения",24,LIGHT,true);heading.setGravity(Gravity.START);
        heading.setPadding(dp(6),0,0,0);
        title.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView close=text("Закрыть",14,accent,true);pad(close,10,6);touch(close,0,16,false);
        close.setOnClickListener(v->home());title.addView(close,box(-2,dp(48),0));
        body.addView(title,box(-1,-2,0));
        search=new EditText(this);search.setSingleLine(true);search.setTextSize(16);search.setTextColor(LIGHT);
        search.setHint("Поиск приложений");search.setHintTextColor(0xffc7c4d9);
        search.setBackground(shape(0x24ffffff,18,true));pad(search,16,10);
        search.setMinHeight(dp(50));search.setImeOptions(EditorInfo.IME_ACTION_SEARCH|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        LinearLayout.LayoutParams fp=box(-1,-2,0);fp.leftMargin=fp.rightMargin=dp(16);
        body.addView(search,fp);
        TextView tip=text(secret?"Список закроется при выходе":"Удерживай значок для настройки",13,DIM,false);pad(tip,6,9);
        body.addView(tip,box(-1,-2,0));
        grid=new GridView(this);grid.setNumColumns(columns());grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setPadding(dp(12),0,dp(12),dp(10));grid.setVerticalSpacing(dp(4));
        grid.setSelector(shape(0x31ffffff,16,false));
        gridAdapter=new GridAdapter();
        grid.setAdapter(gridAdapter);
        grid.setOnItemClickListener((parent,v,pos,id)->launch(gridAdapter.getItem(pos)));
        grid.setOnItemLongClickListener((parent,v,pos,id)->{options(gridAdapter.getItem(pos));return true;});
        body.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
        empty=text("",15,DIM,false);empty.setOnClickListener(v->{search.setText("");reload();});
        body.addView(empty,new LinearLayout.LayoutParams(-1,0,1));grid.setEmptyView(empty);
        search.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_SEARCH && gridAdapter.getCount()>0){launch(gridAdapter.getItem(0));return true;}
            return false;
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void afterTextChanged(Editable value){}
            public void onTextChanged(CharSequence t,int a,int b,int c){filter();}
        });
        title.setFocusableInTouchMode(true);title.requestFocus();
        search.setSaveEnabled(false);search.setText(query);
        filter();animatePage(0,30);
    }
    private void filter(){
        if(!drawer||gridAdapter==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        gridAdapter.filtered.clear();
        for(Entry e:allApps)if(hidden(e)==secret&&e.query.contains(q))gridAdapter.filtered.add(e);
        empty.setText(!loaded?"Загрузка…":q.isEmpty()?(secret?"Нет скрытых приложений":"Обновить список"):"Ничего не найдено. Сбросить поиск");
        gridAdapter.notifyDataSetChanged();grid.setSelection(0);
    }
    private final class GridAdapter extends BaseAdapter {
        final ArrayList<Entry> filtered=new ArrayList<>();
        public int getCount(){return filtered.size();}
        public Entry getItem(int i){return filtered.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            Entry e=getItem(i);
            if(recycled==null)return tile(e,false,false);
            LinearLayout row=(LinearLayout)recycled;
            row.setContentDescription(e.label);
            catalog.icon(e,(ImageView)row.getChildAt(0));
            ((TextView)row.getChildAt(1)).setText(e.label);
            return row;
        }
    }

    private void animatePage(int horizontal,int vertical){
        int duration=prefs.getInt("motion",220);
        body.animate().cancel();body.setAlpha(1);body.setTranslationX(0);body.setTranslationY(0);
        if(prefs.getBoolean("eco",false)||duration<=0)return;
        body.setTranslationX(dp(horizontal));body.setTranslationY(dp(vertical));body.setAlpha(.68f);
        body.animate().translationX(0).translationY(0).alpha(1).setDuration(duration)
            .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
    }
    private void turn(int target){
        if(target>=pages){openDrawer("");return;}
        if(target<0)target=pages-1;
        int direction=target>page?1:-1;page=target;home();animatePage(direction*70,0);
    }
    private void overview(){
        String[] list=new String[pages+1];
        for(int i=0;i<pages;i++){
            int first=dockSize+i*capacity();
            list[i]=(i==page?"✓   ":"")+"Страница "+(i+1)+(first<slots.size()?"  ·  "+slots.get(first).label():"");
        }
        list[pages]="Все приложения";
        new AlertDialog.Builder(this).setTitle("Обзор страниц").setItems(list,(d,n)->turn(n))
            .setPositiveButton("Оформление",(d,n)->go(CustomizeActivity.class)).show();
    }
    private void perform(String key,int fallback){
        switch(prefs.getInt(key,fallback)){
            case 0:openDrawer("");break;
            case 1:go(ShadeActivity.class);break;
            case 2:findApps();break;
            case 3:if(page>0&&key.equals("swipeRight"))turn(page-1);else go(WidgetsActivity.class);break;
            case 4:turn(page+1);break;
            case 5:turn(page-1);break;
            case 6:settings();break;
            case 7:go(LockActivity.class);break;
            case 8:overview();break;
        }
    }
    private float x0,y0,midX,midY,span,tapX,tapY;
    private long lastTap,capsuleTap;
    private boolean multi,consume,canUp,canDown;
    private float distance(MotionEvent e){
        return (float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0));
    }
    private void cancel(MotionEvent e){
        MotionEvent c=MotionEvent.obtain(e);c.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(c);c.recycle();
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        if(cover!=null&&cover.showing())return super.dispatchTouchEvent(e);
        int a=e.getActionMasked();
        if(a==MotionEvent.ACTION_DOWN){
            consume=multi=false;
            x0=e.getX();y0=e.getY();
            if(drawer&&!secret&&capsuleTap!=0&&e.getEventTime()-capsuleTap<ViewConfiguration.getDoubleTapTimeout()
                    &&Math.hypot(x0-tapX,y0-tapY)<dp(36)){
                capsuleTap=0;consume=true;findApps();return true;
            }
            capsuleTap=0;
            canUp=desktop==null||!desktop.canScrollVertically(1);
            canDown=desktop==null||!desktop.canScrollVertically(-1);
        }
        if(consume)return true;
        if(drawer)return super.dispatchTouchEvent(e);
        if(a==MotionEvent.ACTION_POINTER_DOWN){
            lastTap=0;
            if(e.getPointerCount()!=2){consume=true;return true;}
            multi=true;midX=(e.getX(0)+e.getX(1))/2;midY=(e.getY(0)+e.getY(1))/2;span=distance(e);
            cancel(e);return true;
        }
        if(multi){
            if(a==MotionEvent.ACTION_POINTER_UP&&e.getPointerCount()==2){
                consume=true;
                float dx=(e.getX(0)+e.getX(1))/2-midX,dy=(e.getY(0)+e.getY(1))/2-midY;
                float moved=(float)Math.hypot(dx,dy),diff=span-distance(e);
                if(diff>dp(40)&&diff>moved){perform("pinch",8);return true;}
                int direction=-1;
                if(moved>dp(56))direction=Math.abs(dx)>Math.abs(dy)?(dx<0?2:3):(dy<0?0:1);
                else if(moved<dp(18)&&Math.abs(diff)<dp(20)&&e.getEventTime()-e.getDownTime()<400)direction=4;
                if(direction==prefs.getInt("secret",0)){
                    secret=true;getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);openDrawer("");
                }
            }
            return true;
        }
        if(a==MotionEvent.ACTION_UP){
            float dx=e.getX()-x0,dy=e.getY()-y0;
            if(Math.abs(dx)>dp(64)&&Math.abs(dx)>1.3f*Math.abs(dy)){
                cancel(e);lastTap=0;
                if(dx<0)perform("swipeLeft",4);else perform("swipeRight",3);
                return true;
            }
            if(Math.abs(dy)>dp(65)&&Math.abs(dy)>1.3f*Math.abs(dx)&&(dy<0?canUp:canDown)){
                cancel(e);lastTap=0;
                if(dy<0)perform("swipeUp",0);else perform("swipeDown",1);
                return true;
            }
            if(Math.hypot(dx,dy)<dp(14)&&e.getEventTime()-e.getDownTime()<230){
                if(lastTap!=0&&e.getEventTime()-lastTap<ViewConfiguration.getDoubleTapTimeout()&&
                       Math.hypot(x0-tapX,y0-tapY)<dp(36)){
                    lastTap=0;cancel(e);perform("doubleTap",2);return true;
                }
                lastTap=e.getEventTime();tapX=x0;tapY=y0;
            }else lastTap=0;
        }
        return super.dispatchTouchEvent(e);
    }
}
