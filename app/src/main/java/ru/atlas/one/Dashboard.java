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

public final class Dashboard extends Activity {
    private int BG=0xff0c1019, CARD=0xff191f2c, MINT=0xff85e9d0,
        WHITE=0xfff3f6fc, MUTED=0xffa6b2c7, WRAP=-2, FULL=-1;
    private final TextView[] filters=new TextView[3];
    private final List<Section> visible=new ArrayList<>();
    private LinearLayout grid;
    private ScrollView body;
    private EditText search;
    private ImageView clear;
    private int mode,columns;
    private boolean editing;
    private String palette;
    static List<Section> order(String key){
        LinkedHashSet<Section> list=new LinkedHashSet<>();
        for(String v:key.split(","))try{list.add(Section.valueOf(v));}catch(IllegalArgumentException ignored){}
        list.addAll(Arrays.asList(Section.values()));return new ArrayList<>(list);
    }
    private void move(Section s){
        List<Section> all=order(prefs.getString("order",""));
        String[] labels=new String[all.size()];for(int i=0;i<labels.length;i++)labels[i]=(i+1)+" · "+all.get(i).label;
        new ru.tools.FieldDialog(this).setTitle("Переместить • "+s.label).setItems(labels,(d,k)->{
            all.remove(s);all.add(k,s);prefs.edit().putString("order",TextUtils.join(",",all)).apply();render();
        }).show();
    }
    private void settings(){
        String[] modes={"Светлая","Тёмная","AMOLED","Системная"};
        ru.tools.ChoiceList menu=new ru.tools.ChoiceList(new String[]{
                palette,editing?"Завершить перемещение":"Переместить плитки","Открыть рядом","Восстановить","Выбрать раздел","Показать разделы","Акцент панели","Гарнитура","Переходы","Число столбцов"})
                .captions("Тема","Плитки","Второе окно","Порядок","Действие","Видимость","Цвет","Шрифт","Анимация","Сетка")
                .heading(4,"Виджет быстрого запуска").heading(5,"Персонализация");
        new ru.tools.FieldDialog(this).setTitle("Главный экран").setAdapter(menu,(d,n)->{
            if(n==0)new ru.tools.FieldDialog(this).setTitle("Тема панели").setAdapter(
                new ru.tools.ChoiceList(new String[]{"Светлая","Тёмная","AMOLED","Как в системе"})
                    .selected(java.util.Arrays.asList(modes).indexOf(palette)),(x,j)->{
                prefs.edit().putString("theme",modes[j]).apply();recreate();
            }).show();
            if(n==1){editing=!editing;mode=0;search.setText("");render();}
            if(n==2){
                if(!isInMultiWindowMode()){Toast.makeText(this,"Включите разделение экрана в меню недавних приложений, затем выберите раздел",Toast.LENGTH_LONG).show();return;}
                Section[] a=Section.values();String[] names=new String[a.length];for(int i=0;i<a.length;i++)names[i]=a[i].label;
                new ru.tools.FieldDialog(this).setTitle("В соседнее окно").setItems(names,(x,j)->{
                    if(a[j]==Section.ROAD&&!ru.drive.DriveActivity.available(this))return;
                    startActivity(new Intent(this,a[j].screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_LAUNCH_ADJACENT|Intent.FLAG_ACTIVITY_MULTIPLE_TASK));
                }).show();
            }
            if(n==3){prefs.edit().remove("order").apply();editing=false;render();}
            if(n==4)TileWidget.pick(this);
            if(n==5)modules();
            if(n==7)style("font","Шрифт",new String[]{"Системный","С засечками","Компактный","Моноширинный"});
            if(n==8)style("motion","Движение плиток",new String[]{"Обычное","Выключить","Медленное"});
            if(n==9)style("columns","Столбцы • с учётом ширины",new String[]{"Автоматически","1","2","3","4","5","6"});
            if(n==6)new ru.tools.FieldDialog(this).setTitle("Акцент панели")
                .setItems(new String[]{"Мята","Синий","Лиловый","Оранжевый"},(dlg,pos)->{
                    prefs.edit().putInt("accent",pos).apply();recreate();
                }).show();
        }).show();
    }
    private void style(String key,String label,String[] choices){
        new ru.tools.FieldDialog(this).setTitle(label).setAdapter(
            new ru.tools.ChoiceList(choices).selected(prefs.getInt(key,0)),
            (d,k)->{prefs.edit().putInt(key,k).apply();recreate();}).show();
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
                SharedPreferences.Editor e=prefs.edit();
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
        d.addState(new int[]{},box(color,radius));
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x427edbda),d,box(WHITE,radius)));
        v.setFocusable(true);
    }
    private ImageView image(int resource,int tint,int pad) {
        if(tint!=0&&BG==0xfff0f4fa&&tint!=MUTED&&tint!=MINT){float[] hsv=new float[3];android.graphics.Color.colorToHSV(tint,hsv);hsv[1]=Math.max(.6f,hsv[1]);hsv[2]=.62f;tint=android.graphics.Color.HSVToColor(hsv);}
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
        if(getPackageManager().hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE)){
            ru.drive.DriveActivity.launch(this);finish();return;
        }
        prefs=getSharedPreferences("atlas.one.launcher",MODE_PRIVATE);
        palette=prefs.getString("theme","Тёмная");
        if(palette.equals("AMOLED")){BG=0xff000000;CARD=0xff101010;}
        if(palette.equals("Светлая")||palette.equals("Системная")&&(getResources().getConfiguration().uiMode&48)==16){
            BG=0xfff0f4fa;CARD=0xffffffff;WHITE=0xff182534;MINT=0xff00695d;MUTED=0xff56667c;
            ru.tools.SystemBars.lightIconsOnDark(getWindow(),false,false);
        }
        int accent=prefs.getInt("accent",0);
        if(accent>0&&accent<4)MINT=(BG==0xfff0f4fa
            ?new int[]{MINT,0xff095aba,0xff673bb0,0xff973d00}
            :new int[]{MINT,0xff91caff,0xffd1b3ff,0xffffb979})[accent];
        ru.tools.SystemBars.colors(getWindow(),BG,BG);
        if(state!=null)mode=state.getInt("mode");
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
        header.addView(image(R.drawable.one,0,0),dp(38),dp(38));gap(header,11);
        SpannableString brand=new SpannableString("Атлас One");
        brand.setSpan(new ForegroundColorSpan(MINT),6,9,0);
        TextView title=text(brand,26,WHITE);title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title,grow());
        ImageView hub=image(R.drawable.one_controls,MINT,11);
        action(hub,"Инструменты и оформление",()->{if(editing){editing=false;render();}else startActivity(new Intent(this,Hub.class));});
        header.addView(hub,dp(46),dp(48));
        ImageView info=image(R.drawable.one_info,MUTED,12);
        action(info,"Справка и диагностика",this::tools);header.addView(info,dp(48),dp(48));
        content.addView(header,FULL,WRAP);gap(content,14);

        LinearLayout field=row(false);field.setBackground(box(CARD,17));
        field.addView(image(R.drawable.one_search,MUTED,12),dp(48),dp(48));
        search=new EditText(this);search.setBackground(null);search.setHint("Найти функцию");search.setHintTextColor(MUTED);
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
            int pad=width/scale<350?6:14;
            if(width/scale<275)t.setTextSize(12);
            t.setPadding(dp(pad),dp(8),dp(pad),dp(8));t.setMinHeight(dp(48));
            t.setOnClickListener(v->{mode=index;render();});
            if(i>0)gap(choices,4);choices.addView(t,WRAP,WRAP);
        }
        strip.addView(choices);content.addView(strip,FULL,WRAP);gap(content,14);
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
        if(search!=null){b.putString("query",search.getText().toString());b.putInt("mode",mode);b.putInt("scroll",body.getScrollY());}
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
    @Override protected void onResume(){super.onResume();if(mode==2&&grid!=null)render();}
    private View tile(Section s,boolean wide) {
        boolean star=pinned(s);
        FrameLayout card=new FrameLayout(this);card.setTag(s.name());card.setMinimumHeight(dp(wide?70:99));
        touch(card,CARD,20);card.setContentDescription(s.label+(star?", в избранном":""));
        card.setOnClickListener(v->{if(editing)move(s);else open(s);});
        if(editing)card.setOnDragListener((v,e)->{
            if(!(e.getLocalState() instanceof Section))return false;
            if(e.getAction()==DragEvent.ACTION_DROP){
                Section from=(Section)e.getLocalState();List<Section> list=order(prefs.getString("order",""));
                int n=list.indexOf(s);list.remove(from);list.add(n,from);
                prefs.edit().putString("order",TextUtils.join(",",list)).apply();grid.post(this::render);
            }
            return true;
        });
        card.setOnLongClickListener(v->{
            if(editing)return v.startDragAndDrop(ClipData.newPlainText("section",s.name()),new View.DragShadowBuilder(v),s,0);
            prefs.edit().putBoolean("pin."+s.name(),!star).apply();
            Toast.makeText(this,star?"Убрано из избранного":"Добавлено в избранное",Toast.LENGTH_SHORT).show();
            render();return true;
        });
        LinearLayout inner=row(!wide);inner.setGravity(Gravity.CENTER);
        inner.setPadding(dp(4),dp(12),dp(4),dp(12));
        inner.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        ImageView icon=image(s.icon,s.tint,9);icon.setBackground(box((s.tint&0xffffff)|0x19000000,15));
        inner.addView(icon,dp(46),dp(46));gap(inner,8);
        TextView name=text(s.label,14,WHITE);name.setGravity(Gravity.CENTER);
        inner.addView(name,wide?WRAP:FULL,WRAP);card.addView(inner,new FrameLayout.LayoutParams(FULL,WRAP,Gravity.CENTER));
        if(star)card.addView(image(R.drawable.one_star,MINT,5),new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.END|Gravity.TOP));
        return card;
    }
    private void render(){
        String query=search.getText().toString();
        clear.setVisibility(query.isEmpty()?View.GONE:View.VISIBLE);
        for(int i=0;i<filters.length;i++){
            TextView t=filters[i];boolean selected=i==mode;
            t.setSelected(selected);t.setTextColor(selected?BG:MUTED);
            touch(t,selected?MINT:0,24);
        }
        List<String> history=recent();
        visible.clear();
        for(Section s:order(prefs.getString("order",""))){
            if(prefs.getBoolean("hide."+s.name(),false))continue;
            if(mode==1&&!pinned(s)||mode==2&&!history.contains(s.name())||!s.matches(query))continue;
            visible.add(s);
        }
        if(mode==2)visible.sort(Comparator.comparingInt(s->history.indexOf(s.name())));
        grid.removeAllViews();
        if(editing){
            TextView tip=text("Готово   ✓   •   Нажмите или перетащите плитку",14,MINT);
            tip.setMinHeight(dp(48));tip.setOnClickListener(v->{editing=false;render();});grid.addView(tip,FULL,WRAP);
        }
        if(prefs.getInt("motion",0)!=1&&grid.isLaidOut()&&query.isEmpty()&&android.animation.ValueAnimator.areAnimatorsEnabled()){
            grid.animate().cancel();grid.setAlpha(.68f);grid.animate().alpha(1f).setDuration(prefs.getInt("motion",0)==2?340:165).start();
        }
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
            empty.setPadding(dp(18),dp(40),dp(18),dp(20));grid.addView(empty,FULL,WRAP);return;
        }
        for(int n=0;n<visible.size();n+=columns){
            LinearLayout line=row(false);
            if(n>0)gap(grid,10);
            grid.addView(line,FULL,WRAP);
            if(columns>1&&n+1==visible.size()){
                line.addView(tile(visible.get(n),true),FULL,WRAP);continue;
            }
            for(int k=0;k<columns;k++){
                if(k>0)gap(line,10);
                line.addView(n+k<visible.size()?tile(visible.get(n+k),false):new Space(this),grow());
            }
        }
        if(mode==0&&query.isEmpty()&&prefs.getAll().keySet().stream().noneMatch(k->k.startsWith("pin.")&&prefs.getBoolean(k,false))){
            gap(grid,17);
            TextView note=text("Удерживайте плитку, чтобы добавить в избранное",12,MUTED);
            note.setGravity(Gravity.CENTER);grid.addView(note,FULL,WRAP);
        }
    }
}
