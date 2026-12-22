package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

/** Draft changes stay local until Save. No login, transfer, or network action is triggered here. */
public final class LimitsActivity extends ru.tools.BackActivity {
    static final int INK=0xff0c1019,PANEL=0xff192130,FG=0xfff4f6fe,DIM=0xffb1c1d7,
        MINT=0xff85e9d0,BLUE=0xff9ccaff,PURPLE=0xffc4acff,AMBER=0xffffca8b,FULL=-1,FIT=-2;
    final EnumMap<Limits,Integer> draft=new EnumMap<>(Limits.class);
    private final EnumMap<Limits,Integer> original=new EnumMap<>(Limits.class);
    private final EnumMap<Limits,TextView> values=new EnumMap<>(Limits.class);
    private SharedPreferences prefs;
    private ScrollView body;
    private TextView save;
    private Limits editing;
    private EditText number;

    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private LinearLayout line(boolean vertical){
        LinearLayout group=new LinearLayout(this);
        group.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        if(!vertical)group.setGravity(Gravity.CENTER_VERTICAL);
        return group;
    }
    private void flex(LinearLayout group,View v){group.addView(v,new LinearLayout.LayoutParams(0,FIT,1));}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    private void gap(LinearLayout group,int n){group.addView(new Space(this),dp(n),dp(n));}
    private TextView label(String s,int size,int tint,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(tint);t.setIncludeFontPadding(false);
        t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;
    }
    private void click(View v,Runnable action){
        v.setFocusable(true);v.setOnClickListener(x->action.run());
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(0x3574d9ff),null,shape(Color.WHITE,14)));
    }
    private TextView button(String title,boolean primary,Runnable callback){
        TextView t=label(title,15,primary?INK:MINT,true);
        t.setMinHeight(dp(48));pad(t,12,9);t.setGravity(Gravity.CENTER);
        t.setBackground(shape(primary?MINT:0xff243343,16));click(t,callback);return t;
    }
    private ImageView icon(int resource,int color,int inset){
        ImageView i=new ImageView(this);i.setImageResource(resource);i.setColorFilter(color);pad(i,inset,inset);return i;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        prefs=Limits.store(this);
        for(Limits key:Limits.values()){
            original.put(key,state==null?key.read(prefs):state.getInt("original."+key.key,key.read(prefs)));
            int n=state==null?key.read(prefs):state.getInt(key.key,key.read(prefs));
            draft.put(key,key.valid(n)?n:key.initial);
        }
        LinearLayout root=line(true);root.setBackgroundColor(INK);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        LinearLayout header=line(false);pad(header,12,9);
        ImageView back=icon(R.drawable.bt_back,FG,11);back.setContentDescription("Назад");click(back,this::onBackPressed);
        header.addView(back,dp(48),dp(48));gap(header,5);
        TextView title=label("Лимиты",24,FG,true);title.setTypeface(Typeface.DEFAULT_BOLD);flex(header,title);
        TextView reset=button("Сбросить",false,this::reset);reset.setTag("reset");header.addView(reset);root.addView(header);
        body=new ScrollView(this);body.setVerticalScrollBarEnabled(false);body.setFillViewport(true);
        root.addView(body,new LinearLayout.LayoutParams(FULL,0,1));
        LinearLayout rows=line(true);pad(rows,16,2);body.addView(rows,FULL,FIT);
        group(rows,"Передача",MINT,Limits.DOWN,Limits.UP,Limits.SIZE,Limits.PARALLEL);
        group(rows,"Автозагрузка RSS",BLUE,Limits.RSS_SIZE,Limits.BATCH);
        group(rows,"Телефон и редактор",PURPLE,Limits.SESSION,Limits.TEXT);
        TextView hint=label("Нажмите на строку, чтобы изменить значение. Параметры RSS сами по себе не включают автозагрузку.",13,DIM,false);
        pad(hint,4,14);rows.addView(hint);
        LinearLayout footer=line(true);pad(footer,16,12);
        save=button("Сохранить",true,this::apply);save.setTag("save");
        footer.addView(save,FULL,FIT);root.addView(footer);
        setContentView(root);refresh();
        if(state!=null){
            body.post(()->body.scrollTo(0,state.getInt("scroll")));
            String active=state.getString("active");
            if(active!=null)edit(Limits.valueOf(active),state.getString("input",""));
        }
    }
    private void group(LinearLayout rows,String name,int accent,Limits... fields){
        gap(rows,12);
        LinearLayout group=ru.tools.Fields.section(this);rows.addView(group,FULL,FIT);
        group.addView(ru.tools.Fields.heading(this,name));
        for(Limits key:fields){
            TextView value=ru.tools.Fields.detail(group,key.title,key.value(draft.get(key)));
            value.setTextIsSelectable(false);values.put(key,value);
            View row=(View)value.getParent();row.setMinimumHeight(dp(50));row.setTag(key.key);
            value.setCompoundDrawablesRelativeWithIntrinsicBounds(null,null,getDrawable(R.drawable.bt_next),null);
            value.getCompoundDrawablesRelative()[2].mutate().setTint(ru.tools.Fields.BLUE);
            click(row,()->edit(key,String.valueOf(draft.get(key))));
        }
    }
    private int changes(){
        int n=0;for(Limits k:Limits.values())if(edited(k))n++;return n;
    }
    private void refresh(){
        for(Limits k:Limits.values()){
            TextView v=values.get(k);int n=draft.get(k);
            v.setText(k.value(n));v.setTypeface(Typeface.create("sans-serif-medium",edited(k)?1:0));
        }
        int count=changes();save.setText(count==0?"Готово":"Сохранить изменения  ·  "+count);
    }
    void edit(Limits k,String initial){
        editing=k;
        LinearLayout form=line(true);pad(form,21,14);
        TextView help=label(k.description,15,DIM,false);help.setLineSpacing(dp(2),1);form.addView(help);gap(form,16);
        String range=k.min+" – "+k.max+(k.unit.isEmpty()?"":" "+k.unit);
        ru.tools.Fields.detail(form,"Диапазон",range);gap(form,8);
        EditText input=new EditText(this);number=input;input.setTag("input");input.setContentDescription(k.title);
        input.setSingleLine(true);input.setInputType(InputType.TYPE_CLASS_NUMBER);input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setTextColor(FG);input.setTextSize(22);input.setText(initial);input.setSelectAllOnFocus(true);input.setSaveEnabled(false);
        ru.tools.Fields.label(input,"Значение");form.addView(input,FULL,FIT);
        gap(form,12);
        HorizontalScrollView choices=new HorizontalScrollView(this);LinearLayout presets=line(false);
        choices.addView(presets);form.addView(choices);
        for(int n:k.choices){
            TextView option=button(n==0?k.value(0):String.valueOf(n),false,()->{
                input.setText(String.valueOf(n));input.setError(null);input.selectAll();
            });
            option.setMinWidth(dp(50));option.setBackground(shape(ru.tools.Fields.TINT,10));option.setTextColor(ru.tools.Fields.BLUE);option.setTag("choose-"+n);presets.addView(option);gap(presets,7);
        }
        gap(form,9);
        TextView def=label("По умолчанию   "+k.value(k.initial),14,BLUE,true);def.setMinHeight(dp(48));
        def.setGravity(Gravity.CENTER_VERTICAL);click(def,()->{input.setText(String.valueOf(k.initial));input.setError(null);input.selectAll();});form.addView(def);
        ScrollView view=new ScrollView(this);view.addView(form);
        AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle(k.title).setView(view).setPositiveButton("Применить",null)
            .setNegativeButton("Отмена",null).create();
        dialog.setOnDismissListener(d->{if(number==input){number=null;editing=null;}});
        ru.tools.Platform.resize(dialog.getWindow());
        dialog.show();input.requestFocus();input.selectAll();
        dialog.getButton(-1).setOnClickListener(v->{
            int n=-1;
            try{n=Integer.parseInt(input.getText().toString().trim());}catch(NumberFormatException ignored){}
            if(!k.valid(n)){input.setError("Допустимо "+range);input.requestFocus();return;}
            draft.put(k,n);refresh();dialog.dismiss();
        });
        input.setOnEditorActionListener((t,action,event)->{
            if(action!=EditorInfo.IME_ACTION_DONE)return false;
            dialog.getButton(-1).performClick();return true;
        });
    }
    private void reset(){
        new ru.tools.FieldDialog(this).setTitle("Вернуть исходные значения?").setMessage("Изменятся только лимиты. Подписки, папки и очередь сохранятся. Для подтверждения нажмите «Сохранить изменения».")
            .setPositiveButton("Сбросить",(d,k)->{for(Limits key:Limits.values())draft.put(key,key.initial);refresh();})
            .setNegativeButton("Отмена",null).show();
    }
    private boolean edited(Limits k){return !draft.get(k).equals(original.get(k));}
    // Another window may have saved its own settings since we began editing.
    private int merged(Limits k){return edited(k)?draft.get(k):k.read(prefs);}
    private void apply(){
        if(changes()==0){finish();return;}
        if(merged(Limits.RSS_SIZE)==0&&merged(Limits.SIZE)==0
                &&(Limits.RSS_SIZE.read(prefs)>0||Limits.SIZE.read(prefs)>0)){
            new ru.tools.FieldDialog(this).setTitle("Снять оба ограничения размера?")
                .setMessage("При включённой автозагрузке RSS большие файлы могут израсходовать трафик и свободное место.")
                .setPositiveButton("Сохранить",(d,i)->persist()).setNegativeButton("Вернуться",null).show();
        }else persist();
    }
    private void persist(){
        if(edited(Limits.PARALLEL)||edited(Limits.DOWN)||edited(Limits.UP)||edited(Limits.SIZE)||edited(Limits.RSS_SIZE)){
            String preview=ru.torrent.QueueForecast.preview(this,merged(Limits.PARALLEL),merged(Limits.SIZE),
                merged(Limits.RSS_SIZE),merged(Limits.DOWN),merged(Limits.UP));
            if(!preview.isEmpty()){
                new ru.tools.FieldDialog(this).setTitle("Как изменится очередь").setMessage(preview)
                    .setPositiveButton("Сохранить",(d,i)->commitChanges())
                    .setNegativeButton("Вернуться",null).show();
                return;
            }
        }
        commitChanges();
    }
    private void commitChanges(){
        SharedPreferences.Editor writer=prefs.edit();
        for(Limits key:Limits.values())if(edited(key))writer.putInt(key.key,draft.get(key));
        writer.apply();setResult(RESULT_OK);
        Toast.makeText(this,"Лимиты сохранены",Toast.LENGTH_SHORT).show();finish();
    }
    @Override public void navigateBack(){
        if(changes()==0){finish();return;}
        new ru.tools.FieldDialog(this).setTitle("Сохранить изменения?").setPositiveButton("Сохранить",(d,k)->apply())
            .setNegativeButton("Не сохранять",(d,k)->finish()).setNeutralButton("Отмена",null).show();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        for(Limits k:Limits.values()){out.putInt(k.key,draft.get(k));out.putInt("original."+k.key,original.get(k));}
        out.putInt("scroll",body.getScrollY());
        if(editing!=null&&number!=null){out.putString("active",editing.name());out.putString("input",number.getText().toString());}
    }
}
