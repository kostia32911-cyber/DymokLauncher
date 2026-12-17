package com.dymok.lauher;

import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import com.dymok.lauher.AppCatalog.Entry;

/** Manages visibility only. Launching hidden apps is handled by the selected home gesture. */
public final class HiddenActivity extends Screen {
    private AppCatalog catalog;
    private List<Entry> all = Collections.emptyList();
    private final List<Entry> shown = new ArrayList<>();
    private Set<String> hidden;
    private final Apps adapter = new Apps();
    private EditText search;
    private TextView gesture, count, empty;
    private boolean ready;
    private int choice;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        canvas();
        catalog = new AppCatalog(this);
        hidden = new HashSet<>(prefs.getStringSet("hidden",Collections.emptySet()));
        choice = Math.max(0, Math.min(CustomizeActivity.SECRET.length-1,prefs.getInt("secret",0)));
        LinearLayout page = column();
        pad(page,16,6);
        body.addView(page,box(-1,-1,0));

        LinearLayout top = row();
        TextView title = text("Скрытые приложения",21,LIGHT,true);
        title.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView done = text("Готово",15,INK,true);
        pad(done,15,12);
        touch(done,accent,20,false);
        done.setOnClickListener(v->finish());
        top.addView(done,box(-2,dp(48),0));
        page.addView(top,box(-1,-2,0));

        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextColor(LIGHT);
        search.setHint("Поиск приложений");
        search.setHintTextColor(DIM);
        search.setTextSize(16);
        search.setImeOptions(EditorInfo.IME_ACTION_DONE);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setBackground(glass(19));
        pad(search,16,8);
        page.addView(search,box(-1,dp(50),12));
        page.setFocusableInTouchMode(true);
        page.requestFocus();

        ListView list = new ListView(this);
        list.setDivider(null);
        list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(true);
        list.setSelector(android.R.color.transparent);
        list.setClipToPadding(false);
        list.setPadding(0,0,0,dp(16));
        LinearLayout header = column();
        LinearLayout card = column();
        card.setBackground(glass(23));
        pad(card,16,15);
        TextView gestureTitle = text("Жест на главном экране",14,DIM,false);
        gestureTitle.setGravity(Gravity.START);
        card.addView(gestureTitle);
        gesture = text(CustomizeActivity.SECRET[choice],17,LIGHT,true);
        gesture.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout selector = row();
        selector.addView(gesture,new LinearLayout.LayoutParams(0,-2,1));
        TextView change = text("Изменить",14,accent,true);
        change.setPadding(dp(6),0,0,0);
        selector.addView(change);
        selector.setMinimumHeight(dp(44));
        card.addView(selector);
        card.setFocusable(true);
        card.setOnClickListener(v->chooseGesture());
        TextView info = text("Дымок уберёт отмеченные приложения с главного экрана, из папок, поиска, списка приложений и своей шторки уведомлений. В Android они останутся видны. Жест не защищает паролем.",14,DIM,false);
        info.setGravity(Gravity.START);
        info.setLineSpacing(dp(2),1);
        card.addView(info,box(-1,-2,4));
        header.addView(card,box(-1,-2,4));
        count = text("",15,LIGHT,true);
        count.setGravity(Gravity.START);
        pad(count,5,12);
        header.addView(count);
        empty = text("Загрузка…",15,DIM,false);
        pad(empty,12,16);
        header.addView(empty);
        list.addHeaderView(header,null,false);
        list.setAdapter(adapter);
        page.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int length,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int length) {}
            @Override public void afterTextChanged(Editable s) {
                filter();
                list.setSelection(s.length()==0 || shown.isEmpty()?0:1);
            }
        });
        if(saved!=null) search.setText(saved.getString("query",""));
    }

    private void chooseGesture() {
        new AlertDialog.Builder(this).setTitle("Жест для скрытых приложений")
                .setSingleChoiceItems(CustomizeActivity.SECRET,choice,(dialog,index)->{
                    choice=index;
                    prefs.edit().putInt("secret",index).apply();
                    gesture.setText(CustomizeActivity.SECRET[index]);
                    dialog.dismiss();
                }).setNegativeButton("Отмена",null).show();
    }

    @Override protected void onStart() {
        super.onStart();
        catalog.read(entries->{ all=entries; ready=true; filter(); });
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("query",search.getText().toString());
        super.onSaveInstanceState(out);
    }
    @Override protected void onDestroy() {
        catalog.close();
        super.onDestroy();
    }
    private void filter() {
        String q = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        Set<String> seen = new HashSet<>();
        shown.clear();
        for(Entry entry : all) {
            String name = entry.id.getPackageName();
            if(!name.equals(getPackageName()) && entry.query.contains(q) && seen.add(name)) shown.add(entry);
        }
        updateCount();
        empty.setVisibility(shown.isEmpty()?View.VISIBLE:View.GONE);
        if(ready) empty.setText(q.isEmpty()?"Нет доступных приложений":"Ничего не найдено");
        adapter.notifyDataSetChanged();
    }
    private void updateCount() {
        int n = 0;
        for(Entry e:shown) if(hidden.contains(e.id.getPackageName())) n++;
        count.setText("Скрыто в списке   "+n+" из "+shown.size());
    }
    private void toggle(String name,boolean checked) {
        Set<String> edited = new HashSet<>(hidden);
        if(checked) edited.add(name); else edited.remove(name);
        prefs.edit().putStringSet("hidden",edited).apply();
        hidden=edited;
        updateCount();
    }

    private final class Apps extends BaseAdapter {
        @Override public int getCount() {return shown.size();}
        @Override public Entry getItem(int position) {return shown.get(position);}
        @Override public long getItemId(int position) {return position;}
        @Override public View getView(int position,View recycled,ViewGroup parent) {
            LinearLayout line;
            if(recycled==null) {
                line = row();
                pad(line,10,5);
                ImageView icon = new ImageView(HiddenActivity.this);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                line.addView(icon,box(dp(42),dp(42),0));
                CheckBox check = new CheckBox(HiddenActivity.this);
                check.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
                check.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG_LTR);
                check.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
                check.setTextSize(16);
                check.setTextColor(LIGHT);
                check.setMaxLines(2);
                check.setEllipsize(TextUtils.TruncateAt.END);
                check.setMinHeight(dp(52));
                check.setButtonTintList(new ColorStateList(
                        new int[][]{{android.R.attr.state_checked},{}},new int[]{accent,DIM}));
                pad(check,12,3);
                line.addView(check,new LinearLayout.LayoutParams(0,-2,1));
                line.setOnClickListener(v->check.performClick());
                line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            } else line=(LinearLayout)recycled;
            Entry e = getItem(position);
            String name = e.id.getPackageName();
            catalog.icon(e,(ImageView)line.getChildAt(0));
            CheckBox check=(CheckBox)line.getChildAt(1);
            check.setOnCheckedChangeListener(null);
            check.setText(e.label);
            check.setChecked(hidden.contains(name));
            check.setOnCheckedChangeListener((v,checked)->toggle(name,checked));
            return line;
        }
    }
}
