package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import ru.tools.FieldDialog;
import ru.tools.ChoiceList;
import ru.tools.StudioUI;

public final class Dashboard extends ru.tools.BackActivity {
    private static final int WRAP=-2, FULL=-1;
    private int BG,CARD,MINT,WHITE,MUTED;
    private OnePalette colors;
    private HomeTiles tiles;
    private TileEditor editor;
    private LinearLayout searchBox,tabsBar,editBar;
    private final TextView[] filters=new TextView[3];
    private TextView compactFilter;
    private final List<Section> visible=new ArrayList<>();
    private LinearLayout grid;
    private ScrollView body;
    private EditText search;
    private ImageView clear;
    private int mode,columns;
    private String returnTile;
    private boolean editing;
    private String palette;
    static List<Section> order(String key){
        LinkedHashSet<Section> list=new LinkedHashSet<>();
        for(String v:key.split(","))try{list.add(Section.valueOf(v));}catch(IllegalArgumentException ignored){}
        list.addAll(Arrays.asList(Section.values()));return new ArrayList<>(list);
    }
    private void editing(boolean enabled){
        if(enabled&&blocked())return;
        editing=enabled;
        if(enabled){
            mode=0;
            search.clearFocus();
            getSystemService(android.view.inputmethod.InputMethodManager.class)
                .hideSoftInputFromWindow(search.getWindowToken(),0);
            if(search.length()>0)search.setText("");
            body.scrollTo(0,0);
        }
        render();
    }
    @Override public void navigateBack(){
        if(editing)editing(false);else super.navigateBack();
    }
    private boolean blocked(){
        if(!LayoutProfiles.locked(prefs))return false;
        Toast.makeText(this,"Раскладка заблокирована. Нажмите «Атлас One» вверху.",Toast.LENGTH_LONG).show();return true;
    }
    private void shortcuts(){
        boolean lock=LayoutProfiles.locked(prefs);
        new FieldDialog(this).setTitle("Рабочий стол • "+LayoutProfiles.NAMES[prefs.getInt("layout.active",0)])
            .setItems(new String[]{"Сменить профиль",lock?"Разблокировать раскладку":"Заблокировать раскладку","Отменить изменение плиток","Избранное","Оформление и сетка","Сравнить два APK","Повторить изменение плиток"},(d,i)->{
                if(i==6&&!blocked()){
                    if(LayoutProfiles.restore(prefs,-2))render();
                    else Toast.makeText(this,"Нет изменений для повтора",Toast.LENGTH_SHORT).show();
                }
                if(i==0&&!blocked()){
                    int current=prefs.getInt("layout.active",0);
                    new FieldDialog(this).setTitle("Профиль рабочего стола").setAdapter(new ChoiceList(LayoutProfiles.NAMES).selected(current),(x,k)->{
                        if(k!=current&&LayoutProfiles.restore(prefs,k)){editing=false;recreate();}
                    }).show();
                }
                if(i==1){prefs.edit().putBoolean("layout.lock",!lock).apply();editing(false);}
                if(i==2&&!blocked()){
                    if(LayoutProfiles.restore(prefs,-1))render();
                    else Toast.makeText(this,"Нет изменений для отмены",Toast.LENGTH_SHORT).show();
                }
                if(i==3){
                    List<Section> list=new ArrayList<>();
                    for(Section s:Section.values())if(!prefs.getBoolean("hide."+s.name(),false))list.add(s);
                    boolean[] selected=new boolean[list.size()];
                    for(int j=0;j<list.size();j++)selected[j]=pinned(list.get(j));
                    new FieldDialog(this).setTitle("Избранное").setMultiChoiceItems(list.stream().map(s->s.label).toArray(String[]::new),selected,(x,j,on)->selected[j]=on)
                        .setPositiveButton("Применить",(x,j)->{
                            SharedPreferences.Editor e=prefs.edit();
                            for(int k=0;k<selected.length;k++)e.putBoolean("pin."+list.get(k).name(),selected[k]);
                            e.apply();render();
                        }).setNegativeButton("Отмена",null).show();
                }
                if(i==4)settings();
                if(i==5){
                    if(prefs.getBoolean("hide.PACKAGE",false))Toast.makeText(this,"Включите раздел «Пакет»",Toast.LENGTH_SHORT).show();
                    else startActivity(new Intent(this,ru.paket.Main.class).putExtra("pair",true));
                }
            }).show();
    }
    private void preview(String theme,int font,int accent){
        OnePalette p=new OnePalette(this,theme,accent);
        LinearLayout sample=row(true);sample.setPadding(dp(14),dp(15),dp(14),dp(15));
        sample.setBackgroundColor(p.window);
        for(String label:new String[]{"Атлас","Найти функцию","Мои сценарии  ▾"}){
            TextView t=text(label,16,p.ink);t.setPadding(dp(14),dp(14),dp(14),dp(14));
            t.setTypeface(Typeface.create(new String[]{"sans-serif","serif","sans-serif-condensed","monospace"}[font],0));
            t.setBackground(Design.tile(this,p,p.accent));sample.addView(t,FULL,WRAP);gap(sample,8);
        }
        new FieldDialog(this).setTitle("Предпросмотр • "+theme).setView(sample).setPositiveButton("Применить",(d,n)->{
            prefs.edit().putString("theme",theme).putInt("font",font).putInt("accent",accent).apply();recreate();
        }).setNegativeButton("Отмена",null).show();
    }
    private void settings(){
        String[] modes={"Светлая","Тёмная","AMOLED","Системная"};
        ru.tools.ChoiceList menu=new ru.tools.ChoiceList(new String[]{
                palette,editing?"Закончить":"Порядок, папки и цвет","Открыть рядом","Восстановить","Выбрать раздел","Показать разделы","Акцент панели","Гарнитура","Переходы","Число столбцов"})
                .captions("Тема","Плитки","Второе окно","Порядок","Действие","Видимость","Цвет","Шрифт","Анимация","Сетка")
                .heading(4,"Виджет быстрого запуска").heading(5,"Персонализация");
        new ru.tools.FieldDialog(this).setTitle("Главный экран").setAdapter(menu,(d,n)->{
            if(n==0)new ru.tools.FieldDialog(this).setTitle("Тема панели").setAdapter(
                new ru.tools.ChoiceList(new String[]{"Светлая","Тёмная","AMOLED","Как в системе"})
                    .selected(java.util.Arrays.asList(modes).indexOf(palette)),(x,j)->{
                preview(modes[j],prefs.getInt("font",0),prefs.getInt("accent",0));
            }).show();
            if(n==1)editing(!editing);
            if(n==2){
                if(!isInMultiWindowMode()){Toast.makeText(this,"Включите разделение экрана в меню недавних приложений, затем выберите раздел",Toast.LENGTH_LONG).show();return;}
                Section[] a=Section.values();String[] names=new String[a.length];for(int i=0;i<a.length;i++)names[i]=a[i].label;
                new ru.tools.FieldDialog(this).setTitle("В соседнее окно").setItems(names,(x,j)->{
                    if(a[j]==Section.ROAD&&!ru.drive.DriveActivity.available(this))return;
                    startActivity(new Intent(this,a[j].screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
                }).show();
            }
            if(n==3&&!blocked()){LayoutProfiles.before(prefs).remove("order").apply();editing=false;render();}
            if(n==4)TileWidget.pick(this);
            if(n==5&&!blocked())modules();
            if(n==7)style("font","Шрифт",new String[]{"Системный","С засечками","Компактный","Моноширинный"});
            if(n==8)style("motion","Анимация переходов",new String[]{"Обычное","Выключить","Медленное"});
            if(n==9)style("columns","Столбцы • с учётом ширины",new String[]{"Автоматически","1","2","3","4","5","6"});
            if(n==6)new FieldDialog(this).setTitle("Акцент панели")
                .setAdapter(new ChoiceList(OnePalette.ACCENTS).colors(new int[]{0xff32b79b,0xff4b8af5,0xffa58afa,0xffffb55c})
                    .selected(prefs.getInt("accent",0)),(dlg,pos)->{
                    preview(palette,prefs.getInt("font",0),pos);
                }).show();
        }).show();
    }
    private void style(String key,String label,String[] choices){
        new ru.tools.FieldDialog(this).setTitle(label).setAdapter(
            new ru.tools.ChoiceList(choices).selected(prefs.getInt(key,0)),
            (d,k)->{if(key.equals("font"))preview(palette,k,prefs.getInt("accent",0));else{prefs.edit().putInt(key,k).apply();recreate();}}).show();
    }
    private void modules(){
        Section[] all=Section.values();
        String[] names=new String[all.length];boolean[] chosen=new boolean[all.length];
        for(int i=0;i<all.length;i++){
            names[i]=all[i].label;chosen[i]=!prefs.getBoolean("hide."+all[i].name(),false);
        }
        new ru.tools.FieldDialog(this).setTitle("Разделы на главном экране")
            .setMultiChoiceItems(names,chosen,(d,i,on)->chosen[i]=on)
            .setPositiveButton("Применить",(d,v)->{
                if(!anyVisible(chosen)){
                    Toast.makeText(this,"Оставьте хотя бы один раздел",Toast.LENGTH_SHORT).show();return;
                }
                SharedPreferences.Editor e=LayoutProfiles.before(prefs);
                for(int i=0;i<all.length;i++)e.putBoolean("hide."+all[i].name(),!chosen[i]);
                e.apply();render();
            }).setNegativeButton("Отмена",null).show();
    }
    static boolean anyVisible(boolean[] choices){
        for(boolean v:choices)if(v)return true;
        return false;
    }
    private SharedPreferences prefs;
    private int dp(float v){return Math.round(getResources().getDisplayMetrics().density*v);}
    private LinearLayout row(boolean vertical) {
        LinearLayout l=new LinearLayout(this);
        l.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }
    private TextView text(CharSequence value,int size,int color) {
        TextView v=new TextView(this);
        v.setText(value);v.setTextSize(size);v.setTextColor(color);
        v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        return v;
    }
    private GradientDrawable box(int color,float radius) {
        GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(radius));return b;
    }
    private void touch(View v,int color,float radius) {
        StateListDrawable d=new StateListDrawable();
        GradientDrawable focus=box(color,radius);focus.setStroke(dp(2),MINT);
        d.addState(new int[]{android.R.attr.state_focused},focus);
        GradientDrawable surface=box(color,radius);
        if(color==CARD)surface.setStroke(Math.max(1,dp(.7f)),colors.edge);
        d.addState(new int[]{},surface);
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000|(0xffffff&MINT)),d,box(WHITE,radius)));
        v.setFocusable(true);
    }
    private ImageView image(int resource,int tint,int pad) {
        ImageView v=new ImageView(this);v.setImageResource(resource);
        if(tint!=0)v.setColorFilter(tint);
        int d=dp(pad);v.setPadding(d,d,d,d);v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return v;
    }
    private void action(ImageView v,String description,Runnable r) {
        v.setContentDescription(description);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setOnClickListener(x->r.run());touch(v,0,22);
    }
    private void gap(LinearLayout parent,int size){parent.addView(new Space(this),dp(size),dp(size));}
    private LinearLayout.LayoutParams grow(){return new LinearLayout.LayoutParams(0,WRAP,1);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(state!=null)returnTile=state.getString("focus.tile");
        if(getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)){
            ru.drive.DriveActivity.launch(this);finish();return;
        }
        prefs=getSharedPreferences(OnePalette.PREFS,MODE_PRIVATE);
        palette=prefs.getString("theme","Тёмная");
        colors=new OnePalette(this);colors.apply(this);
        BG=colors.window;CARD=colors.card;MINT=colors.accent;WHITE=colors.ink;MUTED=colors.muted;
        tiles=new HomeTiles(prefs);editor=new TileEditor(this,tiles,this::render);
        if(state!=null){mode=state.getInt("mode");editing=!LayoutProfiles.locked(prefs)&&state.getBoolean("editing");}
        int width=getResources().getConfiguration().screenWidthDp;
        float scale=getResources().getConfiguration().fontScale;
        int inset=width>=600?28:16;
        columns=Math.max(1,Math.min(6,(int)((width-2*inset+10)/(104*Math.max(1,scale)))));
        if(width>=360&&scale<=1.05f)columns=Math.max(3,columns);
        int requested=prefs.getInt("columns",0);
        if(requested>0)columns=Math.min(columns,requested);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(bounds.left,bounds.top,
                bounds.right,bounds.bottom);return i;
        });
        body=new ScrollView(this);body.setFillViewport(true);body.setVerticalScrollBarEnabled(false);
        root.addView(body,new FrameLayout.LayoutParams(Math.min(dp(900),getResources().getDisplayMetrics().widthPixels),FULL,Gravity.CENTER_HORIZONTAL));
        LinearLayout content=row(true);content.setGravity(Gravity.TOP);content.setFocusableInTouchMode(true);
        content.setPadding(dp(inset),dp(13),dp(inset),dp(20));
        body.addView(content,FULL,WRAP);
        LinearLayout header=row(false);
        if(width/scale>=245){header.addView(image(R.drawable.one,0,0),dp(40),dp(40));gap(header,12);}
        SpannableString brand=new SpannableString("Атлас One");
        brand.setSpan(new ForegroundColorSpan(MINT),6,9,0);
        TextView title=text(brand,width/scale<330?21:26,WHITE);title.setTypeface(Typeface.DEFAULT_BOLD);
        title.append(" ▾");title.setGravity(Gravity.CENTER_VERTICAL);
        if(width/scale<215)title.setTextSize(17);
        title.setContentDescription("Атлас One • меню профилей и избранного");
        title.setMinHeight(dp(48));title.setOnClickListener(v->shortcuts());touch(title,BG,14);
        header.addView(title,grow());
        ImageView hub=image(R.drawable.one_controls,MINT,11);
        action(hub,"Инструменты и оформление",()->{if(editing){editing=false;render();}else startActivity(new Intent(this,Hub.class));});
        touch(hub,CARD,17);header.addView(hub,dp(48),dp(48));gap(header,6);
        ImageView info=image(R.drawable.one_info,MUTED,12);
        action(info,"Справка и диагностика",this::tools);touch(info,CARD,17);header.addView(info,dp(48),dp(48));
        content.addView(header,FULL,WRAP);gap(content,18);

        LinearLayout field=searchBox=row(false);
        field.addView(image(R.drawable.one_search,MUTED,12),dp(48),dp(48));
        search=new EditText(this);search.setBackground(null);search.setHint("Найти функцию");search.setHintTextColor(MUTED);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);search.setOnEditorActionListener((v,id,e)->{if(id!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH)return false;getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);grid.requestFocus(View.FOCUS_DOWN);return true;});
        search.setTextSize(16);search.setTextColor(WHITE);search.setSingleLine(true);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);search.setMinHeight(dp(52));search.setPadding(0,0,0,0);
        field.addView(search,grow());
        clear=image(R.drawable.one_clear,MUTED,12);action(clear,"Очистить поиск",()->search.setText(""));
        field.addView(clear,dp(48),dp(48));ru.tools.Fields.searchBar(field,search);content.addView(field,FULL,WRAP);gap(content,12);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout choices=row(false);
        String[] tabs={"Все "+Section.values().length,"Избранное","Недавние"};
        for(int i=0;i<tabs.length;i++){
            final int index=i;
            TextView t=text(tabs[i],14,MUTED);filters[i]=t;t.setGravity(Gravity.CENTER);
            int pad=width/scale<370?6:12;
            if(width/scale<275)t.setTextSize(12);
            t.setPadding(dp(pad),dp(8),dp(pad),dp(8));t.setMinHeight(dp(48));
            t.setOnClickListener(v->{mode=index;render();});
            if(i>0)gap(choices,4);choices.addView(t,WRAP,WRAP);
        }
        strip.addView(choices);strip.setBackground(Design.panel(this,CARD,colors.edge,18));
        tabsBar=row(false);
        float needed=dp(64);
        for(TextView tab:filters)needed+=tab.getPaint().measureText(tab.getText().toString())+tab.getPaddingStart()+tab.getPaddingEnd();
        if(needed>dp(width-inset*2)&&(scale>1.05f||width<320)){
            compactFilter=text(tabs[mode],16,WHITE);
            compactFilter.setTag("compact-filter");
            compactFilter.setPaddingRelative(dp(16),dp(9),dp(14),dp(9));compactFilter.setMinHeight(dp(48));
            compactFilter.setGravity(Gravity.CENTER_VERTICAL);touch(compactFilter,CARD,16);
            compactFilter.setCompoundDrawablesRelative(null,null,Design.glyph(this,R.drawable.drop_down,MINT,22),null);
            compactFilter.setOnClickListener(v->new FieldDialog(this).setTitle("Разделы")
                .setAdapter(new ChoiceList(tabs).selected(mode),(d,n)->{mode=n;render();}).show());
            tabsBar.addView(compactFilter,grow());
        }else tabsBar.addView(strip,grow());
        gap(tabsBar,8);
        ImageView pencil=image(R.drawable.atlas_edit,MINT,12);
        pencil.setTag("edit-home");
        action(pencil,"Изменить плитки, папки и цвета",()->editing(true));
        touch(pencil,CARD,16);tabsBar.addView(pencil,dp(48),dp(48));
        content.addView(tabsBar,FULL,WRAP);
        editBar=row(scale>1.6f);
        TextView add=text("Новая папка",15,MINT);
        add.setGravity(Gravity.CENTER);add.setMinHeight(dp(50));touch(add,CARD,17);
        Drawable folder=getDrawable(R.drawable.atlas_folder_add).mutate();folder.setTint(MINT);
        add.setCompoundDrawablesRelativeWithIntrinsicBounds(folder,null,null,null);
        add.setCompoundDrawablePadding(dp(6));add.setPadding(dp(12),dp(6),dp(12),dp(6));
        add.setOnClickListener(v->editor.folder("",null));
        if(scale>1.6f)editBar.addView(add,FULL,WRAP);else editBar.addView(add,grow());gap(editBar,10);
        TextView done=text("Готово",15,BG);touch(done,MINT,17);
        done.setGravity(Gravity.CENTER);done.setMinHeight(dp(50));
        done.setPadding(dp(18),dp(6),dp(18),dp(6));done.setOnClickListener(v->editing(false));
        editBar.addView(done,scale>1.6f?FULL:WRAP,WRAP);content.addView(editBar,FULL,WRAP);
        gap(content,14);
        grid=row(true);content.addView(grid,FULL,WRAP);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){render();}
        });
        search.setOnEditorActionListener((v,action,event)->{
            if(action==EditorInfo.IME_ACTION_SEARCH&&visible.size()==1){open(visible.get(0));return true;}
            return false;
        });
        setContentView(root);
        if(state!=null)search.setText(state.getString("query",""));
        render();content.requestFocus();
        if(getIntent().getBooleanExtra("customize",false)){getIntent().removeExtra("customize");settings();}
        if(state!=null)body.post(()->body.scrollTo(0,state.getInt("scroll")));
    }
    @Override protected void onSaveInstanceState(Bundle b){
        super.onSaveInstanceState(b);
        b.putString("focus.tile",returnTile);if(search!=null){b.putString("query",search.getText().toString());b.putInt("mode",mode);b.putBoolean("editing",editing);b.putInt("scroll",body.getScrollY());}
    }
    protected void onNewIntent(Intent i){super.onNewIntent(i);if(i.getBooleanExtra("customize",false))settings();}
    private static final int IMPORT_PANEL=7531;
    private void tools(){
        new ru.tools.FieldDialog(this).setTitle("Атлас One").setItems(new String[]{
            "О приложении","Перенести настройки панели","NFC и оплата","Сеть и инструменты","Wi-Fi и сети","Настроить главный экран","Все инструменты"
        },(d,which)->{
            switch(which){
                case 0:about();break;
                case 1:
                    try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),IMPORT_PANEL);}
                    catch(ActivityNotFoundException e){Toast.makeText(this,"Нет средства выбора файла",Toast.LENGTH_LONG).show();}
                    break;
                case 2:new Diagnostics(this).nfc();break;
                case 3:new Diagnostics(this).dependencies();break;
                case 4:open(Section.WIFI);break;
                case 5:settings();break;
                case 6:startActivity(new Intent(this,Hub.class));break;
            }
        }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==IMPORT_PANEL&&result==RESULT_OK&&data!=null&&data.getData()!=null
                &&"content".equals(data.getData().getScheme()))
            ru.tools.PanelBackup.restore(this,data.getData());
    }
    private void about(){
        LinearLayout body=ru.tools.Fields.body(this);
        ru.tools.Fields.detail(body,"Приложение","Атлас One");
        try{
            ru.tools.Fields.detail(body,"Версия",getPackageManager().getPackageInfo(getPackageName(),0).versionName);
        }catch(android.content.pm.PackageManager.NameNotFoundException unavailable){
            ru.tools.Fields.detail(body,"Версия","Нет данных");
        }
        ru.tools.Fields.detail(body,"Разделы",String.valueOf(Section.values().length));
        ru.tools.Fields.detail(body,"Пакет",getPackageName());
        body.addView(ru.tools.Fields.heading(this,"Устройство"));
        ru.tools.Fields.detail(body,"Система","Android "+android.os.Build.VERSION.RELEASE);
        ru.tools.Fields.detail(body,"Уровень API",String.valueOf(android.os.Build.VERSION.SDK_INT));
        body.addView(ru.tools.Fields.heading(this,"Настройки и данные"));
        body.addView(ru.tools.Fields.note(this,"Удерживайте плитку, чтобы добавить её в избранное или убрать оттуда. Разрешения Android общие для всех разделов. Выдавайте только нужные."));
        body.addView(ru.tools.Fields.note(this,"Из JSON-копии можно перенести настройки общей панели. Файлы и пароли остаются в прежних приложениях. Для плейлистов и телепрограммы используйте HTTPS."));
        body.addView(ru.tools.Fields.note(this,"Lumen показывает шуточную анимацию без камеры. В автомобиле настраивайте воспроизведение на стоянке."));
        new ru.tools.FieldDialog(this).setTitle("Подробная информация").setView(body)
            .setPositiveButton("Понятно",null).setNeutralButton("Очистить недавние",(d,n)->{
                prefs.edit().remove("recent").apply();render();
            }).show();
    }
    private List<String> recent(){
        List<String> ids=new ArrayList<>(Arrays.asList(prefs.getString("recent","").split(",")));
        ids.remove("");return ids;
    }
    private boolean pinned(Section s){return prefs.getBoolean("pin."+s.name(),false);}
    private void open(Section s){
        if(!getWindow().getDecorView().isInTouchMode())returnTile=s.name();
        if(s==Section.ROAD){
            if(!ru.drive.DriveActivity.available(this)){
                Toast.makeText(this,"Для профиля с PIN в «Волне» автомобильный режим закрыт",Toast.LENGTH_LONG).show();return;
            }
        }
        try{
            startActivity(new Intent(this,s.screen));
            List<String> history=recent();history.remove(s.name());history.add(0,s.name());
            prefs.edit().putString("recent",TextUtils.join(",",history)).apply();
        }catch(ActivityNotFoundException e){Toast.makeText(this,"Раздел недоступен",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onResume(){
        super.onResume();
        if(grid==null)return;
        OnePalette fresh=new OnePalette(this);
        if(!palette.equals(prefs.getString("theme","Тёмная"))||fresh.accent!=colors.accent
                ||fresh.window!=colors.window){recreate();return;}
        render();
        if(returnTile!=null){
            View v=grid.findViewWithTag(returnTile);returnTile=null;
            if(v!=null)v.post(v::requestFocus);
        }
    }
    private void openFolder(HomeTiles.Item item){
        new FieldDialog(this).setTitle(item.folder)
            .setAdapter(editor.members(item),(d,i)->open(item.members.get(i)))
            .setNeutralButton("Избранное",(d,i)->{
                String[] names=new String[item.members.size()];
                boolean[] chosen=new boolean[names.length];
                for(int j=0;j<names.length;j++){
                    Section s=item.members.get(j);names[j]=s.label;chosen[j]=pinned(s);
                }
                new FieldDialog(this).setTitle("Избранное • "+item.folder)
                    .setMultiChoiceItems(names,chosen,(dlg,n,on)->chosen[n]=on)
                    .setPositiveButton("Применить",(dlg,n)->{
                        SharedPreferences.Editor edit=prefs.edit();
                        for(int j=0;j<chosen.length;j++)edit.putBoolean("pin."+item.members.get(j).name(),chosen[j]);
                        edit.apply();render();
                    }).setNegativeButton("Отмена",null).show();
            }).show();
    }
    private void drag(View card,HomeTiles.Item item) {
        card.setOnDragListener((v,e)->{
            if(!(e.getLocalState() instanceof HomeTiles.Item))return false;
            HomeTiles.Item from=(HomeTiles.Item)e.getLocalState();
            switch(e.getAction()){
                case DragEvent.ACTION_DRAG_ENTERED:
                    GradientDrawable mark=box(0x22000000|(MINT&0xffffff),20);
                    mark.setStroke(dp(2),MINT);v.setForeground(mark);
                    break;
                case DragEvent.ACTION_DRAG_EXITED:
                case DragEvent.ACTION_DRAG_ENDED:
                    v.setForeground(null);
                    break;
                case DragEvent.ACTION_DROP:
                    if(!from.grouped()&&item.grouped())editor.folder(item.folder,from.first());
                    else {tiles.move(from,item);grid.post(this::render);}
                    break;
            }
            return true;
        });
    }
    private View tile(HomeTiles.Item item,boolean wide,List<HomeTiles.Item> positions) {
        Section s=item.first();
        boolean group=item.grouped(),star=item.members.stream().anyMatch(this::pinned);
        int custom=group?0:tiles.color(s);
        int surface=custom==0?CARD:custom;
        int ink=custom==0?WHITE:OnePalette.foreground(surface);
        int tint=custom==0?(group?MINT:s.tint):ink;
        int badge=Design.mix(surface,tint,colors.light?.25f:.14f);
        FrameLayout card=new FrameLayout(this);card.setTag(item.tag());card.setMinimumHeight(dp(wide?74:105));
        if(custom==0){card.setBackground(Design.tile(this,colors,tint));card.setFocusable(true);}else touch(card,surface,20);
        card.setContentDescription((group?"Папка «"+item.folder+"», разделов "+item.members.size():s.label)
            +(star?", в избранном":"")+(editing?", изменить":""));
        card.setOnClickListener(v->{
            if(editing)editor.options(item,positions);
            else if(group)openFolder(item);
            else open(s);
        });
        card.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View view,android.view.accessibility.AccessibilityNodeInfo node){
                super.onInitializeAccessibilityNodeInfo(view,node);
                node.setClassName(android.widget.Button.class.getName());
                node.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(16,editing?"Изменить":"Открыть"));
                if(!editing&&!group)node.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(32,star?"Убрать из избранного":"Добавить в избранное"));
            }
        });
        if(editing)drag(card,item);
        card.setOnLongClickListener(v->{
            if(editing)return v.startDragAndDrop(ClipData.newPlainText("section",s.name()),new View.DragShadowBuilder(v),item,0);
            if(group){if(blocked())return true;editor.options(item,positions);return true;}
            prefs.edit().putBoolean("pin."+s.name(),!star).apply();
            Toast.makeText(this,star?"Убрано из избранного":"Добавлено в избранное",Toast.LENGTH_SHORT).show();
            render();return true;
        });
        LinearLayout inner=row(!wide);inner.setGravity(Gravity.CENTER);
        inner.setPadding(dp(5),dp(14),dp(5),dp(13));
        inner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ImageView icon=image(group?R.drawable.atlas_folder:s.icon,Design.readable(tint,badge),10);
        icon.setBackground(Design.panel(this,badge,0,17));
        inner.addView(icon,dp(48),dp(48));gap(inner,9);
        TextView name=text(item.label(),14,ink);name.setGravity(Gravity.CENTER);
        inner.addView(name,wide?WRAP:FULL,WRAP);card.addView(inner,new FrameLayout.LayoutParams(FULL,WRAP,Gravity.CENTER));
        if(group){
            TextView count=text(String.valueOf(item.members.size()),12,MINT);count.setGravity(Gravity.CENTER);
            card.addView(count,new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.START|Gravity.TOP));
        }
        if(star||editing)card.addView(image(editing?R.drawable.atlas_grip:R.drawable.one_star,custom==0?MINT:ink,5),
            new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.END|Gravity.TOP));
        return card;
    }
    private void render(){
        String query=search.getText().toString();
        clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);
        searchBox.setVisibility(editing?View.GONE:View.VISIBLE);
        tabsBar.setVisibility(editing?View.GONE:View.VISIBLE);
        editBar.setVisibility(editing?View.VISIBLE:View.GONE);
        for(int i=0;i<filters.length;i++){
            TextView t=filters[i];boolean selected=i==mode;
            t.setSelected(selected);t.setTextColor(selected?BG:MUTED);
            touch(t,selected?MINT:0,17);
        }
        if(compactFilter!=null)compactFilter.setText(filters[mode].getText());
        List<String> history=recent();
        visible.clear();
        for(Section s:tiles.order()){
            if(prefs.getBoolean("hide."+s.name(),false))continue;
            if(mode==1&&!pinned(s)||mode==2&&!history.contains(s.name()))continue;
            if(!s.matches(query)&&!Section.normalize(tiles.folder(s)).contains(Section.normalize(query)))continue;
            visible.add(s);
        }
        if(mode==2)visible.sort(Comparator.comparingInt(s->history.indexOf(s.name())));
        List<HomeTiles.Item> positions=tiles.items(visible,mode==0&&query.trim().isEmpty());
        grid.removeAllViews();
        if(editing){
            TextView tip=text("Нажмите на плитку, чтобы изменить цвет или папку. Для перемещения удерживайте и перетащите.",14,MUTED);
            tip.setPadding(dp(3),0,dp(3),dp(14));grid.addView(tip,FULL,WRAP);
        }
        if(grid.isLaidOut()&&query.isEmpty())StudioUI.reveal(grid);
        boolean foundAction=false;
        if(mode==0&&!editing&&!query.trim().isEmpty()){
            for(QuickAction action:QuickAction.values()){
                if(!action.matches(query)||action.owner()!=null&&prefs.getBoolean("hide."+action.owner().name(),false))continue;
                foundAction=true;
                TextView link=text("↗  "+action.title,16,MINT);
                touch(link,CARD,16);link.setMinHeight(dp(54));link.setGravity(Gravity.CENTER_VERTICAL);
                link.setPadding(dp(16),dp(8),dp(12),dp(8));link.setFocusable(true);
                link.setOnClickListener(v->startActivity(new Intent(this,Hub.class).putExtra("action",action.name())));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(8);grid.addView(link,lp);
            }
        }
        int font=prefs.getInt("font",0);
        if(font>0&&font<4)grid.post(()->ru.tools.Guard.font(grid,new String[]{"sans-serif","serif","sans-serif-condensed","monospace"}[font]));
        if(visible.isEmpty()&&!foundAction){
            String message=!query.trim().isEmpty()?"В этой вкладке ничего не найдено":mode==1?
                "Удерживайте плитку в разделе «Все», чтобы добавить её сюда":"Здесь появятся открытые разделы";
            TextView empty=text(message,16,MUTED);empty.setGravity(Gravity.CENTER);
            empty.setBackground(Design.banner(this,colors,MINT));
            empty.setCompoundDrawablesRelative(null,Design.glyph(this,!query.trim().isEmpty()?R.drawable.one_search:mode==1?R.drawable.one_star:R.drawable.bt_clock,MINT,32),null,null);
            empty.setCompoundDrawablePadding(dp(15));empty.setPadding(dp(22),dp(34),dp(22),dp(36));grid.addView(empty,FULL,WRAP);
            TextView reset=text(query.trim().isEmpty()?"Все разделы":"Сбросить поиск",15,MINT);
            reset.setGravity(Gravity.CENTER);reset.setMinHeight(dp(52));touch(reset,CARD,16);
            reset.setOnClickListener(v->{mode=0;search.setText("");});gap(grid,12);grid.addView(reset,FULL,WRAP);return;
        }
        for(int n=0;n<positions.size();n+=columns){
            LinearLayout line=row(false);
            if(n>0)gap(grid,10);
            grid.addView(line,FULL,WRAP);
            if(columns>1&&n+1==positions.size()){
                line.addView(tile(positions.get(n),true,positions),FULL,WRAP);continue;
            }
            for(int k=0;k<columns;k++){
                if(n+k>=positions.size())break;
                if(k>0)gap(line,10);
                line.addView(tile(positions.get(n+k),false,positions),grow());
            }
        }
        if(!editing&&mode==0&&query.isEmpty()&&prefs.getAll().keySet().stream().noneMatch(k->k.startsWith("pin.")&&prefs.getBoolean(k,false))){
            gap(grid,17);
            TextView note=text("Удерживайте плитку, чтобы добавить в избранное",12,MUTED);
            note.setGravity(Gravity.CENTER);grid.addView(note,FULL,WRAP);
        }
    }
}
