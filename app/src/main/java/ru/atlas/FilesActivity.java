package ru.atlas;
import ru.atlas.one.R;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;

public class FilesActivity extends ru.tools.BackActivity {
    static final int BG=0xff101620,CARD=0xff1c2736,ACCENT=0xff72e9cf,WHITE=0xfff2f6fc,DIM=0xffa5b5cb,GLOW=0xff183b3e;
    static final int FULL=-1,AUTO=-2;
    File local,base,dir,previous;
    SharedPreferences settings;
    boolean root,hidden,cut,asking,initial=true,searching;
    int order;
    TextView location,amount,path,tally,empty,back,header,storageAction;
    LinearLayout footer,storage,main,trail;
    HorizontalScrollView route;
    static List<File> parents(File base,File dir){
        LinkedList<File> result=new LinkedList<>();
        for(File f=dir;f!=null;f=f.getParentFile()){
            result.addFirst(f);
            if(f.equals(base))return result;
        }
        return Collections.singletonList(dir);
    }
    private File lastFolder,lastBase;
    private boolean lastRoot;
    void breadcrumbs(){
        if(trail==null||dir.equals(lastFolder)&&base.equals(lastBase)&&lastRoot==root)return;
        lastFolder=dir;lastBase=base;lastRoot=root;
        trail.removeAllViews();
        List<File> folders=parents(base,dir);
        for(int k=0;k<folders.size();k++){
            File f=folders.get(k);
            if(k==1&&folders.size()>4){
                TextView more=button("…",false,()->{
                    String[] all=folders.stream().map(File::getPath).toArray(String[]::new);
                    new ru.tools.FieldDialog(this).setTitle("Путь к папке").setItems(all,(d,i)->go(folders.get(i))).show();
                });
                more.setContentDescription("Все уровни пути");trail.addView(more);k=folders.size()-3;continue;
            }
            if(k!=0)trail.addView(text(" › ",18,DIM));
            String label=k==0?(f.equals(local)?"Мои файлы":root?"/":f.equals(primaryStorage())?"Телефон":f.getName()):f.getName();
            TextView crumb=text(label,15,k==folders.size()-1?WHITE:ACCENT);
            crumb.setPadding(dp(8),0,dp(8),0);crumb.setMinHeight(dp(48));crumb.setMinWidth(dp(48));
            crumb.setMaxWidth(dp(175));crumb.setSingleLine();crumb.setEllipsize(TextUtils.TruncateAt.END);
            crumb.setContentDescription(f.getPath());crumb.setFocusable(true);
            crumb.setOnClickListener(v->{if(f.equals(dir))places();else go(f);});
            trail.addView(crumb);
        }
        route.post(()->route.scrollTo(trail.getWidth(),0));
    }
    ProgressBar used;
    ListView list;
    BaseAdapter adapter;
    Set<String> rootDirs=new HashSet<>();
    List<File> files=new ArrayList<>(),clipboard=new ArrayList<>();
    LinkedHashSet<File> selected=new LinkedHashSet<>();
    volatile Thread worker;
    long lastProgress;
    ProgressPanel loading;
    volatile boolean paused;boolean queueActive;
    TextView message;
    interface Task<T>{T go()throws Exception;}
    int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    LinearLayout box(boolean horizontal){
        LinearLayout l=new LinearLayout(this);l.setOrientation(horizontal?0:1);
        l.setGravity(horizontal?Gravity.CENTER_VERTICAL:Gravity.START);return l;
    }
    TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setGravity(Gravity.CENTER_VERTICAL);
        return t;
    }
    void flex(LinearLayout l,View v){l.addView(v,new LinearLayout.LayoutParams(0,AUTO,1));}
    void gap(LinearLayout l,int n){l.addView(new Space(this),dp(n),dp(n));}
    GradientDrawable round(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    TextView button(String s,boolean primary,Runnable fn){
        TextView v=text(s,14,primary?BG:WHITE);v.setGravity(Gravity.CENTER);v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setPadding(dp(9),dp(6),dp(9),dp(6));v.setMinHeight(dp(48));v.setMinWidth(dp(48));
        v.setBackground(ru.tools.StudioUI.action(v,primary?ACCENT:CARD,primary?WHITE:ACCENT,dp(14)));
        v.setOnClickListener(x->fn.run());v.setFocusable(true);return v;
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void choose(String title,String[] names,IntConsumer action){
        ru.tools.StudioUI.menu(this,title,names,action);
    }
    void confirm(String title,String msg,String ok,Runnable fn){
        new ru.tools.FieldDialog(this).setTitle(title).setMessage(msg).setNegativeButton("Отмена",null).setPositiveButton(ok,(d,i)->fn.run()).show();
    }
    EditText field(String hint,String value){
        EditText t=new EditText(this);t.setHint(hint);t.setSingleLine();t.setText(value);t.selectAll();return t;
    }
    void ask(String title,String value,Consumer<String> fn){
        EditText input=field("Значение",value);
        new ru.tools.FieldDialog(this).setTitle(title).setView(input).setPositiveButton("Готово",(d,n)->fn.accept(input.getText().toString().trim())).setNegativeButton("Отмена",null).show();
    }
    void error(Throwable ex){
        String why=ex.getMessage();
        if(ex instanceof InterruptedIOException){toast("Операция отменена");return;}
        if(why!=null&&why.toLowerCase(Locale.ROOT).contains("password"))why="Проверьте пароль архива";
        new ru.tools.FieldDialog(this).setTitle("Не удалось выполнить операцию").setMessage(why==null?"Проверьте доступ к файлу и его формат":why)
            .setPositiveButton("Понятно",null).show();
    }
    // Display progress inside this activity. Finishing a copy must not wait
    // for the window manager to tear down a separate dialog window.
    final class ProgressPanel {
        final String title;
        final boolean cancellable;
        FrameLayout shade;
        TextView cancel, pause;
        int previousFocus, previousAccess;
        final Runnable show = this::display;

        ProgressPanel(String title, boolean cancellable) {
            this.title=title;
            this.cancellable=cancellable;
        }

        boolean isShowing(){return shade!=null&&shade.getParent()!=null;}
        TextView getButton(int id){
            if(id==DialogInterface.BUTTON_NEUTRAL)return pause;
            return id==DialogInterface.BUTTON_NEGATIVE?cancel:null;
        }

        void display(){
            if(worker==null||loading!=this||isDestroyed()||isFinishing()||isShowing())return;
            shade=new FrameLayout(FilesActivity.this);
            shade.setBackgroundColor(0x99000000);
            shade.setClickable(true);
            shade.setFocusableInTouchMode(true);
            shade.setPadding(dp(16),dp(12),dp(16),dp(12));
            LinearLayout panel=box(false);
            panel.setPadding(dp(18),dp(16),dp(18),dp(16));
            panel.setBackground(round(BG,20));
            TextView heading=text(title,19,WHITE);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            panel.addView(heading,FULL,AUTO);
            panel.addView(message,FULL,AUTO);
            LinearLayout actions=box(true);
            if(cancellable){
                cancel=button("Отменить",false,()->{
                    if(loading!=this||worker==null)return;
                    worker.interrupt();
                    cancel.setEnabled(false);
                    if(pause!=null)pause.setEnabled(false);
                });
                flex(actions,cancel);
            }
            if(queueActive){
                if(cancellable)gap(actions,8);
                pause=button(paused?"Продолжить":"Пауза",true,()->{
                    if(loading!=this||worker==null)return;
                    paused=!paused;
                    pause.setText(paused?"Продолжить":"Пауза");
                });
                flex(actions,pause);
            }
            if(actions.getChildCount()>0)panel.addView(actions,FULL,AUTO);
            ScrollView scroll=new ScrollView(FilesActivity.this);
            scroll.addView(panel,FULL,AUTO);
            int width=main.getWidth()>0?Math.min(dp(440),Math.max(1,main.getWidth()-dp(32))):FULL;
            shade.addView(scroll,new FrameLayout.LayoutParams(width,AUTO,Gravity.CENTER));
            previousFocus=main.getDescendantFocusability();
            previousAccess=main.getImportantForAccessibility();
            main.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            main.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addContentView(shade,new ViewGroup.LayoutParams(FULL,FULL));
            if(pause!=null)pause.requestFocus();
            else if(cancel!=null)cancel.requestFocus();
            else shade.requestFocus();
        }

        void dismiss(){
            main.removeCallbacks(show);
            if(shade==null)return;
            if(shade.getParent() instanceof ViewGroup)((ViewGroup)shade.getParent()).removeView(shade);
            main.setDescendantFocusability(previousFocus);
            main.setImportantForAccessibility(previousAccess);
            shade=null;
        }
    }
    <T> void task(String title,Task<T> work,Consumer<T> done){
        task(title,work,done,true);
    }
    <T> void task(String title,Task<T> work,Consumer<T> done,boolean cancellable){
        if(worker!=null){toast("Дождитесь завершения операции");return;}
        message=text(title,15,DIM);
        message.setPadding(0,dp(12),0,dp(14));
        message.setMaxLines(3);
        loading=new ProgressPanel(title,cancellable);
        main.postDelayed(loading.show,350);
        worker=new Thread(()->{
            try{
                T result=work.go();
                runOnUiThread(()->{finishTask();if(!isFinishing()&&!isDestroyed())done.accept(result);});
            }catch(Exception|LinkageError ex){runOnUiThread(()->{finishTask();if(!isFinishing()&&!isDestroyed())error(ex);});}
        });
        worker.start();
    }
    void finishTask(){
        worker=null;queueActive=false;paused=false;
        if(loading!=null)loading.dismiss();
        loading=null;
        message=null;
    }
    void progress(String name)throws IOException{
        Ops.check();long now=SystemClock.elapsedRealtime();
        if(now-lastProgress<150)return;lastProgress=now;
        TextView v=message;runOnUiThread(()->v.setText(name));
    }
    Tools tools;public void onCreate(Bundle b){
        super.onCreate(b);settings=getSharedPreferences("settings",0);tools=new Tools(this);hidden=settings.getBoolean("hidden",false);order=settings.getInt("order",0);
        local=new File(getFilesDir(),"local");local.mkdirs();base=dir=local;
        main=box(false);main.setBackgroundColor(tools.hub.background());main.setPadding(dp(14),dp(8),dp(14),dp(10));
        // Keep navigation, the file list and footer reachable when the window shrinks.
        LinearLayout commands=box(false);
        ScrollView commandPane=new ScrollView(this){
            @Override protected void onMeasure(int width,int height){
                if(MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED){
                    int available=MeasureSpec.getSize(height);
                    int limit=Math.min(available,Math.max(dp(48),available-dp(228)));
                    height=MeasureSpec.makeMeasureSpec(limit,MeasureSpec.AT_MOST);
                }
                super.onMeasure(width,height);
            }
        };
        commandPane.addView(commands,FULL,AUTO);
        main.addView(commandPane,FULL,AUTO);
        LinearLayout top=box(true);ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.atlas);
        icon.setContentDescription("Быстрые действия");icon.setFocusable(true);icon.setPadding(dp(5),dp(5),dp(5),dp(5));
        icon.setBackground(ru.tools.StudioUI.action(icon,0x00000000,ACCENT,dp(12)));
        icon.setOnClickListener(v->{if(!root)tools.hub.show();});top.addView(icon,dp(48),dp(48));gap(top,4);
        header=text("Атлас",25,WHITE);header.setTypeface(Typeface.DEFAULT_BOLD);header.setSingleLine();
        header.setAutoSizeTextTypeUniformWithConfiguration(14,25,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        if(Build.VERSION.SDK_INT>=28)header.setAccessibilityHeading(true);
        top.addView(header,new LinearLayout.LayoutParams(0,dp(48),1));
        boolean narrow=getResources().getConfiguration().screenWidthDp<355||getResources().getConfiguration().fontScale>1.18f;
        LinearLayout extra=narrow?box(true):top;
        if(narrow){
            flex(extra,button("SSH",false,this::ssh));gap(extra,6);flex(extra,button("Поиск",false,this::search));
        }else{top.addView(button("SSH",false,this::ssh));gap(top,4);top.addView(button("Поиск",false,this::search));gap(top,6);}
        top.addView(button("Меню",false,this::menu));
        commands.addView(top,FULL,AUTO);gap(commands,6);if(narrow){commands.addView(extra,FULL,AUTO);gap(commands,6);}LinearLayout dev=box(true);
        TextView studioButton=button("‹/›  Студия",false,()->studio(null));
        TextView labButton=button("Игровая лаборатория",false,()->{if(!root)startActivityForResult(new Intent(this,Studio.class).putExtra("lab",true),8091);});
        for(TextView action:new TextView[]{studioButton,labButton}){
            if(dev.getChildCount()>0)gap(dev,6);
            action.setMaxLines(2);
            action.setPadding(dp(5),dp(3),dp(5),dp(3));
            action.setAutoSizeTextTypeUniformWithConfiguration(12,18,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
            dev.addView(action,new LinearLayout.LayoutParams(0,dp(56),1));
        }
        commands.addView(dev,FULL,AUTO);gap(commands,6);
        storage=box(false);storage.setPadding(dp(16),dp(10),dp(12),dp(12));
        
        ru.atlas.one.OnePalette palette=new ru.atlas.one.OnePalette(this);
        storage.setBackground(ru.atlas.one.Design.banner(this,palette,palette.accent));
        storage.setContentDescription("Состояние памяти. Открыть умную очистку");
        storage.setFocusable(true);
        storage.setOnClickListener(v->clean());
        android.content.res.Configuration cfg=getResources().getConfiguration();
        boolean compact=cfg.screenWidthDp<365||cfg.fontScale>=1.35f;
        LinearLayout info=box(!compact),labels=box(false);
        location=text("",17,WHITE);location.setTypeface(Typeface.DEFAULT_BOLD);labels.addView(location);
        amount=text("",13,0xffc1d5df);labels.addView(amount);if(compact)info.addView(labels,FULL,AUTO);else flex(info,labels);
        storageAction=button("Сменить",true,this::places);info.addView(storageAction);storage.addView(info,FULL,AUTO);
        used=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        used.setProgressTintList(android.content.res.ColorStateList.valueOf(palette.accent));
        used.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(palette.track()));
        storage.addView(used,FULL,dp(12));
        commands.addView(storage,FULL,AUTO);gap(main,7);
        LinearLayout nav=box(true);
        back=button("↑",false,this::up);back.setTextSize(21);back.setContentDescription("На уровень вверх");nav.addView(back);gap(nav,10);
        path=text("",15,WHITE);path.setSingleLine();path.setEllipsize(TextUtils.TruncateAt.START);route=new HorizontalScrollView(this);route.setHorizontalScrollBarEnabled(false);
        trail=box(true);route.addView(trail);flex(nav,route);
        TextView actionsMenu=button("⋯",false,this::viewOptions);actionsMenu.setContentDescription("Параметры отображения");nav.addView(actionsMenu);main.addView(nav,FULL,AUTO);
        tally=text("",13,DIM);main.addView(tally,FULL,dp(34));
        FrameLayout body=new FrameLayout(this);list=new ListView(this);list.setDivider(new ColorDrawable(palette.edge));list.setDividerHeight(1);
        empty=text("",16,DIM);
        empty.setCompoundDrawablesRelative(null,ru.atlas.one.Design.glyph(this,R.drawable.atlas_folder,palette.accent,46),null,null);
        empty.setCompoundDrawablePadding(dp(14));empty.setGravity(Gravity.CENTER);empty.setPadding(dp(10),dp(8),dp(10),dp(8));
        ScrollView emptyPane=new ScrollView(this);emptyPane.addView(empty,FULL,AUTO);
        body.addView(list,FULL,FULL);body.addView(emptyPane,new FrameLayout.LayoutParams(FULL,AUTO,Gravity.CENTER));
        main.addView(body,new LinearLayout.LayoutParams(FULL,0,1));
        footer=box(true);gap(main,7);main.addView(footer,FULL,AUTO);
        adapter=new BaseAdapter(){
            public int getCount(){return files.size();}
            public File getItem(int i){return files.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View view,ViewGroup group){
                File f=getItem(i);boolean folder=folder(f);boolean checked=selected.contains(f);
                FileRow holder=view==null?new FileRow():(FileRow)view.getTag();
                holder.bind(f,folder,checked);
                return holder.row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((a,v,i,id)->{File f=files.get(i);if(!selected.isEmpty())toggle(f);else open(f);});
        list.setOnItemLongClickListener((a,v,i,id)->{if(root)actions(files.get(i));else toggle(files.get(i));return true;});
        setContentView(main);layout();
    }
    private final TilePreviews previews=new TilePreviews();
    final class FileRow {
        final LinearLayout row=box(true),details=box(false);
        final Badge badge=new Badge(FilesActivity.this,"",false,false);
        final TextView title=text("",16,WHITE),desc=text("",12,DIM),more=text("",23,DIM);
        final GradientDrawable background=round(BG,13);
        File current;
        FileRow(){
            row.setTag(this);row.setBackground(background);row.setPadding(dp(6),dp(10),0,dp(10));
            row.addView(badge,dp(40),dp(40));gap(row,11);
            title.setSingleLine();title.setEllipsize(TextUtils.TruncateAt.MIDDLE);details.addView(title);
            desc.setSingleLine();desc.setEllipsize(TextUtils.TruncateAt.START);details.addView(desc);
            flex(row,details);more.setGravity(Gravity.CENTER);more.setContentDescription("Действия");
            more.setOnClickListener(v->{if(selected.isEmpty())actions(current);else toggle(current);});
            row.addView(more,dp(48),dp(48));
        }
        void bind(File f,boolean folder,boolean checked){
            current=f;title.setText((folder&&!root?settings.getString("icon"+f,""):"")+f.getName());title.setTextColor(folder&&!root?settings.getInt("ink"+f,WHITE):WHITE);badge.bind(f.getName(),folder,!folder&&Packs.known(f));
            if(!root&&!folder)previews.load(badge,f,dp(40));
            background.setColor(checked?GLOW:BG);
            String meta=folder?"Папка":root?"Файл":Ops.size(f.length());
            if(searching)meta=f.getParent();else if(!root)meta+="   ·   "+android.text.format.DateFormat.format("dd.MM.yyyy  HH:mm",f.lastModified());
            desc.setText(meta);more.setText(checked?"✓":"⋮");more.setTextColor(checked?ACCENT:DIM);
        }
    }
    void layout(){
        android.content.res.Configuration cfg=getResources().getConfiguration();
        storage.setVisibility(cfg.screenHeightDp<460||cfg.screenHeightDp<620&&cfg.fontScale>1.15f?View.GONE:View.VISIBLE);
    }
    public void onConfigurationChanged(android.content.res.Configuration c){super.onConfigurationChanged(c);layout();}
    protected void onDestroy(){previews.close();if(textEditor!=null)textEditor.dispose();if(ssh!=null)ssh.dispose();if(tools!=null){tools.stopWatching();if(!settings.getStringSet("journalDirs",Collections.emptySet()).isEmpty())Journal.log(settings,"Наблюдение приостановлено");}if(worker!=null)worker.interrupt();if(loading!=null)loading.dismiss();super.onDestroy();}
    // Framework storage lookups may have no first volume while storage is unavailable.
    private File primaryStorage(){
        try{return Environment.getExternalStorageDirectory();}
        catch(IndexOutOfBoundsException|IllegalStateException|SecurityException unavailable){return null;}
    }
    boolean granted(){
        if(primaryStorage()==null)return false;
        if(Build.VERSION.SDK_INT<30)return checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")==0;
        try{return Environment.isExternalStorageManager();}
        catch(IndexOutOfBoundsException|IllegalStateException|SecurityException unavailable){return false;}
    }
    void permission(){
        if(primaryStorage()==null){toast("Общая память недоступна");return;}
        if(granted()){go(primaryStorage());return;}
        confirm("Доступ к памяти","Для управления общей памятью разрешите доступ ко всем файлам в настройках Android. Для отдельных файлов используйте «Импорт».","Открыть",()->{
            if(Build.VERSION.SDK_INT>=30){
                asking=true;
                try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}
                catch(Exception ex){asking=false;toast("Откройте «Доступ ко всем файлам» в настройках Android");}
            }else requestPermissions(new String[]{"android.permission.READ_EXTERNAL_STORAGE","android.permission.WRITE_EXTERNAL_STORAGE"},10);
        });
    }
    public void onRequestPermissionsResult(int code,String[] names,int[] values){
        super.onRequestPermissionsResult(code,names,values);
        if(code==10&&granted())go(primaryStorage());
    }
    protected void onResume(){
        super.onResume();
        if(studioReturn){studioReturn=false;main.post(this::ssh);}
        if(asking){asking=false;if(granted())go(primaryStorage());}
        if(initial){
            initial=false;
            if("ru.atlas.one.TORRENTS".equals(getIntent().getAction())){
                String id=getIntent().getStringExtra("torrent");
                File folder=new File(local,"Torrents");
                if(!folder.isDirectory()&&!folder.mkdirs()){go(local);toast("Папка недоступна");return;}
                if(id!=null&&id.matches("[a-f0-9]{40}([a-f0-9]{24})?")){
                    File f=new File(folder,id);
                    if(f.isDirectory())folder=f;else toast("Папка перемещена или удалена");
                }
                go(folder);return;
            }
            if("ru.atlas.LIGHTS".equals(getIntent().getAction())){getIntent().setAction(null);main.post(()->{if(!isFinishing()&&!isDestroyed())Lights.open(this);});}
            if("ru.atlas.folder".equals(getIntent().getAction())){File folder=new File(settings.getString("widget",local.getPath()));if(folder.isDirectory()){go(folder);return;}}
            Uri u=getIntent().getData();
            if(Intent.ACTION_VIEW.equals(getIntent().getAction())&&u!=null&&"content".equals(u.getScheme())){
                redraw();confirm("Импорт в Атлас","Скопировать выбранный архив в папку приложения?","Импорт",()->importFile(u));return;
            }
            File start=granted()?primaryStorage():null;
            go(start!=null?start:local);
        }
    }
    boolean folder(File f){return root?rootDirs.contains(f.getPath()):f.isDirectory();}
    List<File> volumes(){
        List<File> dirs=new ArrayList<>();dirs.add(local);
        File primary=primaryStorage();
        if(primary==null)return dirs;
        dirs.add(primary);
        if(granted())for(File f:getExternalFilesDirs(null)){
            if(f==null)continue;for(int j=0;j<4&&f!=null;j++)f=f.getParentFile();
            if(f!=null&&!dirs.contains(f))dirs.add(f);
        }
        return dirs;
    }
    void go(File requested){
        if(worker!=null)return;
        if(requested==null){toast("Общая память недоступна");return;}
        File boundary=null;
        if(!root){
            try{
                File actual=requested.getCanonicalFile();
                for(File v:volumes())if(actual.toPath().startsWith(v.getCanonicalFile().toPath())){boundary=v;break;}
            }catch(Exception ex){error(ex);return;}
            if(boundary==null){toast("Откройте каталог через «Хранилища»");return;}
        }else boundary=new File("/");
        File limit=boundary;boolean elevated=root;
        Set<String> folders=new HashSet<>();
        task("Открываю папку",()->{
            List<File> all=elevated?Root.list(requested,folders):new ArrayList<>(Arrays.asList(Ops.list(requested)));
            all.removeIf(f->(!hidden&&f.getName().startsWith("."))||(!elevated&&Files.isSymbolicLink(f.toPath())));
            sort(all,elevated,folders,folderOrder(requested));return all;
        },all->{
            dir=requested;order=folderOrder(requested);tools.watch();base=limit;files=all;rootDirs=folders;searching=false;selected.clear();redraw();list.setSelection(0);offerRetry();
        });
    }
    int folderOrder(File folder){return settings.getInt("order:"+folder.getAbsolutePath(),settings.getInt("order",0));}
    void sort(List<File> all,boolean elevated,Set<String> folders){sort(all,elevated,folders,order);}
    void sort(List<File> all,boolean elevated,Set<String> folders,int mode){
        Comparator<File> cmp=Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER);
        Set<String> dirs=elevated?folders:new HashSet<>();
        if(!elevated){
            Map<File,Long> keys=new HashMap<>();
            for(File f:all){
                if(f.isDirectory())dirs.add(f.getPath());
                if(mode!=0)keys.put(f,mode==1?f.lastModified():f.length());
            }
            if(mode!=0)cmp=Comparator.<File>comparingLong(keys::get).reversed().thenComparing(cmp);
        }
        all.sort(Comparator.<File,Boolean>comparing(f->!dirs.contains(f.getPath())).thenComparing(cmp));
    }
    void redraw(){
        long total=base.getTotalSpace(),free=base.getUsableSpace();
        location.setText(root?"ROOT   /   Файлы":base.equals(local)?"Папка приложения":base.equals(primaryStorage())?"Память устройства":base.getName());
        amount.setText(root?"Запись с подтверждением":Ops.size(free)+" свободно из "+Ops.size(total));
        used.setProgress(total>0?(int)(100*(total-free)/total):0);
        storageAction.setText(root?"Выйти":!granted()?"Доступ":"Сменить");
        storageAction.setOnClickListener(v->{if(root)exitRoot();else if(!granted())permission();else places();});
        path.setText(dir.equals(local)?"Мои файлы":dir.getPath());breadcrumbs();
        tally.setText(!selected.isEmpty()?"Выбрано • "+selected.size():(searching?"Найдено":"Объекты")+"   "+files.size());
        empty.setText(searching?"Ничего не найдено":base.equals(local)?"Здесь пока пусто\n\nИмпортируйте файл или откройте\nпамять устройства через «Доступ»":"В папке пока пусто");
        empty.setVisibility(files.isEmpty()?View.VISIBLE:View.GONE);((View)empty.getParent()).setVisibility(empty.getVisibility());
        adapter.notifyDataSetChanged();footer.removeAllViews();
        if(root){action("Обновить",false,()->go(dir));action("Выйти из root",true,this::exitRoot);}
        else if(!selected.isEmpty()){action("Снять",false,()->{selected.clear();redraw();});action("Действия",false,this::batch);action("Сжать",true,()->compress(new ArrayList<>(selected)));}
        else if(!clipboard.isEmpty()){action("Отмена",false,()->{clipboard.clear();redraw();});action("Вставить  •  "+clipboard.size(),true,this::paste);}
        else{action("Хранилища",false,this::places);action("Импорт",false,this::pick);action("+ Создать",true,this::create);}
    }
    void action(String label,boolean primary,Runnable r){
        if(footer.getChildCount()>0)gap(footer,5);
        TextView item=button(label,primary,r);
        item.setMaxLines(1);
        item.setContentDescription(label);
        if(getResources().getConfiguration().fontScale>1.5f){
            if("Хранилища".equals(label))item.setText("Места");
            if("+ Создать".equals(label))item.setText("Создать");
        }
        item.setPadding(dp(4),dp(6),dp(4),dp(6));
        int maxSize=Math.round(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,14,getResources().getDisplayMetrics()));
        item.setAutoSizeTextTypeUniformWithConfiguration(dp(12),Math.max(dp(14),maxSize),Math.max(1,dp(1)),android.util.TypedValue.COMPLEX_UNIT_PX);
        footer.addView(item,new LinearLayout.LayoutParams(0,dp(50),label.equals("Хранилища")?1.24f:1f));
    }
    void up(){
        if(worker!=null)return;
        if(!selected.isEmpty()){selected.clear();redraw();return;}
        if(searching){go(dir);return;}
        if(dir.equals(base)){if(root)exitRoot();else places();return;}
        go(dir.getParentFile());
    }
    public void navigateBack(){
        if(worker!=null)return;
        if(root||!dir.equals(base)||searching||!selected.isEmpty())up();else finish();
    }
    Set<String> favorites(){return new LinkedHashSet<>(settings.getStringSet("favorites",Collections.emptySet()));}
    void places(){
        if(root){exitRoot();return;}
        List<File> places=volumes();List<String> labels=new ArrayList<>();
        labels.add("Мои файлы • в приложении");
        boolean hasPrimary=places.size()>1;
        if(hasPrimary)labels.add("Память устройства");
        for(int i=2;i<places.size();i++)labels.add("Накопитель • "+places.get(i).getName());
        if(granted())for(String key:new String[]{"Download","DCIM","Documents","Movies","Music","Pictures"}){
            File f=new File(primaryStorage(),key);
            if(f.isDirectory()){places.add(f);labels.add(key);}
        }
        for(String s:favorites()){File f=new File(s);if(f.exists()){places.add(f);labels.add("★   "+f.getName());}}
        choose("Хранилища",labels.toArray(new String[0]),n->{if(n==1&&hasPrimary&&!granted())permission();else go(places.get(n));});
    }
    private SshDesk ssh;
    boolean studioReturn;
    void studio(File file){
        if(root)return;
        Intent intent=new Intent(this,Studio.class);
        if(file!=null)intent.putExtra("source",file.getAbsolutePath());
        startActivityForResult(intent,8091);
    }
    void ssh(){
        if(root)return;
        if(ssh==null)ssh=new SshDesk(this);
        ssh.open();
    }
    static String helpTitle(Context context){
        String name="Атлас";
        try {
            String version=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;
            return TextUtils.isEmpty(version) ? name : name+" "+version;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return name;
        }
    }
    void clean(){
        if(root||worker!=null){toast("Откройте обычную папку после завершения операции");return;}
        startActivityForResult(new Intent(this,CleanActivity.class).putExtra("folder",dir.getPath()),8092);
    }
    void menu(){
        if(root){choose("Root • файлы",new String[]{"Обновить","Скрытые файлы","Выйти из root"},i->{
            if(i==0)go(dir);if(i==1)hidden();if(i==2)exitRoot();
        });return;}
        choose("Атлас",new String[]{"Умная очистка","Flipper Zero","Хранилища",favorites().contains(dir.getPath())?"Убрать из избранного":"Добавить папку в избранное","Выделить всё","Сортировка и вид","Перейти по пути","Корзина","Архивы в этой папке","Root • файлы","Справка","SSTV • Robot, Martin, PD","Две панели","Дубликаты и похожие фото","Карта памяти","Сетевые папки","Защищённая папка","Приложения и APK","Подключиться к серверу","Инструменты и оформление","SSH • терминал и серверы","Студия разработки","SQLite • правка копии","В дороге • Android Auto","Освещение • WLED","Браузеры • Tor и Orbot","Резервная копия файлов","Торренты","Ресурсы Unity","Лаборатория","История и версии файлов","Умные подборки"},index->{if(index==31){collections();return;}if(index==30){FileHistory.hub(this);return;}if(index==29){startActivity(new Intent(this,ru.lab.LabActivity.class));return;}if(index==28){textures(null);return;}if(index==27){startActivity(new Intent(this,ru.torrent.Torrents.class));return;}if(index==0){clean();return;}if(index==1){
                if(worker!=null){toast("Дождитесь завершения операции");return;}
                startActivityForResult(new Intent(this,FlipperActivity.class).putExtra("folder",dir.getPath()),8093);
                return;
            }
            int i=index-2;if(i==24){BackupPlan.menu(this);return;}if(i==23){Lights.browsers(this);return;}if(i==22){Lights.open(this);return;}if(i==21){ru.drive.DriveActivity.launch(this);return;}if(i==20){startActivity(new Intent(this,SqliteViewer.class));return;}if(i==19){studio(null);return;}if(i==18)ssh();if(i==17)tools.hub.show();
            if(i==9)startActivity(new Intent(this,ru.sstv.Sstv.class));
            if(i==10)new Panes(this).show();
            if(i==11)choose("Проверить текущую папку",new String[]{"Все файлы · точные копии","Фото · одинаковые и похожие"},kind->{
                if(kind==0)Analysis.scan(this,true);
                else if(worker==null)startActivityForResult(new Intent(this,CleanActivity.class).putExtra("folder",dir.getPath()).putExtra("photoSearch",true),8092);
            });
            if(i==12)Analysis.scan(this,false);
            if(i==13)Network.menu(this);
            if(i==14)Locker.open(this,null);
            if(i==15)Extra.apps(this);if(i==16)Server.dialog(this,null);
            if(i==0)places();
            if(i==1){Set<String> set=favorites();if(!set.add(dir.getPath()))set.remove(dir.getPath());settings.edit().putStringSet("favorites",set).apply();toast("Избранное обновлено");}
            if(i==2){selected.addAll(files);redraw();}
            if(i==3)viewOptions();
            if(i==4)ask("Абсолютный путь",dir.getPath(),s->go(new File(s)));
            if(i==5)trashMenu();
            if(i==6){files.removeIf(f->f.isDirectory()||!Packs.known(f));searching=true;selected.clear();redraw();}
            if(i==7)enterRoot();
            if(i==8)new ru.tools.FieldDialog(this).setTitle(helpTitle(this))
                .setMessage("Нажмите ⋮ у файла для действий. Удерживайте строку для выделения нескольких объектов.\n\nАрхивы создаются рядом с исходниками. Распаковка выполняется в новую папку. В ZIP с паролем шифруется содержимое файлов, имена остаются видимыми.\n\nИмпорт и «Мои файлы» используют память приложения. При удалении приложения эти копии будут удалены. Корзина хранит объекты рядом с исходными файлами.\n\nБиблиотеки • Libarchive Android 1.1.7, Zip4j 2.11.5.")
                .setPositiveButton("Готово",null).show();
        });
    }
    void hidden(){hidden=!hidden;settings.edit().putBoolean("hidden",hidden).apply();go(dir);}
    void viewOptions(){
        choose("Вид",new String[]{"По имени","Сначала новые","Сначала большие",hidden?"Скрыть файлы с точкой":"Показать скрытые","Обновить","Две панели"},n->{
            if(n==5){new Panes(this).show();return;}
            if(n==3){hidden();return;}
            if(n<3){order=n;settings.edit().putInt("order:"+dir.getAbsolutePath(),order).apply();}
            go(dir);
        });
    }
    static class Filter{
        final String ext;
        final long bytes,days;
        Filter(String query){
            String[] values=query.trim().toLowerCase(Locale.ROOT).split("\\s+");
            if(values.length!=3||!values[0].matches("[a-z0-9]{1,16}")||!values[1].matches("[0-9]{1,9}")||!values[2].matches("[0-9]{1,5}"))
                throw new IllegalArgumentException("Введите расширение, МиБ и дни через пробел");
            ext=values[0];bytes=Long.parseLong(values[1])<<20;days=Long.parseLong(values[2]);
        }
        boolean matches(File f,long now){
            return f.isFile()&&Packs.ext(f).equals(ext)&&f.length()>bytes&&f.lastModified()>=now-days*86400000L;
        }
    }
    void collections(){
        String key="sets:"+dir.getAbsolutePath();
        Set<String> sets=new TreeSet<>(settings.getStringSet(key,Collections.emptySet()));
        List<String> options=new ArrayList<>();options.add("Создать подборку");
        for(String raw:sets){
            Filter filter=new Filter(raw);
            options.add(filter.ext+" • больше "+(filter.bytes>>20)+" МиБ • за "+filter.days+" дн.");
        }
        choose("Подборки • "+dir.getName(),options.toArray(new String[0]),i->{
            if(i==0)ask("Расширение, больше МиБ, за сколько дней","pdf 5 30",s->{
                try{
                    Filter filter=new Filter(s);sets.add(s);settings.edit().putStringSet(key,sets).apply();
                    find("",filter);
                }catch(IllegalArgumentException bad){toast(bad.getMessage());}
            });
            else{
                String raw=new ArrayList<>(sets).get(i-1);
                choose(options.get(i),new String[]{"Открыть","Удалить подборку"},n->{
                    if(n==0)find("",new Filter(raw));
                    else{sets.remove(raw);settings.edit().putStringSet(key,sets).apply();collections();}
                });
            }
        });
    }
    void search(){
        ask(root?"Поиск в текущем каталоге":"Поиск в папке и подпапках","",query->{
            String q=query.toLowerCase(Locale.ROOT);
            if(q.isEmpty()){go(dir);return;}
            if(root){files.removeIf(f->!f.getName().toLowerCase(Locale.ROOT).contains(q));selected.clear();searching=true;redraw();list.setSelection(0);return;}
            find(q,null);
        });
    }
    void find(String q,Filter filter){
            task("Поиск",()->{
                long now=System.currentTimeMillis();
                ArrayList<File> result=new ArrayList<>();ArrayDeque<File> folders=new ArrayDeque<>();folders.add(dir);
                while(!folders.isEmpty()&&result.size()<1000){
                    File d=folders.removeFirst();progress(d.getName());File[] all=d.listFiles();if(all==null)continue;
                    for(File f:all){
                        Ops.check();if(Files.isSymbolicLink(f.toPath())||(!hidden&&f.getName().startsWith(".")))continue;
                        if(f.isDirectory())folders.add(f);
                        if(filter==null?f.getName().toLowerCase(Locale.ROOT).contains(q):filter.matches(f,now))result.add(f);
                        if(result.size()==1000)break;
                    }
                }
                sort(result,false,Collections.emptySet());return result;
            },found->{searching=true;files=found;selected.clear();redraw();list.setSelection(0);if(found.size()==1000)toast("Первые 1000 результатов");});
    }
    void enterRoot(){
        confirm("Root • файлы","Атлас запросит доступ у вашего менеджера root. Можно читать файлы, копировать их в текущую папку и редактировать текст по страницам с выбором кодировки. Каждая запись требует подтверждения.","Запросить",()->{
            task("Ожидание разрешения",()->{
                Root.verify();Set<String> dirs=new HashSet<>();File start=new File("/");
                List<File> result=Root.list(start,dirs);sort(result,true,dirs);
                return (Runnable)()->{
                    previous=dir;dir=base=start;root=true;rootDirs=dirs;files=result;selected.clear();searching=false;
                    if(!hidden)files.removeIf(f->f.getName().startsWith("."));
                    redraw();list.setSelection(0);
                };
            },Runnable::run);
        });
    }
    void exitRoot(){
        root=false;rootDirs.clear();files.clear();selected.clear();dir=base=local;redraw();go(previous==null?local:previous);
    }
    void rootFile(File f){
        choose(f.getName(),new String[]{"Просмотреть текст","Копировать в "+previous,"Редактировать текст","Открыть резервную копию"},i->{
            if(i==1){
                confirm("Копировать файл?",f+"\n\nВ папку "+previous,"Копировать",()->task("Чтение root",()->{
                    File dst=Ops.child(previous,f.getName());Root.export(f,dst);return dst;
                },dst->{toast("Скопировано • "+dst.getName());exitRoot();}));
                return;
            }
            editText(f,false,i);
        });
    }
    void toggle(File f){if(!selected.add(f))selected.remove(f);redraw();}
    void actions(File f){
        if(root){if(folder(f))go(f);else rootFile(f);return;}
        choose(f.getName(),new String[]{"Открыть","Копировать","Переместить","Переименовать","В архив","Поделиться","В корзину","Свойства и SHA-256","Выделить","Копия в защищённую папку","Отправить через провайдера","Загрузить на сервер","Установить APKS","В подборку","Передать в Мост","В автомобильную коллекцию","Текстовый редактор","Определить формат","История и версии"},i->{
            if(i==18){new FileHistory(this,f).show();return;}
            if(i==17){if(f.isFile())inspectKind(f,true);else toast("Выберите файл");return;}
            if(i==16){editText(f,false,-1);return;}
            if(i==15){ru.drive.DriveActivity.addFile(this,f);return;}
            if(i==12||i==14)Plus.send(this,Collections.singletonList(f),i==12);
            if(i==13)Plus.add(this,f);
            if(i==11)Server.dialog(this,f);
            if(i==9)Locker.open(this,f);if(i==10)Network.upload(this,f);
            List<File> one=Collections.singletonList(f);
            if(i==0)open(f);
            if(i==1||i==2)stage(one,i==2);
            if(i==3)ask("Переименовать",f.getName(),n->task("Переименование",()->{Ops.move(f,Ops.child(f.getParentFile(),n));return true;},ok->go(dir)));
            if(i==4)compress(one);
            if(i==5)send(f,true);
            if(i==6)trash(one);
            if(i==7)properties(f);
            if(i==8)toggle(f);
        });
    }
    void batch(){
        List<File> items=new ArrayList<>(selected);
        choose("Выбрано • "+items.size(),new String[]{"Копировать","Переместить","В корзину","Выделить всё","Переименовать по шаблону","Состав резервной копии"},i->{
            if(i==5){BackupPlan.preview(this,items);return;}
            if(i==4)Extra.rename(this,items);
            if(i<2)stage(items,i==1);if(i==2)trash(items);if(i==3){selected.addAll(files);redraw();}
        });
    }
    void stage(List<File> items,boolean move){
        clipboard=new ArrayList<>(items);cut=move;selected.clear();redraw();toast("Выберите папку и нажмите «Вставить»");
    }
    boolean offered;
    SharedPreferences recovery(){return getSharedPreferences("pending_copy",0);}
    void offerRetry(){
        if(offered||root||!recovery().contains("target")||isFinishing()||isDestroyed())return;
        offered=true;
        SharedPreferences journal=recovery();
        String path=journal.getString("target","");
        Set<String> pending=journal.getStringSet("files",Collections.emptySet());
        if(path.isEmpty()||pending.isEmpty())return;
        new ru.tools.FieldDialog(this).setTitle("Незавершённое копирование")
            .setMessage("Объектов в задании • "+pending.size()+"\nКуда • "+path+"\nПовторить с начала для отсутствующих объектов? Существующие файлы останутся без изменений.")
            .setNegativeButton("Позже",null)
            .setNeutralButton("Забыть задание",(d,n)->journal.edit().clear().apply())
            .setPositiveButton("Повторить",(d,n)->{
                File target=new File(path);
                task("Проверяю очередь",()->{
                    if(!target.isDirectory())throw new IOException("Папка назначения недоступна");
                    List<File> retry=new ArrayList<>();
                    for(String name:pending){
                        File src=new File(name);
                        if(new File(target,src.getName()).exists())continue;
                        Ops.regular(src);retry.add(src);
                    }
                    return retry;
                },retry->{
                    if(retry.isEmpty()){journal.edit().clear().apply();toast("Все имена заняты. Сверьте файлы вручную");return;}
                    queue(retry,target,false,()->go(dir));
                });
            }).show();
    }
    void paste(){
        queue(new ArrayList<>(clipboard),dir,cut,()->{clipboard.clear();go(dir);});
    }
    void queue(List<File> jobs,File target,boolean moving,Runnable done){
        if(worker!=null)return;
        paused=false;queueActive=true;
        task(moving?"Очередь перемещения":"Очередь копирования",()->{
            Ops.preflight(jobs,target);
            long[] total={0},bytes={0},start={SystemClock.elapsedRealtime()};
            if(!moving)for(File f:jobs)Packs.visit(f,f.getName(),(file,path)->{if(file.isFile())total[0]+=file.length();},0);
            start[0]=SystemClock.elapsedRealtime();
            int[] index={0};String[] name={""};
            Ops.Meter meter=n->{
                while(paused){
                    try{Thread.sleep(100);start[0]+=100;}catch(InterruptedException e){throw new InterruptedIOException();}
                }
                Ops.check();bytes[0]+=n;
                long now=SystemClock.elapsedRealtime();if(now-lastProgress<150)return;
                long elapsed=now-start[0];
                long eta=bytes[0]==0?0:(long)(Math.max(0,total[0]-bytes[0])*(double)elapsed/bytes[0]/1000);
                progress(index[0]+" / "+jobs.size()+"   "+name[0]+(moving?"":"\n"+Ops.size(bytes[0])+" из "+Ops.size(total[0])+(bytes[0]>0?"  •  ≈ "+eta+" с":"")));
            };
            try{
                Ops.meter.set(meter);
                if(!moving){
                    Set<String> paths=new LinkedHashSet<>();
                    for(File f:jobs)paths.add(f.getAbsolutePath());
                    if(!recovery().edit().putString("target",target.getAbsolutePath()).putStringSet("files",paths).commit())
                        throw new IOException("Не удалось сохранить очередь");
                }
                byte[] copyBuffer=moving?null:new byte[65536];
                for(File f:jobs){
                    index[0]++;name[0]=f.getName();meter.tick(0);
                    Ops.transfer(Collections.singletonList(f),target,moving,s->{name[0]=s;meter.tick(0);},copyBuffer);
                }
                if(!moving)recovery().edit().clear().commit();
                return true;
            }catch(InterruptedIOException cancelled){
                if(!moving&&!isDestroyed())recovery().edit().clear().apply();
                throw cancelled;
            }finally{Ops.meter.remove();}
        },ok->done.run());
    }
    void create(){
        choose("Создать",new String[]{"Папку","Файл","Текстовую заметку"},i->ask(i==0?"Название папки":"Имя файла",i==2?"Заметка.txt":"",s->{
            try{
                File f=Ops.child(dir,s);
                if(i==2){editText(f,true,-1);return;}
                if(!(i==0?f.mkdir():f.createNewFile()))throw new IOException("Не удалось создать объект");go(dir);
            }catch(Exception ex){error(ex);}
        }));
    }
    TextEditor textEditor;
    void editText(File file,boolean create,int rootMode){
        if(textEditor!=null||worker!=null){toast("Дождитесь завершения операции");return;}
        textEditor=new TextEditor(this,file,create,rootMode);
        textEditor.show();
    }
    void open(File f){
        if(folder(f)){go(f);return;}
        if(root){rootFile(f);return;}
        inspectKind(f,false);
    }
    void inspectKind(File f,boolean report){
        task("Определяю формат",()->FileKind.detect(f,getPackageManager()),kind->{
            boolean conflict=FileKind.mismatch(kind,Packs.ext(f));
            if(report||conflict){
                new ru.tools.FieldDialog(this).setTitle(conflict?"Проверьте расширение":"Формат файла")
                    .setMessage(f.getName()+"\nПо содержимому • "+FileKind.label(kind)+"\nНикакие файлы не изменены. Определение формата не проверяет подпись.")
                    .setNegativeButton("Закрыть",null).setPositiveButton("Открыть по имени",(d,i)->openByName(f)).show();
            }else openByName(f);
        });
    }
    void textures(File source){
        Intent i=new Intent(this,ru.unity.TextureActivity.class);
        if(source!=null)i.putExtra("file",source.getAbsolutePath());
        else if(dir!=null&&!root)i.putExtra("folder",dir.getAbsolutePath());
        startActivity(i);
    }
    void openByName(File f){
        if(Packs.ext(f).matches("jar|jad|class|java")){
            String[] javaOptions="java".equals(Packs.ext(f))?new String[]{"Java-центр","Открыть как обычно","Текстовый редактор"}:new String[]{"Java-центр","Открыть как обычно"};
            choose(f.getName(),javaOptions,i->{
                if(i==2){editText(f,false,-1);return;}
                if(i==0)startActivity(new Intent(this,ru.atlas.one.JavaCenter.class).putExtra("import",f.getAbsolutePath()));
                else openStandard(f);
            });return;
        }
        openStandard(f);
    }
    void openStandard(File f){
        if("__data".equals(f.getName())||Arrays.asList("bundle","assets","assetbundle","unity3d","unityfs").contains(Packs.ext(f))){
            textures(f);return;
        }
        if("torrent".equals(Packs.ext(f))){
            try{startActivity(new Intent(this,ru.torrent.Torrents.class).setAction(Intent.ACTION_VIEW)
                .setDataAndType(Share.uri(f),"application/x-bittorrent").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}
            catch(Exception e){error(e);}return;
        }
        if(Packs.ext(f).matches("apks|xapk|apkm")){Plus.send(this,Collections.singletonList(f),true);return;}
        if(f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(db|db3|sqlite|sqlite3|s3db)")){
            startActivity(new Intent(this,SqliteViewer.class).putExtra("source",f.getAbsolutePath()));return;
        }
        if(Packs.known(f)){archive(f);return;}
        if("Фото".equals(ru.tools.Formats.category(f.getName()))){
            ru.tools.Photo.show(this,Uri.fromFile(f),f.getName());return;
        }
        if(f.getName().toLowerCase(Locale.ROOT).endsWith(".wav")){
            choose(f.getName(),new String[]{"Воспроизвести","SSTV • принять изображение"},n->{
                if(n==0)send(f,false);else try{startActivity(new Intent(this,ru.sstv.Sstv.class).setData(Share.uri(f)));}catch(Exception e){error(e);}
            });return;
        }
        if(f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(txt|md|log|csv|json|xml|ini|conf|cfg|yaml|yml|toml|properties|srt|m3u|m3u8|py|pyw|smali|kts|js|css|html|java|kt|cpp|h|c|cs|go|rb|php|rs|sh|sql|gradle|ino|ts)")){
            choose(f.getName(),new String[]{"Текстовый редактор","Открыть в приложении","В Студию • копия"},i->{
                if(i==2){studio(f);return;}
                if(i==0)editText(f,false,-1);
                else send(f,false);
            });
        }else send(f,false);
    }
    void send(File f,boolean share){
        if(!f.isFile()){toast("Сначала упакуйте папку в архив");return;}
        try{
            Uri uri=Share.uri(f);Intent action;
            if(share)action=new Intent(Intent.ACTION_SEND).setType(Share.type(f)).putExtra(Intent.EXTRA_STREAM,uri);
            else action=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,Share.type(f));
            action.setClipData(ClipData.newRawUri(f.getName(),uri));action.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(action,share?"Поделиться":"Открыть с помощью"));
        }catch(Exception ex){error(ex);}
    }
    void properties(File f){
        task("Свойства",()->{
            long[] totals={0,0};
            Packs.visit(f,f.getName(),(x,path)->{if(x.isFile()){totals[0]++;totals[1]+=x.length();}},0);
            String hash="";
            if(f.isFile()){
                java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");
                try(InputStream in=new FileInputStream(f)){
                    byte[] data=new byte[65536];int n;while((n=in.read(data))!=-1){Ops.check();digest.update(data,0,n);}
                }
                StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
                hash=hex.toString();
            }
            return new String[]{f.getName(),f.getPath(),Ops.size(totals[1]),Long.toString(totals[0]),hash};
        },data->{
            LinearLayout box=ru.tools.Fields.body(this);
            ru.tools.Fields.detail(box,"Название",data[0]);ru.tools.Fields.detail(box,"Путь",data[1]);
            ru.tools.Fields.detail(box,"Размер",data[2]);ru.tools.Fields.detail(box,"Файлов",data[3]);
            if(!data[4].isEmpty()){
                box.addView(ru.tools.Fields.heading(this,"Контрольная сумма"));
                ru.tools.Fields.detail(box,"SHA-256",data[4]);
            }
            String report=data[1]+"\n\n"+data[2]+"  •  "+data[3]+" файл(ов)"+(data[4].isEmpty()?"":"\n\nSHA-256\n"+data[4]);
            new ru.tools.FieldDialog(this).setTitle("Свойства").setView(box).setPositiveButton("Готово",null)
                .setNeutralButton("Копировать",(d,n)->getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Атлас",report))).show();
        });
    }
    void pick(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),1);}
        catch(Exception e){toast("Системный выбор файлов недоступен");}
    }
    protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);if(code==8092||code==8093){if(!root)go(dir);return;}if(code==8091){studioReturn=result==RESULT_OK;return;}if(code==738){if(ssh!=null&&result==RESULT_OK&&data!=null)ssh.attach(data.getData());return;}if(!root&&tools.hub.result(code,result,data))return;
        if(code==30&&result==RESULT_OK&&data!=null&&data.getData()!=null&&!root)Network.attach(this,data);
        if(code==1&&result==RESULT_OK&&data!=null&&data.getData()!=null&&!root)importFile(data.getData());
    }
    void importFile(Uri u){
        if(!"content".equals(u.getScheme())){toast("Нужен документ Android");return;}
        task("Импорт",()->{
            String name="Импорт";
            try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
                if(c!=null&&c.moveToFirst()&&!c.isNull(0))name=Ops.name(c.getString(0));
            }
            File f=new File(dir,name);int counter=1;
            while(f.exists()||Files.isSymbolicLink(f.toPath()))f=new File(dir,(counter++)+"-"+name);
            File temp=File.createTempFile(".atlas-",".part",dir);
            try{
                try(InputStream in=getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(temp)){
                    if(in==null)throw new IOException("Документ недоступен");
                    Ops.pipe(in,out,Math.max(0,dir.getUsableSpace()-(16L<<20)));
                }
                Ops.move(temp,f);return f;
            }finally{temp.delete();}
        },f->{go(dir);toast("Импортировано • "+f.getName());if(Packs.known(f))archive(f);});
    }
    void trash(List<File> items){trash(items,null);}
    void trash(List<File> items,File retained){
        confirm("Переместить в корзину?","Объектов • "+items.size()+"\nКорзина сохранится в скрытых папках рядом с исходниками.","Переместить",()->task("Перемещение",()->{
            TrashStore store=new TrashStore(settings);
            for(File f:items){
                Ops.check();
                if(TrashStore.inTrash(f))throw new IOException("Используйте меню корзины");
                ru.atlas.one.AutoVersions.beforeTrash(this,f);
                store.move(f,()->{if(retained!=null)Ops.verify(retained,f);});
            }
            return true;
        },ok->go(dir)));
    }
    void trashMenu(){new TrashStore(settings).menu(this);}
    void compress(List<File> items){
        if(items.isEmpty())return;
        LinearLayout fields=box(false);fields.setPadding(dp(20),dp(10),dp(20),0);
        EditText name=field("Название",items.size()==1?items.get(0).getName():"Архив");
        fields.addView(name,FULL,AUTO);
        Spinner format=ru.tools.Fields.spinner(this);ru.tools.Fields.label(format,"Формат");
        format.setAdapter(new ArrayAdapter<>(format.getContext(),ru.atlas.one.R.layout.field_choice,new String[]{"ZIP","7z","TAR","TAR.GZ","TAR.XZ","TAR.BZ2","TAR.LZ4","TAR.ZST"}));
        fields.addView(format,FULL,dp(54));
        EditText pass=field("Пароль ZIP • необязательно","");pass.setInputType(129);pass.setSaveEnabled(false);
        TextView zipHeader=ru.tools.Fields.heading(this,"Параметры ZIP");fields.addView(zipHeader);ru.tools.Fields.label(pass,"Пароль");pass.setHint("Необязательно");fields.addView(pass,FULL,AUTO);
        EditText volume=field("Размер тома в МиБ • необязательно","");ru.tools.Fields.label(volume,"Том, МиБ");volume.setHint("Необязательно");volume.setInputType(2);fields.addView(volume);
        TextView note=text("AES-256 для содержимого файлов. Имена видны.",13,DIM);fields.addView(note);
        format.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int i,long id){pass.setVisibility(i==0?View.VISIBLE:View.GONE);zipHeader.setVisibility(pass.getVisibility());note.setVisibility(pass.getVisibility());volume.setVisibility(pass.getVisibility());}
            public void onNothingSelected(AdapterView<?> a){}
        });
        AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle("Создание архива").setView(fields).setPositiveButton("Сжать",null).setNegativeButton("Отмена",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                int type=format.getSelectedItemPosition();String s=Ops.name(name.getText().toString().trim());
                if(!s.toLowerCase(Locale.ROOT).endsWith(Packs.EXT[type]))s+=Packs.EXT[type];
                if(type==0&&volume.length()>0&&!volume.getText().toString().matches("[1-9][0-9]{0,4}")){volume.setError("1–99999 МиБ");return;}
                long split=type==0&&volume.length()>0?Long.parseLong(volume.getText().toString())<<20:0;
                File dest=Ops.child(dir,split>0?s+".parts":s);
                char[] password=type==0&&pass.length()>0?pass.getText().toString().toCharArray():null;
                pass.getText().clear();dialog.dismiss();
                task("Создание архива",()->{
                    try{Packs.pack(items,dest,type,password,this::progress,split);return true;}
                    finally{if(password!=null)Arrays.fill(password,'\0');}
                },ok->{toast("Создан • "+dest.getName());go(dir);});
            }catch(IOException e){name.setError(e.getMessage());}
        });
    }
    void archive(File f){
        choose(f.getName(),new String[]{"Просмотреть содержимое","Извлечь всё","Открыть с паролем","Извлечь с паролем","Поделиться архивом","Проверить целостность","Изменить копию ZIP"},i->{
            if(i==6){Extra.edit(this,f);return;}
            if(i==5){
                EditText key=field("Пароль, если требуется","");key.setInputType(129);
                new ru.tools.FieldDialog(this).setTitle("Проверить без извлечения").setView(key).setNegativeButton("Отмена",null)
                    .setPositiveButton("Проверить",(d,n)->{
                        char[] pass=key.length()==0?null:key.getText().toString().toCharArray();key.setText("");
                        task("Проверка",()->{try{Packs.verify(f,pass,this::progress);return true;}finally{if(pass!=null)Arrays.fill(pass,(char)0);}},ok->toast("При чтении ошибок не обнаружено"));
                    }).show();return;
            }
            if(i==4){send(f,true);return;}
            if(i<2){readArchive(f,i==0,null,null);return;}
            EditText input=field("Пароль","");input.setInputType(129);input.setSaveEnabled(false);
            AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle("Пароль архива").setView(input).setNegativeButton("Отмена",null)
                .setPositiveButton("Далее",(d,n)->{
                    char[] password=input.getText().toString().toCharArray();input.getText().clear();
                    readArchive(f,i==2,null,password);
                }).create();
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
        });
    }
    void readArchive(File src,boolean browse,String single,char[] pass){
        if(!browse){
            String folder=src.getName().replaceFirst("(?i)(\\.tar)?\\.[^.]+$","");
            if(folder.isEmpty())folder="Распаковано";
            String chosen=folder;int i=1;
            while(new File(dir,chosen).exists())chosen=folder+" ("+(i++)+")";
            String proposed=chosen;
            task("Расчёт объёма",()->Packs.estimate(Packs.unpack(src,null,null,pass,this::progress),single,dir.getUsableSpace()),
                details->ask("Извлечь в новую папку\n"+details,proposed,s->{
                try{
                    File dest=Ops.child(dir,s);
                    task("Извлечение",()->{
                        try{Packs.unpack(src,dest,single,pass,this::progress);return dest;}
                        finally{if(pass!=null)Arrays.fill(pass,'\0');}
                    },this::go);
                }catch(IOException ex){error(ex);}
            }));return;
        }
        task("Чтение архива",()->Packs.unpack(src,null,null,pass,this::progress),entries->{
            LinearLayout layout=box(false);
            EditText query=field("Найти в архиве","");ru.tools.Fields.label(query,"Поиск");layout.addView(query,FULL,AUTO);
            ArrayAdapter<Packs.Entry> rows=new ArrayAdapter<>(new android.view.ContextThemeWrapper(this,ru.atlas.one.R.style.FieldSheet),android.R.layout.simple_list_item_1,new ArrayList<>(entries));
            ListView content=new ListView(this);content.setAdapter(rows);layout.addView(content,FULL,dp(330));
            query.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int n,int m){}
                public void afterTextChanged(Editable e){rows.getFilter().filter(e);}
                public void onTextChanged(CharSequence s,int start,int n,int m){}
            });
            AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle("В архиве • "+entries.size()).setView(layout)
                .setPositiveButton("Извлечь всё",(d,i)->readArchive(src,false,null,pass))
                .setNegativeButton("Закрыть",null).show();
            content.setOnItemClickListener((a,v,i,id)->{
                Packs.Entry e=rows.getItem(i);
                if(e.folder){query.setText(e.path);return;}
                dialog.dismiss();readArchive(src,false,e.path,pass);
            });
        });
    }
}
