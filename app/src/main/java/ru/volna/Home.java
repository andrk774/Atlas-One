package ru.volna;
import ru.atlas.one.R;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import android.text.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import static ru.volna.Playlist.Item;

public class Home extends Screen {
    List<Item> history, channels, stars, shown=new ArrayList<>();
    TextView heading, empty;
    LinearLayout shell,sidebar,content;
    ScrollView sideScroll;
    Welcome welcome;
    Style wallpaper;
    String guideFile(){return profile==0?"guide.xml":library()+".xml";}
    void layoutPanels(){
        int width=getResources().getConfiguration().screenWidthDp;
        int height=getResources().getConfiguration().screenHeightDp;
        boolean wide=width>=550&&width>height;
        shell.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        sideScroll.setLayoutParams(new LinearLayout.LayoutParams(wide?dp(Math.min(380,Math.max(304,width/3))):FULL,wide?FULL:AUTO));
        content.setLayoutParams(new LinearLayout.LayoutParams(wide?0:FULL,wide?FULL:0,1));
        content.setPadding(wide?dp(18):0,0,0,0);
        welcome.setLayoutParams(new LinearLayout.LayoutParams(FULL,dp(height<600?88:155)));
    }
    public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);layoutPanels();refresh();
    }
    Guide guide=new Guide(0);
    boolean importing;
    boolean foreground;
    final Set<String> starredUrls=new HashSet<>();
    final Runnable updateGuide=()->{
        if(!foreground)return;
        // Only the schedule and progress change with time. Don't refilter the playlist.
        this.adapter.notifyDataSetChanged();
        scheduleGuide();
    };
    void scheduleGuide(){
        list.removeCallbacks(updateGuide);
        if(foreground&&!shown.isEmpty()&&!guide.schedules.isEmpty())
            list.postDelayed(updateGuide,60000);
    }
    final MediaIndex index=new MediaIndex(this);
    public void onRequestPermissionsResult(int code,String[] p,int[] r){super.onRequestPermissionsResult(code,p,r);if(code==85)index.scan(index.pending);}
    protected void onResume(){super.onResume();if(flag("index")&&!kids()&&index.allowed())index.scan(-1);wallpaper.animate(true);foreground=true;refresh();}
    @Override public void onTrimMemory(int level){
        super.onTrimMemory(level);
        if(level>=TRIM_MEMORY_UI_HIDDEN){
            Library.cache.evictAll();
            if(!foreground&&!index.items.isEmpty()){
                index.generation++;index.items=new ArrayList<>();index.lastScan=-60000;
            }
        }else if(Build.VERSION.SDK_INT<34)trimRunning(level);
    }
    // Android 14+ no longer sends the running-low and running-critical callbacks.
    @SuppressWarnings("deprecation")
    private static void trimRunning(int level){
        if(level>=TRIM_MEMORY_RUNNING_CRITICAL)Library.cache.evictAll();
        else if(level>=TRIM_MEMORY_RUNNING_LOW)Library.cache.trimToSize(Library.LOGO_BYTES/3);
    }
    protected void onDestroy(){index.generation++;index.searchId++;super.onDestroy();}
    protected void onPause(){foreground=false;wallpaper.animate(false);list.removeCallbacks(updateGuide);super.onPause();}
    TextView[] tabs=new TextView[3];
    EditText search;
    int tab;
    boolean busy;
    ListView list;
    BaseAdapter adapter;
    String[] names={"Недавние","IPTV","Избранное"};

    List<Item> read(String key){
        List<Item> result=new ArrayList<>();
        try {
            JSONArray rows=new JSONArray(prefs().getString(key,"[]"));
            for(int i=0;i<rows.length();i++){
                JSONArray r=rows.getJSONArray(i);
                Item item=new Item(r.getString(0),r.getString(1),r.getString(2),r.optString(3));
                item.logo=r.optString(4);item.country=r.optString(5);item.catchup=r.optString(6);item.guideName=r.optString(7);result.add(item);
            }
        } catch(JSONException ignored){}
        return result;
    }
    void save(String key,List<Item> items){
        JSONArray rows=new JSONArray();
        for(Item i:items) rows.put(new JSONArray().put(i.title).put(i.url).put(i.group).put(i.id).put(i.logo).put(i.country).put(i.catchup).put(i.guideName));
        prefs().edit().putString(key,rows.toString()).apply();
    }
    Broadcast broadcast;public void onCreate(Bundle state){
        super.onCreate(state);broadcast=new Broadcast(this);
        if(state==null&&!kids()&&"ru.volna.WLED".equals(getIntent().getAction())){
            String ip=getIntent().getStringExtra("controller");if(Scenes.local(ip))
                getWindow().getDecorView().post(()->Scenes.setup(this,ip));
        }
        history=read("history"); channels=read("channels"); stars=read("stars");
        ru.tools.SystemBars.colors(getWindow(),BG,BG);
        shell=box(false);sidebar=box(false);content=box(false);
        sideScroll=new ScrollView(this){
            protected void onMeasure(int w,int h){
                if(shell.getOrientation()==LinearLayout.VERTICAL&&MeasureSpec.getMode(h)!=MeasureSpec.UNSPECIFIED){
                    int room=MeasureSpec.getSize(h);
                    h=MeasureSpec.makeMeasureSpec(Math.min(room,Math.max(dp(90),room-dp(136))),MeasureSpec.AT_MOST);
                }
                super.onMeasure(w,h);
            }
        };
        sideScroll.addView(sidebar,FULL,AUTO);shell.addView(sideScroll);shell.addView(content);
        LinearLayout root=sidebar;
        wallpaper=new Style(this);shell.setBackground(wallpaper);shell.setPadding(dp(14),dp(10),dp(14),0);
        LinearLayout header=box(true);
        ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.atlas_play);
        icon.setColorFilter(MINT);icon.setBackground(bg(CARD));
        if(!kids()){
            icon.setOnClickListener(v->broadcast.hub.show());icon.setContentDescription("Быстрые действия");icon.setFocusable(true);focus(icon);
        }
        icon.setPadding(dp(11),dp(11),dp(11),dp(11));header.addView(icon,dp(48),dp(48));gap(header,10);
        TextView brand=label("Волна",25,WHITE);
        brand.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);brand.setSingleLine();
        brand.setAutoSizeTextTypeUniformWithConfiguration(12,25,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        if(Build.VERSION.SDK_INT>=28)brand.setAccessibilityHeading(true);
        brand.setPadding(0,0,dp(6),0);
        header.addView(brand,new LinearLayout.LayoutParams(0,dp(48),1));
        if(!kids()){
        TextView iptv=button("+ IPTV",false,v->source());
        iptv.setPadding(dp(8),dp(6),dp(8),dp(6));
        header.addView(iptv);
        gap(header,6);}
        header.addView(menuAnchor=button(kids()?"Выйти по PIN":"Меню",false,v->{if(kids())Family.prompt(this);else options();}));
        menuAnchor.setPadding(dp(8),dp(6),dp(8),dp(6));
        root.addView(header,FULL,AUTO); gap(root,12);
        if(!kids()){
        LinearLayout actions=box(true);
        flex(actions,button("Открыть файл",false,v->pick(1)));gap(actions,8);
        flex(actions,button("По ссылке",false,v->link(false)));
        TextView paste=button("▶   Вставить и смотреть",true,v->{
            android.content.ClipboardManager clipboard=getSystemService(android.content.ClipboardManager.class);
            ClipData clip=clipboard.getPrimaryClip();
            String url=clip==null||clip.getItemCount()==0?"":Playlist.stream(String.valueOf(clip.getItemAt(0).coerceToText(this)));
            if(url.isEmpty()){hint("Скопируйте прямую ссылку на эфир или введите её вручную");link(false);}
            else stream(url);
        });
        root.addView(paste,FULL,AUTO);gap(root,8);
        root.addView(actions,FULL,AUTO);gap(root,8);
        root.addView(button("Аудиоцентр",false,v->openAudioCenter()),FULL,AUTO);gap(root,10);
        LinearLayout bar=box(true);
        for(int i=0;i<3;i++){
            final int pos=i;
            TextView t=tabs[i]=button(names[i],false,v->select(pos));
            t.setMaxLines(1);t.setPadding(dp(4),0,dp(4),0);
            t.setAutoSizeTextTypeUniformWithConfiguration(11,14,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            bar.addView(t,new LinearLayout.LayoutParams(0,dp(48),i==1?.7f:1.15f));
        }
        root.addView(bar,FULL,AUTO); gap(root,10);}
        else{root.addView(label("ДЕТСКИЙ РЕЖИМ",13,MINT));gap(root,10);}
        sidebar.setFocusableInTouchMode(true);sidebar.requestFocus();
        search=new EditText(this); search.setSingleLine(); search.setHint(getResources().getConfiguration().fontScale>1.12f?"Название или группа":"Поиск по названию или группе");
        search.setTextSize(16);search.setTextColor(WHITE);search.setHintTextColor(DIM); search.setBackground(bg(CARD)); search.setPadding(dp(14),0,dp(14),0);
        ru.tools.Fields.search(search);root.addView(search,FULL,AUTO);
        root=content;
        heading=label("",13,DIM); root.addView(heading,FULL,dp(40));
        welcome=new Welcome(this); root.addView(welcome);
        welcome.setOnClickListener(v->{if(!kids()){if(tab==1)source();else pick(1);}});welcome.setFocusable(true);focus(welcome);
        empty=label("",16,DIM); empty.setGravity(Gravity.CENTER);
        root.addView(empty,FULL,AUTO);
        list=new ListView(this); list.setDivider(null); list.setDividerHeight(dp(7));
        adapter=new BaseAdapter(){
            public int getCount(){return shown.size();}
            public Item getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                boolean child=kids();
                ChannelRow row=old instanceof ChannelRow?(ChannelRow)old:null;
                if(row==null||row.child!=child)row=new ChannelRow(child);
                row.bind(getItem(i),i);
                return row;
            }
        };
        list.setAdapter(adapter);list.setItemsCanFocus(false);
        list.setDrawSelectorOnTop(true);
        android.graphics.drawable.GradientDrawable ring=bg(0x1263ebcb);ring.setStroke(dp(2),MINT);list.setSelector(ring);
        list.setOnItemClickListener((a,v,i,id)->play(shown.get(i)));
        list.setOnItemLongClickListener((a,v,i,id)->{details(shown.get(i));return true;});
        list.setOnKeyListener((v,k,e)->{
            if(k==KeyEvent.KEYCODE_MENU&&e.getAction()==KeyEvent.ACTION_DOWN&&list.getSelectedItemPosition()>=0){
                details(shown.get(list.getSelectedItemPosition()));return true;
            }return false;
        });
         root.addView(list,FULL,FULL);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){refresh();}
        });
        layoutPanels();setContentView(shell); select(kids()?2:state==null?0:Math.max(0,Math.min(2,state.getInt("tab"))));
        if(state!=null&&!kids())search.setText(state.getString("filter",""));
        if(new File(getFilesDir(),guideFile()).exists())importGuide(null);
        if(!kids()&&flag("auto")&&!flag("eco")&&state==null&&prefs().contains("source"))load(Uri.parse(prefs().getString("source","")));
        if(!kids()&&state==null&&Intent.ACTION_VIEW.equals(getIntent().getAction())){
            Uri media=getIntent().getData();
            if(media!=null&&"content".equals(media.getScheme())&&(getIntent().getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)
                openLocal(media,getIntent().getType(),true);
            else hint("Выберите файл через «Открыть файл»");
        }
        if(!kids()&&state==null&&Intent.ACTION_SEND.equals(getIntent().getAction())){
            String url=Playlist.stream(getIntent().getStringExtra(Intent.EXTRA_TEXT));
            if(!url.isEmpty())new ru.tools.FieldDialog(this).setTitle("Открыть эфир?").setMessage(url)
                .setPositiveButton("Смотреть",(d,n)->stream(url)).setNegativeButton("Отмена",null).show();
            else hint("В сообщении нет ссылки на поток");
        }
        if(!kids()&&state==null&&"ru.volna.FRAGMENT".equals(getIntent().getAction())){
            Uri src=getIntent().getData();
            if(src!=null&&"content".equals(src.getScheme()))new ru.tools.FieldDialog(this).setTitle("Открыть фрагмент видео?")
                .setPositiveButton("Смотреть",(d,i)->startActivity(new Intent(this,Player.class).putExtra("url",src.toString()).putExtra("title","Фрагмент").putExtra("offset",getIntent().getLongExtra("ms",0))))
                .setNegativeButton("Отмена",null).show();
        }
        if(!kids()&&getIntent().getBooleanExtra("recent",false)&&state==null&&!history.isEmpty())play(history.get(0));
    }
    protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("tab",tab);if(!kids())b.putString("filter",search.getText().toString());}
    List<Item> current(){return tab==0?history:tab==1?channels:stars;}
    void select(int n){
        tab=n;
        reveal(list);reveal(welcome);if(!kids())for(int i=0;i<3;i++){
            tabs[i].setTextColor(n==i?MINT:DIM);
            tabs[i].setBackground(bg(n==i?CARD:BG));
        }
        list.setSelection(0);
        if(search.length()==0)refresh();else search.setText("");
    }
    void refresh(){
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for(Item x:current())if(q.isEmpty()||(x.title+" "+x.group+" "+x.country).toLowerCase(Locale.ROOT).contains(q))shown.add(x);
        heading.setText(importing?"Читаю телепрограмму…":busy?"Загрузка плейлиста…":names[tab]+"   /   "+shown.size());
        welcome.setContentDescription(tab==1?"Добавить плейлист":"Открыть файл");
        welcome.setVisibility(shown.isEmpty()&&q.isEmpty()&&!kids()&&getResources().getConfiguration().screenHeightDp>=480?View.VISIBLE:View.GONE);
        empty.setVisibility(shown.isEmpty()?View.VISIBLE:View.GONE);
        list.setVisibility(shown.isEmpty()?View.GONE:View.VISIBLE);
        empty.setText(!q.isEmpty()?"Ничего не найдено":new String[]{"Откройте видео или поток.\nЗдесь появится история просмотра.","Нажмите «+ IPTV», чтобы добавить\nплейлист M3U или M3U8.","Нажмите ☆ рядом с видео\nили каналом."}[tab]);
        starredUrls.clear();
        if(!kids())for(Item item:stars)starredUrls.add(item.url);
        adapter.notifyDataSetChanged();
        scheduleGuide();
    }
    final class ChannelRow extends LinearLayout {
        final boolean child;
        final LinearLayout details;
        final TextView badge,title,meta;
        final android.graphics.drawable.Drawable placeholder;
        TextView programme,star;
        ProgressBar progress;
        Item current;
        ChannelRow(boolean child){
            super(Home.this);
            this.child=child;
            setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
            setBackground(bg(CARD));setPadding(dp(14),dp(10),dp(5),dp(10));
            badge=label("",14,MINT);
            badge.setGravity(Gravity.CENTER);placeholder=bg(0xff143a44);
            addView(badge,dp(42),dp(42));gap(this,14);
            details=box(false);
            title=label("",17,WHITE);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
            meta=label("",13,DIM);details.addView(title);details.addView(meta);flex(this,details);
            if(!child){
                star=button("",false,v->{
                    Item item=current;
                    if(kids()||item==null)return;
                    if(starredUrls.contains(item.url))stars.removeIf(a->a.url.equals(item.url));
                    else stars.add(0,item);
                    save("stars",stars);refresh();
                });
                star.setTextSize(23);star.setFocusable(false);addView(star);
            }
        }
        void bind(Item x,int index){
            current=x;
            badge.setBackground(placeholder);
            badge.setText(index<9?"0"+(index+1):Integer.toString(index+1));
            Library.logo(Home.this,flag("logos")&&!flag("eco")?x.logo:"",badge);
            title.setText(x.title);
            String health=tab==1?prefs().getString("health:"+x.url,""):"";
            meta.setText((x.country.isEmpty()?x.group:x.country+" • "+x.group)+(health.isEmpty()?"":"   ·   "+health));
            if(programme!=null)programme.setVisibility(GONE);
            if(progress!=null)progress.setVisibility(GONE);
            long now=System.currentTimeMillis();
            if(!guide.schedules.isEmpty())for(Guide.Show show:guide.find(x))if(show.stop>now){
                if(programme==null){
                    programme=label("",13,DIM);programme.setSingleLine();
                    programme.setEllipsize(TextUtils.TruncateAt.END);details.addView(programme);
                }
                programme.setVisibility(VISIBLE);programme.setText(Extras.line(Home.this,show));
                programme.setTextColor(show.start<=now?MINT:DIM);
                if(show.start<=now){
                    if(progress==null){
                        progress=new ProgressBar(Home.this,null,android.R.attr.progressBarStyleHorizontal);
                        progress.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
                        details.addView(progress,FULL,dp(6));
                    }
                    progress.setVisibility(VISIBLE);
                    progress.setProgress((int)(100*(now-show.start)/(show.stop-show.start)));
                }
                break;
            }
            if(star!=null){
                boolean starred=starredUrls.contains(x.url);
                star.setText(starred?"★":"☆");star.setTextColor(starred?MINT:DIM);
                star.setContentDescription(starred?"Удалить из избранного":"В избранное");
            }
        }
    }
    void play(Item x){
        List<Item> queue=new ArrayList<>(shown);
        if(!queue.contains(x))queue=Collections.singletonList(x);
        launch(x,queue,tab==1||"Прямой эфир".equals(x.group));
    }
    void launch(Item x,List<Item> queue,boolean live){
        if(kids()&&stars.stream().noneMatch(a->a.url.equals(x.url)))return;
        int selected=queue.indexOf(x);
        save("queue",queue);
        history.removeIf(a->a.url.equals(x.url)); history.add(0,x);
        if(history.size()>60)history.remove(60);
        save("history",history); refresh();
        startActivity(new Intent(this,Player.class).putExtra("live",live).putExtra("url",x.url).putExtra("title",x.title)
            .putExtra("queueIndex",selected));
    }
    void source(){
        if(busy)return;
        new ru.tools.FieldDialog(this).setTitle("Добавить плейлист")
            .setItems(new String[]{"Выбрать файл M3U / M3U8","Загрузить по ссылке","Xtream Codes","Папка M3U и местных треков"},(d,i)->{
                if(i==3){
                    try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),742);}
                    catch(ActivityNotFoundException unavailable){hint("Недоступен выбор папки");}
                    return;
                }
                if(i==0)pick(2);else if(i==1)link(true);else Library.xtream(this);
            }).show();
    }
    void pick(int code){
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        if(code==4)i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
        if(code==7)i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"video/*","audio/*"});
        try{startActivityForResult(i,code);}catch(ActivityNotFoundException e){hint("На устройстве нет выбора файлов. Используйте ссылку");}
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(!kids()&&broadcast.result(code,result,data))return;
        if(code==90){
            if(result==RESULT_OK&&!kids()&&Build.VERSION.SDK_INT>=30)Vpn.Ike.confirm(this);
            else hint("Подключение VPN не разрешено");return;
        }
        if(result!=RESULT_OK||data==null||kids())return;
        if(code==742&&data.getData()!=null){
            try{getContentResolver().takePersistableUriPermission(data.getData(),Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(SecurityException denied){hint("Разрешение будет временным");}
            new LocalPlaylist(this,data.getData()).browse();return;
        }
        if(code==740||code==741){LocalMedia.play(this,data.getData(),code==741);return;}
        if(code>=4){Library.result(this,code,data);return;}
        if(data.getData()==null)return;
        Uri u=data.getData();
        try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
        catch(SecurityException e){hint("После перезапуска может понадобиться выбрать файл заново");}
        if(code==3){importGuide(u);return;}
        if(code==2){load(u);return;}
        openLocal(u,null,false);
    }
    void openLocal(Uri u,String mime,boolean temporary){
        if(kids())return;
        if(mime==null)try{mime=getContentResolver().getType(u);}catch(Exception ignored){}
        String title="Медиафайл";
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst()&&!c.isNull(0))title=c.getString(0);
        }catch(Exception ignored){}
        if("Фото".equals(ru.tools.Formats.category(title))||(mime!=null&&mime.startsWith("image/"))){
            ru.tools.Photo.show(this,u,title);return;
        }
        if(temporary){
            startActivity(new Intent(this,Player.class).putExtra("url",u.toString()).putExtra("title",title).putExtra("private",true));return;
        }
        Item local=new Item(title,u.toString(),"На устройстве");
        launch(local,Collections.singletonList(local),false);
    }
    void stream(String url){
        if(kids())return;
        Uri u=Uri.parse(url);
        String path=u.getPath();
        if(path!=null&&path.toLowerCase(Locale.ROOT).endsWith(".m3u")&&url.matches("(?i)https?://.*")){load(u);return;}
        Item item=new Item(u.getHost(),url,"Прямой эфир");
        launch(item,Collections.singletonList(item),true);
    }
    void link(boolean playlist){
        EditText field=new EditText(this); field.setSingleLine(); ru.tools.Fields.label(field,"Ссылка");field.setHint("https://…");
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle(playlist?"Адрес плейлиста":"Адрес потока")
          .setView(field).setPositiveButton("Открыть",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(-1).setOnClickListener(v->{
            String s=field.getText().toString().trim();
            if(!Playlist.valid(s)||(playlist&&!s.matches("(?i)https?://.*"))){
                field.setError(playlist?"Нужна ссылка HTTP или HTTPS":"Проверьте адрес потока");return;
            }
            dialog.dismiss(); Uri u=Uri.parse(s);
            if(playlist)load(u);else play(new Item(u.getHost(),s,"Сетевой поток"));
        });
    }
    void details(Item x){
        List<String> lines=new ArrayList<>();
        List<Guide.Show> shows=new ArrayList<>();
        long now=System.currentTimeMillis();
        for(Guide.Show show:guide.find(x))if(show.stop>now){lines.add(Extras.line(this,show));shows.add(show);}
        if(!kids()&&!x.catchup.isEmpty()){
            for(Guide.Show show:guide.archive(x,now)){
                lines.add("Архив • "+Extras.line(this,show));shows.add(show);
            }
        }
        AlertDialog.Builder d=new ru.tools.FieldDialog(this).setTitle(x.title)
           
           .setPositiveButton("Смотреть",(dialog,n)->play(x));
        if(lines.isEmpty())d.setMessage("Телепрограмма недоступна");
        else d.setItems(lines.toArray(new String[0]),(dialog,n)->{
            if(kids())play(x);else Schedule.action(this,x,shows.get(n));
        });
        if(!kids()){
            boolean favorite=stars.stream().anyMatch(a->a.url.equals(x.url));
            d.setNeutralButton(favorite?"Убрать ★":"Добавить ★",(dialog,n)->{
                if(favorite)stars.removeIf(a->a.url.equals(x.url));else stars.add(0,x);
                save("stars",stars);refresh();
            });
            d.setNegativeButton("Удалить",(dialog,n)->{
                current().remove(x);save(new String[]{"history","channels","stars"}[tab],current());refresh();
            });
        }
        d.show();
    }
    void options(){
        Drop.show(this,menuAnchor,"Медиатека",new String[]{
            "Мои записи","Телепрограмма • файл XMLTV","Телепрограмма • ссылка","Детский режим","Управление","Оформление и настройки","Плейлисты и мультиэкран","Профили, защита и копии","Сортировка каналов","Статистика","Запланированные передачи","Радио и сеть","VPN и протоколы","ИИ • провайдер и ключ API","SSTV • Robot, Martin, PD","Медиатека устройства","Поиск передач • EPG","Инструменты и оформление","В дороге • Android Auto"},-1,i->{if(i==18){ru.drive.DriveActivity.launch(this);return;}if(i==17){broadcast.hub.show();return;}
            if(i==15){index.open();return;}if(i==16){index.shows();return;}
            if(i==14){startActivity(new Intent(this,ru.sstv.Sstv.class));return;}
            if(i==13){Provider.choose(this);return;}
            if(i==12){Vpn.menu(this);return;}
            if(i>=5){Library.menu(this,i);return;}
            if(i==0){
                File[] files=recordings().listFiles(f->f.isFile()&&f.length()>0&&!f.getName().endsWith(".xml"));
                if(files==null||files.length==0){hint("В плеере откройте «Меню» → «Начать запись»");return;}
                Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
                String[] names=new String[files.length];for(int n=0;n<files.length;n++)names[n]=files[n].getName();
                new ru.tools.FieldDialog(this).setTitle("Мои записи").setItems(names,(a,n)->
                    play(new Item(names[n],Uri.fromFile(files[n]).toString(),"Запись"))).show();
            }else if(i==1)pick(3);
            else if(i==2){
                EditText url=new EditText(this);ru.tools.Fields.label(url,"Адрес EPG");url.setHint("https://…/epg.xml.gz");url.setSingleLine();
                new ru.tools.FieldDialog(this).setTitle("XMLTV или XMLTV.GZ").setView(url)
                .setPositiveButton("Загрузить",(a,n)->{
                    String link=url.getText().toString().trim();
                    if(Playlist.valid(link)&&link.matches("(?i)https?://.*"))importGuide(Uri.parse(link));else hint("Проверьте адрес HTTP(S)");
                }).show();
            }else if(i==3)Family.prompt(this);
            else new ru.tools.FieldDialog(this).setTitle("Управление").setMessage(
                "Удерживайте канал для просмотра программы и управления избранным.\n\nВ плеере проведите слева вверх или вниз для яркости, справа — для громкости. Горизонтальный жест и двойное касание перематывают видео.\n\nНа пульте нажмите ОК для показа кнопок, затем выберите действие стрелками.").setPositiveButton("Понятно",null).show();
        });
    }
    boolean blocked(Uri uri){
        if(uri==null||!"http".equalsIgnoreCase(uri.getScheme()))return false;
        if(uri.getHost()!=null&&android.security.NetworkSecurityPolicy.getInstance().isCleartextTrafficPermitted(uri.getHost()))return false;
        hint("Открытый HTTP заблокирован. Используйте HTTPS или выберите файл на устройстве.");
        return true;
    }
    void importGuide(Uri uri){
        if(blocked(uri))return;
        if(importing){hint("Дождитесь загрузки программы");return;}
        importing=true;refresh();
        new Thread(()->{
            File cache=new File(getFilesDir(),guideFile()),temp=null;
            try{
                if(uri!=null){
                    temp=File.createTempFile("epg",".tmp",getFilesDir());
                    InputStream stream;
                    if("content".equals(uri.getScheme()))stream=getContentResolver().openInputStream(uri);
                    else{
                        URLConnection conn=new URL(uri.toString()).openConnection();
                        conn.setConnectTimeout(12000);conn.setReadTimeout(20000);stream=conn.getInputStream();
                    }
                    try(InputStream in=stream;FileOutputStream out=new FileOutputStream(temp)){
                        byte[] buf=new byte[32768];int n,total=0;
                        while((n=in.read(buf))!=-1){
                            if((total+=n)>64000000)throw new IOException();
                            out.write(buf,0,n);
                        }
                    }
                }
                Guide result;
                try(FileInputStream input=new FileInputStream(temp==null?cache:temp)){
                    result=Guide.read(input,System.currentTimeMillis());
                }
                if(temp!=null&&!temp.renameTo(cache))throw new IOException();
                runOnUiThread(()->{
                    importing=false;guide=result;refresh();
                    if(uri!=null)hint("Программа загружена. Каналов: "+guide.schedules.size()+". Удерживайте канал для расписания");
                });
            }catch(Exception ex){
                if(temp!=null)temp.delete();
                runOnUiThread(()->{importing=false;refresh();if(uri!=null)hint("Проверьте XMLTV и даты передач на ближайшую неделю");});
            }
        }).start();
    }
    void load(Uri uri){
        if(blocked(uri))return;
        busy=true;select(1);
        new Thread(()->{
            try{
                boolean local="content".equals(uri.getScheme());
                URLConnection conn=local?null:new URL(uri.toString()).openConnection();
                if(conn!=null){conn.setConnectTimeout(12000);conn.setReadTimeout(15000);}
                ByteArrayOutputStream out=new ByteArrayOutputStream();
                try(InputStream in=local?getContentResolver().openInputStream(uri):conn.getInputStream()){
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))!=-1){
                        if(out.size()+n>5000000)throw new IOException();
                        out.write(buf,0,n);
                    }
                }
                String data=out.toString("UTF-8");
                if(data.contains("\uFFFD"))data=out.toString("windows-1251");
                Playlist.Audit audit=new Playlist.Audit();
                List<Item> added=Playlist.parse(data,local?null:conn.getURL(),uri.toString(),audit);
                String epg=Playlist.guideUrl(data,local?null:conn.getURL());
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing())return;
                    busy=false;
                    if(added.isEmpty())hint("В плейлисте нет доступных ссылок");
                    else{
                        prefs().edit().putString("source",uri.toString()).apply();
                        Map<String,Item> map=new LinkedHashMap<>();
                        for(Item x:channels)map.put(x.url,x);
                        for(Item x:added)map.put(x.url,x);
                        channels=new ArrayList<>(map.values());save("channels",channels);
                        hint(audit.summary(added.size()));
                        if(!epg.isEmpty()&&!kids()){
                            Uri xml=Uri.parse(epg);
                            new ru.tools.FieldDialog(this).setTitle("Телепрограмма из плейлиста")
                                .setMessage("Загрузить XMLTV с "+xml.getHost()+" по HTTPS? После проверки новая программа заменит текущую в этом профиле.")
                                .setNegativeButton("Пропустить",null)
                                .setPositiveButton("Загрузить",(dialog,index)->{if(!kids())importGuide(xml);}).show();
                        }
                    }
                    refresh();
                });
            }catch(Exception e){runOnUiThread(()->{busy=false;refresh();hint("Не удалось прочитать плейлист. Проверьте источник и размер до 5 МБ.");});}
        }).start();
    }
}
