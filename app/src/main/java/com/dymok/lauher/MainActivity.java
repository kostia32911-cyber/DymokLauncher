package com.dymok.lauher;

import android.app.*;
import android.content.*;
import android.graphics.*;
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
    private List<Entry> apps=new ArrayList<>(),pins=new ArrayList<>();
    private boolean drawer,loaded,watching;
    private GridAdapter gridAdapter;
    private EditText search;
    private TextView empty;
    private LinearLayout homeGrid;
    private GridView grid;
    private long refreshed;
    private float startX, startY;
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
        if(state!=null && state.getBoolean("drawer")) openDrawer(state.getString("q",""));
        else home();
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
    @Override protected void onStop(){
        if(watching){unregisterReceiver(changes);watching=false;}
        super.onStop();
    }
    @Override protected void onDestroy(){catalog.close();super.onDestroy();}
    @Override protected void onSaveInstanceState(Bundle state){
        state.putBoolean("drawer",drawer);
        if(search!=null)state.putString("q",search.getText().toString());
        super.onSaveInstanceState(state);
    }
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);home();}
    @Override public void onBackPressed(){back();}
    private void back(){
        if(drawer)home();
        else if(!getIntent().hasCategory(Intent.CATEGORY_HOME))finish();
    }
    private int columns(){return prefs.getInt("columns",4);}
    private void reload() {
        catalog.read(list->{
            refreshed=SystemClock.elapsedRealtime();
            loaded=true;
            apps=list;
            String saved=prefs.getString("pins",null);
            pins=new ArrayList<>();
            if(saved==null && !apps.isEmpty()){
                pins=catalog.initial(apps);save();
            }else if(saved!=null){
                Map<String,Entry> index=new HashMap<>();
                for(Entry e:apps)index.put(e.id.flattenToString(),e);
                for(String id:saved.split("\\|")){
                    Entry e=index.get(id);if(e!=null && !pins.contains(e))pins.add(e);
                }
            }
            if(drawer)filter();else populate();
        });
    }
    private void save(){
        List<String> ids=new ArrayList<>();
        for(Entry e:pins)ids.add(e.id.flattenToString());
        prefs.edit().putString("pins",TextUtils.join("|",ids)).apply();
    }

    private void home(){
        if(search!=null){
            InputMethodManager im=getSystemService(InputMethodManager.class);
            if(im!=null)im.hideSoftInputFromWindow(search.getWindowToken(),0);
        }
        search=null;grid=null;gridAdapter=null;empty=null;
        drawer=false;body.removeAllViews();body.setBackgroundColor(Color.TRANSPARENT);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content=column();pad(content,14,8);
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout header=row();
        TextView date=new TextClock(this);
        ((TextClock)date).setFormat12Hour("EEEE, d MMMM");
        ((TextClock)date).setFormat24Hour("EEEE, d MMMM");
        date.setTextColor(LIGHT);date.setTextSize(15);date.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        date.setPadding(dp(9),0,0,0);
        header.addView(date,new LinearLayout.LayoutParams(0,-2,1));
        TextView options=text("Настроить",14,LIGHT,true);pad(options,16,8);
        touch(options,0x24ffffff,22,true);options.setOnClickListener(v->customize());
        header.addView(options,box(-2,dp(46),0));
        content.addView(header,box(-1,-2,4));
        spacer(content,0.42f);
        TextClock clock=new TextClock(this);
        clock.setFormat12Hour("HH:mm");clock.setFormat24Hour("HH:mm");
        clock.setTextColor(LIGHT);clock.setGravity(Gravity.CENTER);
        clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL));
        clock.setLetterSpacing(-0.055f);
        clock.setTextSize(Math.min(86f, getResources().getConfiguration().screenWidthDp*0.215f)/
                Math.max(1f,getResources().getConfiguration().fontScale));
        clock.setIncludeFontPadding(false);
        clock.setShadowLayer(dp(9),0,1,0x42000000);
        if(prefs.getBoolean("clock",true))content.addView(clock,box(-1,-2,12));
        spacer(content,1.9f);
        homeGrid=column();content.addView(homeGrid,box(-1,-2,22));
        populate();
        LinearLayout actions=row();pad(actions,18,14);
        Button all=button("Все приложения",true);
        all.setOnClickListener(v->openDrawer(""));
        actions.addView(all,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams p=box(-2,-2,0);p.leftMargin=dp(10);
        Button find=button("Поиск",false);
        find.setOnClickListener(v->{
            openDrawer("");search.requestFocus();
            EditText field=search;
            field.post(()->{if(field==search)getSystemService(InputMethodManager.class).showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);});
        });
        actions.addView(find,p);
        body.addView(actions,box(-1,-2,0));
        content.setOnLongClickListener(v->{customize();return true;});
    }
    private void populate(){
        if(homeGrid==null || drawer)return;
        homeGrid.removeAllViews();
        if(pins.isEmpty()){
            TextView hint=text(!loaded?"Загрузка…":apps.isEmpty()?"Обновить список приложений":
                "Удерживай значок в списке приложений, чтобы закрепить его здесь",14,LIGHT,false);
            pad(hint,18,20);touch(hint,0x50121224,22,true);
            hint.setOnClickListener(v->{if(apps.isEmpty())reload();else openDrawer("");});
            homeGrid.addView(hint,box(-1,-2,0));return;
        }
        int cols=columns();
        for(int i=0;i<pins.size();i+=cols){
            LinearLayout row=row();
            for(int j=0;j<cols;j++){
                View v=i+j<pins.size()?tile(pins.get(i+j),true):new Space(this);
                row.addView(v,new LinearLayout.LayoutParams(0,-2,1));
            }
            homeGrid.addView(row,box(-1,-2,4));
        }
    }
    private LinearLayout tile(Entry app,boolean home){
        LinearLayout item=column();item.setGravity(Gravity.CENTER);pad(item,2,7);
        item.setContentDescription(app.label);
        ImageView icon=new ImageView(this);
        int size=dp(Math.min(54,Math.max(34,(getResources().getConfiguration().screenWidthDp-36)/columns()-14)));
        item.addView(icon,box(size,size,0));catalog.icon(app,icon);
        if(!home || prefs.getBoolean("labels",true)){
            TextView t=text(app.label,12,LIGHT,false);
            t.setSingleLine(true);t.setEllipsize(TextUtils.TruncateAt.END);
            t.setShadowLayer(dp(3),0,1,0xff0a0817);
            item.addView(t,box(-1,-2,5));
        }
        if(home){
            touch(item,0,16,false);
            item.setOnClickListener(v->launch(app));
            item.setOnLongClickListener(v->{options(app);return true;});
        }
        return item;
    }
    private void launch(Entry e){
        try {
            startActivity(Intent.makeMainActivity(e.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            if(drawer)home();
        }catch(RuntimeException error){note("Не удалось открыть приложение");reload();}
    }
    private void options(Entry e){
        int idx=pins.indexOf(e);
        List<String> items=new ArrayList<>();
        items.add(idx<0?"Закрепить на рабочем столе":"Убрать с рабочего стола");
        if(idx>0)items.add("Переместить в начало");
        items.add("О приложении");
        new AlertDialog.Builder(this).setTitle(e.label).setItems(items.toArray(new String[0]),(d,n)->{
            if(n==items.size()-1){
                try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+e.id.getPackageName())));}
                catch(RuntimeException ex){note("Настройки недоступны");}
                return;
            }
            if(!apps.contains(e)){note("Список обновился, выбери значок ещё раз");return;}
            if(n==1){pins.remove(e);pins.add(0,e);}
            else if(idx<0){pins.add(e);note("Закреплено");}
            else {pins.remove(e);note("Убрано с рабочего стола");}
            save();
            if(!drawer)populate();
        }).show();
    }
    private void openDrawer(String query){
        drawer=true; homeGrid=null; body.removeAllViews();body.setBackgroundColor(0xe5101022);
        LinearLayout title=row();pad(title,14,8);
        TextView heading=text("Приложения",24,LIGHT,true);heading.setGravity(Gravity.START);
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
        TextView tip=text("Удерживай значок, чтобы закрепить его",13,DIM,false);pad(tip,6,9);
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
        search.setText(query);
        filter();
    }
    private void filter(){
        if(!drawer||gridAdapter==null)return;
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        gridAdapter.filtered.clear();
        for(Entry e:apps)if(e.query.contains(q))gridAdapter.filtered.add(e);
        empty.setText(!loaded?"Загрузка…":q.isEmpty()?"Обновить список":"Ничего не найдено. Сбросить поиск");
        gridAdapter.notifyDataSetChanged();grid.setSelection(0);
    }
    private final class GridAdapter extends BaseAdapter {
        final ArrayList<Entry> filtered=new ArrayList<>();
        public int getCount(){return filtered.size();}
        public Entry getItem(int i){return filtered.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View recycled,ViewGroup parent){
            Entry e=getItem(i);
            if(recycled==null)return tile(e,false);
            LinearLayout row=(LinearLayout)recycled;
            row.setContentDescription(e.label);
            catalog.icon(e,(ImageView)row.getChildAt(0));
            ((TextView)row.getChildAt(1)).setText(e.label);
            return row;
        }
    }

    private void customize(){
        LinearLayout panel=column();pad(panel,20,8);
        LinearLayout swatches=row();
        for(int i=0;i<TINT.length;i++){
            int choice=i;
            TextView swatch=text(i==theme?"✓":"",20,INK,true);
            swatch.setContentDescription(NAMES[i]);swatch.setSelected(i==theme);
            touch(swatch,TINT[i],30,false);
            swatch.setOnClickListener(v->{prefs.edit().putInt("theme",choice).apply();canvas();home();customDialog.dismiss();});
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(44),1);
            p.setMargins(dp(3),dp(4),dp(3),dp(4));swatches.addView(swatch,p);
        }
        panel.addView(text("Тема · "+NAMES[theme],15,DIM,false),box(-1,-2,0));
        panel.addView(swatches,box(-1,-2,10));
        Button cols=button("Столбцы · "+columns(),false);
        cols.setOnClickListener(v->{int next=columns()==5?3:columns()+1;
            prefs.edit().putInt("columns",next).apply();cols.setText("Столбцы · "+next);home();});
        panel.addView(cols,box(-1,-2,14));
        for(String key:new String[]{"clock","labels"}){
            Switch toggle=new Switch(this);toggle.setText(key.equals("clock")?"Часы":"Подписи значков");
            toggle.setTextColor(LIGHT);toggle.setTextSize(16);toggle.setChecked(prefs.getBoolean(key,true));
            toggle.setOnCheckedChangeListener((btn,value)->{prefs.edit().putBoolean(key,value).apply();home();});
            panel.addView(toggle,box(-1,dp(52),2));
        }
        Button setup=button("Выбор домашнего экрана",false);
        setup.setOnClickListener(v->{customDialog.dismiss();startActivity(new Intent(this,SetupActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));});
        panel.addView(setup,box(-1,-2,8));
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        customDialog=new AlertDialog.Builder(this).setTitle("Оформление").setView(scroll).setPositiveButton("Готово",null).create();
        customDialog.show();
    }
    private AlertDialog customDialog;
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(!drawer) {
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN){
                startX=event.getX();startY=event.getY();
            }else if(event.getActionMasked()==MotionEvent.ACTION_UP && startY-event.getY()>dp(92)
                    && Math.abs(startX-event.getX())<dp(55) && !body.getChildAt(0).canScrollVertically(1)
                    && body.getChildAt(0).getScrollY()==0){
                MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);cancel.recycle();openDrawer("");return true;
            }
        }
        return super.dispatchTouchEvent(event);
    }
}
