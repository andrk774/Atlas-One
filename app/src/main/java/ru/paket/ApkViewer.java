package ru.paket;

import android.content.pm.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import ru.atlas.one.R;

public final class ApkViewer extends Base {
    private final ExecutorService reader=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ArrayDeque<Page> stack=new ArrayDeque<>();
    private File temporary;
    private boolean exported;
    private int serial;
    private Future<?> task;
    private String headline="Приложение Android";
    private TextView title;
    private LinearLayout content;
    private EditText query;
    private ListView listing;
    boolean loading;
    ApkIndex apk;

    static final class Page {
        final String type,name,file;
        final ApkTree tree=new ApkTree();
        String filter="";
        boolean javaMode;
        String javaCode;
        boolean draft;
        int scroll;
        Page(String type,String name,String file){this.type=type;this.name=name;this.file=file;}
    }
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        title=screen("Просмотр APK","",0xff8ae5cc,false);
        title.setTextSize(23);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);
        space(body,10);content=box(false);body.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        Uri uri=getIntent().getData();
        String pkg=getIntent().getStringExtra("package");int part=getIntent().getIntExtra("part",0);
        read(()->open(uri,pkg,part),index->{apk=index;home();});
    }
    private ApkIndex open(Uri uri,String pkg,int part)throws Exception{
        File file;
        if(uri!=null&&"content".equals(uri.getScheme())){
            file=temporary=File.createTempFile("viewer-",".apk",getCacheDir());
            long space=ApkSize.staging(getCacheDir().getUsableSpace(),false);
            try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
                if(in==null)throw new IOException("Файл недоступен");
                byte[] buffer=new byte[65536];int n;long size=0;
                while((n=in.read(buffer))!=-1){
                    ApkIndex.alive();size+=n;
                    if(size>ApkSize.MAX)throw new IOException("Открывайте отдельный APK до 3 ГиБ");
                    if(size>space)throw new IOException("Для временной копии APK недостаточно места");
                    out.write(buffer,0,n);
                }
            }
        }else if(pkg!=null){
            file=Main.files(getPackageManager().getApplicationInfo(pkg,0)).get(part);
        }else throw new IOException("Выберите APK");
        ApkIndex result=new ApkIndex(file);
        try{
            PackageInfo info=result.compiledManifest()?getPackageManager().getPackageArchiveInfo(file.getPath(),0):null;
            if(info!=null)headline=info.packageName;
            else if(pkg!=null)headline=pkg;
        }catch(RuntimeException ignored){/* Split APKs may not have standalone metadata. */}
        return result;
    }
    private void cancel(){
        ++serial;if(task!=null)task.cancel(true);task=null;loading=false;
    }
    @Override protected void onDestroy(){
        cancel();main.removeCallbacksAndMessages(null);
        // Cleanup runs after any pending read, including a cancelled file copy.
        reader.execute(()->{if(temporary!=null)temporary.delete();if(ready!=null)ready.delete();});
        reader.shutdown();super.onDestroy();
    }
    private <T> void read(Work<T> work,Consumer<T> render){
        cancel();int id=serial;loading=true;content.removeAllViews();
        String status=writing?"Сохранение и проверка…":"Чтение файла…";
        if(!writing&&!stack.isEmpty()){
            Page current=stack.peek();
            if(current.javaMode)status="JADX восстанавливает код Java…";
            if("build".equals(current.type))status="Сборка и проверка подписи…";
        }
        content.addView(label(status,15,dim));content.addView(new ProgressBar(this));
        task=reader.submit(()->{
            try{
                T data=work.run();
                main.post(()->{if(id==serial){loading=false;content.removeAllViews();render.accept(data);}});
            }catch(Exception|AssertionError|LinkageError|StackOverflowError|OutOfMemoryError failure){
                String msg=failure instanceof IOException&&failure.getMessage()!=null?failure.getMessage():
                    failure instanceof OutOfMemoryError?"Недостаточно памяти для просмотра":"Не удалось прочитать файл или формат не поддерживается";
                main.post(()->{if(id==serial){
                    loading=false;writing=false;content.removeAllViews();TextView error=label(msg,16,white);error.setTag("error");content.addView(error);
                    space(content,16);if(stack.peek()!=null&&stack.peek().type.equals("code")&&stack.peek().javaMode)
                        content.addView(button("Открыть Smali",false,()->showLanguage(stack.peek(),false)));
                    content.addView(button("Назад",true,this::onBackPressed));
                }});
            }
        });
    }
    private void card(LinearLayout column,int icon,String tag,String name,String sub,int tone,boolean enabled,Runnable action){
        LinearLayout line=box(true);line.setTag(tag);line.setPadding(dp(14),dp(13),dp(12),dp(13));
        line.setBackground(ru.tools.StudioUI.action(line,card,tone,dp(19)));
        ImageView image=new ImageView(this);image.setImageResource(icon);image.setColorFilter(tone);
        image.setPadding(dp(9),dp(9),dp(9),dp(9));image.setBackground(fill(0xff263347,14));
        line.addView(image,dp(40),dp(40));space(line,12);
        LinearLayout text=box(false);TextView head=label(name,16,white);head.setTypeface(Typeface.DEFAULT_BOLD);
        text.addView(head);text.addView(label(sub,13,dim));flex(line,text);
        if(enabled)line.addView(label("›",23,tone));
        line.setFocusable(enabled);line.setOnClickListener(v->action.run());line.setEnabled(enabled);if(!enabled)line.setAlpha(.62f);
        column.addView(line,-1,-2);space(column,9);
    }
    private void home(){
        title.setText("Просмотр APK");content.removeAllViews();listing=null;query=null;
        ScrollView scroll=new ScrollView(this);LinearLayout column=box(false);
        scroll.addView(column);content.addView(scroll,-1,-1);
        TextView info=label(headline,19,accent);info.setTypeface(Typeface.DEFAULT_BOLD);info.setMaxLines(3);
        info.setEllipsize(TextUtils.TruncateAt.END);column.addView(info);
        column.addView(label(size(apk.source.length())+(temporary==null?"   ·   Только чтение":"   ·   Локальная копия"),14,dim));space(column,17);
        if(temporary!=null)card(column,R.drawable.one_lab,"workshop","Мастерская APK",
            project!=null&&project.count()>0?"Правок в черновике  ·  "+project.count():"Изменить и собрать копию",0xff85e9d0,true,()->push("project","Мастерская APK",""));
        card(column,R.drawable.bt_paper,"manifest","Манифест","AndroidManifest.xml",accent,true,()->push("entry","AndroidManifest.xml","AndroidManifest.xml"));
        card(column,R.drawable.bt_folder,"resources","Ресурсы","res, assets и таблица  ·  "+apk.res.size(),0xff99c7ff,!apk.res.isEmpty(),()->push("res","Ресурсы",""));
        card(column,R.drawable.one_lab,"dex","DEX, Java и Smali","JADX  ·  Файлов DEX  ·  "+apk.dex.size(),0xffc9afff,!apk.dex.isEmpty(),()->push("dex","Файлы DEX",""));
        card(column,R.drawable.one_box,"entries","Все файлы","Внутри APK  ·  "+apk.entries.size(),0xffffc58c,true,()->push("all","Все файлы",""));
        card(column,R.drawable.bt_sliders,"compare","Версия и подпись","Сравнить с установленной",accent,true,()->push("compare","Сравнение APK",""));
        card(column,R.drawable.one_box,"size-report","Размер компонентов","DEX, ресурсы и библиотеки",accent,true,()->push("sizes","Состав APK",""));
        card(column,R.drawable.bt_paper,"strings-report","Языки приложения","Заполненные и отсутствующие строки",accent,apk.sizes.containsKey("resources.arsc"),()->push("locales","Локализация",""));
        card(column,R.drawable.one_lab,"build-info","Карточка сборки","SHA-256 и локальный сертификат",accent,true,()->push("identity","Сборка копии",""));
        column.addView(label("Файлы открываются локально. Код приложения не запускается.",14,dim));
    }
    private String size(long n){
        if(n<1024)return n+" Б";
        return n>=1048576?String.format(Locale.getDefault(),"%.1f МиБ",n/1048576.0):String.format(Locale.getDefault(),"%.1f КиБ",n/1024.0);
    }
    private void push(String type,String name,String file){
        if(listing!=null&&!stack.isEmpty())stack.peek().scroll=listing.getFirstVisiblePosition();
        stack.push(new Page(type,name,file));display();
    }
    @Override public void navigateBack(){
        if(writing){toast("Идёт запись файла");return;}
        boolean unsaved=editing!=null&&!before.equals(editing.getText().toString());
        if(unsaved||(stack.isEmpty()&&project!=null&&(project.count()>0&&!exported||project.pendingName!=null||project.hasUnfinished()||project.hasSnapshot()))){
            new ru.tools.FieldDialog(this).setTitle(unsaved?"Отменить ввод?":"Закрыть проект?")
                .setMessage(unsaved?"Последний ввод не попадёт в черновик.":"Несохранённые правки будут потеряны.")
                .setNegativeButton("Остаться",null).setPositiveButton("Выйти",(d,n)->goBack()).show();
            return;
        }
        goBack();
    }
    private void goBack(){
        editing=null;cancel();if(stack.isEmpty()){finish();return;}
        Page last=stack.pop();
        if(last.type.equals("build"))reader.execute(()->{if(ready!=null){ready.delete();ready=null;}});
        if(!stack.isEmpty()&&stack.peek().type.equals("changes")&&project.count()==0)stack.pop();
        if(stack.isEmpty())home();else display();
    }
    private void display(){
        listing=null;query=null;Page p=stack.peek();title.setText(p.name);
        switch(p.type){
            case "sizes":read(()->ApkReview.sizeReport(apk.source),s->lines(p,s));break;
            case "locales":read(()->ApkReview.locales(apk),s->lines(p,s));break;
            case "identity":read(()->ApkReview.buildCard(apk.source)+(project==null?"":"\nПравок • "+project.count()+"\nSHA-256 правок\n"+project.changeDigest()),s->{p.javaCode=s;lines(p,s);});break;
            case "all":rows(p,apk.entries,false);break;
            case "res":rows(p,apk.res,false);break;
            case "dex":rows(p,apk.dex,false);break;
            case "classes":read(()->apk.classes(p.file),names->rows(p,names,false));break;
            case "code":
                read(()->{
                    String draft=project==null?null:project.draftCode(p.file,p.name,p.javaMode);
                    p.draft=draft!=null;
                    if(draft!=null)return draft;
                    return p.javaMode?JavaPreview.read(apk,p.file,p.name,getCacheDir()):apk.smali(p.file,p.name);
                },s->{
                    p.javaCode=s;lines(p,p.javaMode&&!p.draft?ApkReview.partial(s):s);
                });break;
            case "prepare":
                read(()->{
                    ApkProject active=project==null?new ApkProject(apk):project;
                    String key=ManifestEditor.PATH.equals(p.file)?p.file:active.code(p.file,p.name,p.javaMode,getCacheDir());
                    if(p.javaCode!=null)active.rememberOriginal(key,p.javaCode);
                    return new AbstractMap.SimpleImmutableEntry<>(active,key);
                },result->{
                    project=result.getKey();stack.pop();
                    push("edit",editorTitle(result.getValue()),result.getValue());
                });break;
            case "project":
                if(project==null)read(()->new ApkProject(apk),result->{project=result;rows(p,result.files,false);});
                else rows(p,project.files,false);
                break;
            case "changes":rows(p,project.changes(),false);break;
            case "edit":read(()->project.text(p.file),s->{
                editor(p,s);
                if(p.javaCode!=null)editing.setText(p.javaCode);
            });break;
            case "build":build();break;
            case "compare":read(()->Main.compare(getPackageManager(),apk.source),s->lines(p,s));break;
            default:read(()->preview(p.file),data->{
                if(data instanceof Bitmap){
                    Bitmap bmp=(Bitmap)data;
                    content.addView(label(bmp.getWidth()+" × "+bmp.getHeight()+"  ·  Предпросмотр",14,dim));
                    ImageView picture=new ImageView(this);picture.setContentDescription(p.name);
                    picture.setScaleType(ImageView.ScaleType.FIT_CENTER);picture.setImageBitmap(bmp);
                    content.addView(picture,-1,-1);
                }else lines(p,(String)data);
            });
        }
    }
    private Object preview(String file)throws Exception{
        String lower=file.toLowerCase(Locale.ROOT);
        if(ManifestEditor.PATH.equals(file)&&project!=null&&project.changed(file))return project.text(file);
        if(file.equals("resources.arsc"))return apk.resources();
        if(lower.endsWith(".xml"))return apk.xml(file);
        if(lower.matches(".*\\.(png|jpe?g|webp|gif|bmp)")){
            byte[] data=apk.bytes(file,16<<20);
            BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
            BitmapFactory.decodeByteArray(data,0,data.length,o);
            if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Неизвестный формат изображения");
            o.inJustDecodeBounds=false;o.inSampleSize=1;
            while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1280)o.inSampleSize*=2;
            Bitmap img=BitmapFactory.decodeByteArray(data,0,data.length,o);
            if(img==null)throw new IOException("Не удалось прочитать изображение");return img;
        }
        int n=(int)Math.min(512*1024L,apk.sizes.get(file));
        byte[] raw=new byte[n];
        try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(apk.source);
            DataInputStream input=new DataInputStream(z.getInputStream(z.getEntry(file)))){input.readFully(raw);}
        String text=null;
        try{text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(raw)).toString();}
        catch(java.nio.charset.CharacterCodingException binary){}
        if(text!=null&&text.indexOf(0)<0)return text+(apk.sizes.get(file)>n?ApkIndex.MORE:"");
        StringBuilder hex=new StringBuilder("Байты в шестнадцатеричном виде\n");
        for(int k=0;k<Math.min(4096,n);k++){
            int x=raw[k]&255;hex.append(Character.forDigit(x>>4,16)).append(Character.forDigit(x&15,16)).append(k%8==7?'\n':' ');
        }
        return hex.toString()+(apk.sizes.get(file)>4096?ApkIndex.MORE:"");
    }
    private void lines(Page p,String text){
        ArrayList<String> rows=new ArrayList<>();int start=0;
        for(int i=0;i<text.length();i++){
            if(text.charAt(i)=='\n'||i-start>=2048){
                if(rows.size()>=50000){rows.add(ApkIndex.MORE);start=text.length();break;}
                boolean end=text.charAt(i)=='\n';
                rows.add(text.substring(start,i));start=end?i+1:i;
            }
        }
        if(start<text.length())rows.add(text.substring(start));
        rows(p,rows,true);
    }
    private void rows(Page p,List<String> source,boolean text){
        content.removeAllViews();
        boolean workshop=p.type.equals("project")||p.type.equals("changes");
        boolean folders=p.type.equals("all")||p.type.equals("res");
        if(folders)content.addView(action(p.tree.active?"Показать списком":"Показать по папкам","tree",false,()->{
            p.tree.active=!p.tree.active;p.scroll=0;p.tree.scroll=0;rows(p,source,false);
        }),-1,-2);
        if(p.type.equals("entry")&&ManifestEditor.PATH.equals(p.file)&&apk.sizes.containsKey("resources.arsc"))
            content.addView(action("Источники значений","sources",false,()->references(String.join("\n",source))),-1,-2);
        if(p.type.equals("identity"))content.addView(action("Сохранить карточку","saveIdentity",false,()->{
            pendingJava=p.javaCode;
            if(!choose(EXPORT_CARD,"Atlas-build.txt","text/plain"))pendingJava=null;
        }),-1,-2);
        if(workshop)projectBar(p);
        if(p.type.equals("code"))code(p,p.javaCode);
        if(temporary!=null&&(p.type.equals("code")||p.type.equals("entry")&&ManifestEditor.PATH.equals(p.file))){
            boolean xml=ManifestEditor.PATH.equals(p.file);
            boolean modified=xml?project!=null&&project.changed(p.file):p.draft;
            int count=project==null?0:project.count();
            LinearLayout tools=box(true);
            flex(tools,action("Изменить "+(xml?"XML":p.javaMode?"Java":"Smali"),"editSource",true,()->{
                p.scroll=listing.getFirstVisiblePosition();
                Page next=new Page("prepare",p.name,p.file);next.javaMode=p.javaMode;
                if(!xml&&!modified)next.javaCode=p.javaCode;
                stack.push(next);display();
            }));
            space(tools,8);
            flex(tools,action(count==0?"Мастерская":"Правки · "+count,"openProject",false,
                ()->push("project","Мастерская APK","")));
            content.addView(tools,-1,-2);
            if(modified)content.addView(label("Черновик · до сборки хранится в памяти",12,accent));
            else if(!xml&&project!=null&&project.draftCode(p.file,p.name,!p.javaMode)!=null)
                content.addView(label("Оригинал · есть правка в другом языке",12,dim));
        }
        EditText search=query=new EditText(this);
        search.setTag("search");search.setTextColor(white);search.setHintTextColor(dim);search.setSingleLine();
        search.setHint(text?"Поиск по строкам":workshop?"Имя или начало строки":p.type.equals("classes")?"Пакет или класс":"Поиск по имени");
        search.setBackground(fill(card,15));search.setTextSize(16);search.setMinHeight(dp(48));
        search.setPadding(dp(14),dp(9),dp(14),dp(9));search.setText(p.filter);ru.tools.Fields.search(search);content.addView(search,-1,-2);
        TextView count=label("",13,accent);content.addView(count,-1,-2);
        ListView list=listing=new ListView(this);list.setTag("list");list.setDividerHeight(text?0:1);
        content.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        class Rows extends BaseAdapter {
            List<String> shown=source;
            public int getCount(){return shown.size();}
            public String getItem(int i){return shown.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View view,ViewGroup parent){
                TextView row=(TextView)view;
                if(row==null){
                    row=label("",text?13:15,white);row.setMinHeight(dp(text?21:52));row.setPadding(dp(7),dp(text?2:9),dp(7),dp(text?2:9));
                    if(text){row.setTypeface(Typeface.MONOSPACE);row.setTextIsSelectable(true);}
                }
                String name=getItem(i);
                boolean cls=p.type.equals("classes");
                String note=!text&&!cls&&apk.sizes.containsKey(name)?"\n"+size(apk.sizes.get(name)):"";
                if(workshop){
                    String shownName=entryName(name);
                    if(name.startsWith("string/")){
                        String snippet=project.preview(name);
                        note=snippet.isEmpty()?"":"\n"+snippet;
                    }
                    String full=(project.changed(name)?"●  ":"")+shownName+note;
                    SpannableString styled=new SpannableString(full);
                    if(!note.isEmpty())styled.setSpan(new android.text.style.ForegroundColorSpan(dim),full.length()-note.length(),full.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    row.setText(styled);
                }else row.setText((p.tree.active&&p.filter.trim().isEmpty()?p.tree.label(name):name)+note);
                row.setTextColor((workshop&&project.changed(name))?accent:text&&(name.trim().startsWith(".")||name.trim().startsWith("<"))?accent:white);
                row.setBackgroundColor(i%2==0?0xff141c29:bg);
                return row;
            }
            void apply(List<String> values,int pos){
                shown=values;notifyDataSetChanged();count.setText(values.isEmpty()?(workshop&&source.isEmpty()?"Нет доступных для правки записей":"Нет совпадений"):"Показано  "+values.size()+"  из  "+source.size());
                list.setSelection(pos);loading=false;
            }
            void filter(String pattern,int pos){
                cancel();int id=serial;p.filter=pattern;String needle=pattern.trim().toLowerCase(Locale.ROOT);
                if(needle.isEmpty()&&!p.tree.active){apply(source,pos);return;}
                if(needle.isEmpty()){
                    loading=true;count.setText("Чтение папок…");
                    task=reader.submit(()->{
                        List<String> tree=p.tree.rows(source);
                        main.post(()->{if(id==serial)apply(tree,pos);});
                    });
                    return;
                }
                loading=true;count.setText("Поиск…");
                task=reader.submit(()->{
                    List<String> found=new ArrayList<>();
                    for(String s:source){
                        if(Thread.currentThread().isInterrupted())return;
                        if((s.toLowerCase(Locale.ROOT).contains(needle)||workshop&&s.startsWith("string/")&&project.preview(s).toLowerCase(Locale.ROOT).contains(needle)))found.add(s);
                    }
                    main.post(()->{if(id==serial)apply(found,pos);});
                });
            }
        }
        Rows data=new Rows();list.setAdapter(data);data.filter(p.filter,p.scroll);
        if(!text)list.setOnItemClickListener((parent,v,i,id)->{
            if(loading||i>=data.getCount())return;
            String n=data.getItem(i);
            if(p.tree.active&&n.endsWith("/")){
                p.tree.toggle(n);data.filter("",list.getFirstVisiblePosition());return;
            }
            if(workshop)push("edit",editorTitle(n),n);
            else if(p.type.equals("classes"))push("code",n,p.file);
            else if(n.endsWith(".dex"))push("classes",n,n);
            else push("entry",n,n);
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                if(search!=query)return;
                if(p.filter.isEmpty()&&p.tree.active)p.tree.scroll=list.getFirstVisiblePosition();
                data.filter(s.toString(),s.length()==0&&p.tree.active?p.tree.scroll:0);
            }
        });
    }
    private void references(String xml){
        if(writing)return;
        List<String> refs=ManifestEditor.references(xml);
        if(refs.isEmpty()){toast("Нет ссылок на строки");return;}
        job(()->new ResourceStrings(apk.bytes("resources.arsc",24<<20)),table->{
            List<String> names=new ArrayList<>();List<String> keys=new ArrayList<>();
            for(String id:refs){
                String name=table.names.get(id.toLowerCase(Locale.ROOT));
                if(name!=null||id.startsWith("@string/")){
                    keys.add(id);names.add(name==null?id:id+" • "+name);
                }
            }
            if(keys.isEmpty()){toast("Нет ссылок на простые строки в таблице APK");return;}
            menu("Строки исходного APK",names.toArray(new String[0]),i->job(()->table.resolve(keys.get(i)),values->{
                if(values.isEmpty()){toast("Ресурс не найден");return;}
                List<String> langs=new ArrayList<>(values.keySet());
                menu("Язык • "+names.get(i),langs.toArray(new String[0]),j->new ru.tools.FieldDialog(this)
                    .setTitle("Значение из resources.arsc").setMessage(ManifestEditor.source(names.get(i),langs.get(j),values))
                    .setPositiveButton("Закрыть",null).show());
            }));
        });
    }
    private ApkProject project;
    private volatile File ready;
    private boolean writing;
    private EditText editing;
    private String before;
    private String pendingJava;
    private static final int EXPORT_APK=183,EXPORT_JAVA=184,EXPORT_CARD=185;
    private TextView action(String name,String tag,boolean primary,Runnable callback){
        TextView view=button(name,primary,callback);view.setTag(tag);return view;
    }
    private void code(Page p,String source){
        LinearLayout bar=box(true);
        flex(bar,action("Smali","smali",!p.javaMode,()->showLanguage(p,false)));
        space(bar,8);flex(bar,action("Java · JADX","java",p.javaMode,()->showLanguage(p,true)));
        content.addView(bar,-1,-2);
        if(p.javaMode){
            TextView export=action("Сохранить .java","exportJava",false,()->{
                pendingJava=source;
                String simple=p.name.substring(p.name.lastIndexOf('.')+1).split("\\$",2)[0];
                if(!choose(EXPORT_JAVA,simple.replaceAll("[^a-zA-Z0-9_]","_")+".java","text/plain"))pendingJava=null;
            });
            space(content,7);
            if(source.endsWith(ApkIndex.MORE)){
                export.setText("Код показан частично");
                export.setEnabled(false);
            }
            content.addView(export,-1,-2);
            content.addView(label("JADX восстанавливает код приблизительно.",12,dim));
        }else space(content,9);
    }
    private void showLanguage(Page p,boolean javaMode){
        if(p.javaMode==javaMode)return;
        p.javaMode=javaMode;p.filter="";p.scroll=0;display();
    }
    private void snapshots(){
        if(loading||writing)return;
        String[] options={"Сохранить снимок текущих правок","Вернуть последнюю успешную сборку или оригинал","Вернуть ручной снимок",
            "Обменять с отложенным черновиком","Открыть отложенный ввод"};
        menu("Снимки до закрытия проекта",options,n->{
            if(n==0){project.saveSnapshot();toast("Снимок сохранён в этом сеансе");return;}
            if(n==4){
                if(project.pendingName==null){toast("Нет отложенного ввода");return;}
                Page page=new Page("edit",editorTitle(project.pendingName),project.pendingName);
                page.javaCode=project.pendingText;stack.push(page);display();return;
            }
            if(n==2&&!project.hasSnapshot()||n==3&&!project.hasUnfinished()){toast("Нет такого снимка");return;}
            new ru.tools.FieldDialog(this).setTitle(options[n])
                .setMessage("Текущие правки станут отложенным черновиком и заменят предыдущий отложенный черновик. Исходный APK не изменится.")
                .setNegativeButton("Отмена",null).setPositiveButton("Восстановить",(d,i)->{
                    try{project.restore(n-1);exported=false;display();}
                    catch(IOException e){toast(e.getMessage());}
                }).show();
        });
    }
    private void projectBar(Page p){
        boolean changed=p.type.equals("changes");
        LinearLayout bar=box(true);
        TextView mods=action(changed?"Все записи":"Правки · "+project.count(),"changes",false,()->{
            if(changed)navigateBack();else if(project.count()>0)push("changes","Правки","");else toast("Правок пока нет");
        });
        TextView build=action("Собрать APK","build",true,this::askBuild);
        build.setEnabled(project.count()>0);if(!build.isEnabled())build.setAlpha(.45f);
        flex(bar,mods);space(bar,8);flex(bar,build);content.addView(bar,-1,-2);
        if(!changed){
            space(content,7);
            LinearLayout shortcuts=box(true);
            flex(shortcuts,action("Манифест","xmlButton",false,()->push("edit","Манифест",ManifestEditor.PATH)));
            if(!apk.dex.isEmpty()){
                space(shortcuts,8);
                flex(shortcuts,action("Java и Smali","classesButton",false,()->push("dex","Файлы DEX","")));
            }
            space(shortcuts,8);flex(shortcuts,action("Снимки","snapshots",false,this::snapshots));
            content.addView(shortcuts,-1,-2);
        }
        content.addView(label((project.warning.isEmpty()?"":project.warning+" ")+
            (changed?"Откройте запись, чтобы изменить или отменить правку.":"Ниже — манифест, строки и текстовые файлы. Сборка создаст копию APK."),13,dim));
        space(content,6);
    }
    private String entryName(String s){
        if(!s.startsWith("string/"))return s;
        int end=s.lastIndexOf(" · ");
        return (end<0?s:s.substring(0,end)).replace("[default]","[основной]");
    }
    private String editorTitle(String key){
        if(ManifestEditor.PATH.equals(key))return "Манифест";
        if(project.isCode(key))return key.startsWith("Java")?"Редактор Java":"Редактор Smali";
        return "Изменить текст";
    }
    private void stage(Page p,EditText field,TextView hint){
        if(writing)return;
        String text=field.getText().toString();
        TextView save=content.findViewWithTag("stage"),undo=content.findViewWithTag("undo");
        field.setError(null);field.setEnabled(false);save.setEnabled(false);undo.setEnabled(false);
        hint.setText("Проверка изменений…");hint.setTextColor(accent);
        int id=++serial;writing=loading=true;
        task=reader.submit(()->{
            String problem=null;
            try{project.edit(p.file,text);}
            catch(Exception|AssertionError|LinkageError|OutOfMemoryError|StackOverflowError failure){
                problem=failure instanceof OutOfMemoryError?"Недостаточно памяти для проверки":
                    failure instanceof IOException&&failure.getMessage()!=null?failure.getMessage():
                    "Не удалось проверить изменения. Проверьте синтаксис и размер файла.";
            }
            final String error=problem;
            main.post(()->{
                if(id!=serial)return;
                writing=loading=false;
                if(error==null){exported=false;before=text;goBack();return;}
                field.setEnabled(true);save.setEnabled(true);undo.setEnabled(true);
                int offset=CodeCompiler.location(error,text);
                hint.setTextColor(0xffffb79d);hint.setText(offset<0?error:"К ошибке › "+error);field.setError(error);
                hint.setFocusable(true);hint.setTag("diagnostic");
                hint.setOnClickListener(v->{
                    if(offset<0)new ru.tools.FieldDialog(this).setTitle(entryName(p.file)).setMessage(error).setPositiveButton("Закрыть",null).show();
                    else{field.requestFocus();field.setSelection(offset);field.post(()->field.bringPointIntoView(offset));}
                });
            });
        });
    }
    private void editor(Page p,String value){
        before=value;EditText field=editing=new EditText(this);field.setTag("edit");field.setSaveEnabled(false);
        field.setGravity(Gravity.TOP|Gravity.START);field.setTextColor(white);field.setBackground(fill(card,16));
        field.setTypeface(Typeface.MONOSPACE);field.setTextSize(14);
        field.setPadding(dp(14),dp(14),dp(14),dp(14));
        field.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        field.setImeOptions(android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setText(value);field.setContentDescription(p.file);field.setHorizontallyScrolling(false);
        String help=ManifestEditor.PATH.equals(p.file)?"Меняйте значения атрибутов. Сохраните структуру XML и имя пакета.":
            project.isCode(p.file)?(p.file.startsWith("Java")?"Один самостоятельный класс Java 8. Сохраните имя и пакет. Код JADX может требовать правки.":
            "Один класс Smali. Сохраните его имя и проверьте регистры методов."):
            "Сохраняйте подстановки и формат файла. Черновик хранится в памяти.";
        TextView hint=label(help,13,dim);hint.setMaxLines(3);hint.setEllipsize(TextUtils.TruncateAt.END);
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){
                if(!writing&&!help.contentEquals(hint.getText())){
                    field.setError(null);hint.setOnClickListener(null);hint.setFocusable(false);hint.setTextColor(dim);hint.setText(help);
                }
            }
        });
        if(p.file.startsWith("string/")){
            final String source=value;
            content.addView(action("Псевдоперевод · +30 %","pseudo34",false,()->{
                if(!writing)field.setText(field.getText().toString().equals(ApkReview.pseudo(source))?source:ApkReview.pseudo(field.getText().toString()));
            }),-1,-2);
        }
        if(ManifestEditor.PATH.equals(p.file)&&apk.sizes.containsKey("resources.arsc"))
            content.addView(action("Источники значений","sources",false,()->references(field.getText().toString())),-1,-2);
        TextView commit=action("В черновик","stage",true,()->stage(p,field,hint));
        TextView undo=action("Отменить","undo",false,()->{project.undo(p.file);exported=false;editing=null;goBack();});
        undo.setContentDescription("Отменить правку этой записи");
        LinearLayout actions=box(true);flex(actions,undo);space(actions,8);
        flex(actions,action("Отложить","stash",false,()->{
            if(writing)return;
            if(field.length()>ApkIndex.TEXT){toast("Слишком большой черновик");return;}
            Runnable stash=()->{
                project.pendingName=p.file;project.pendingText=field.getText().toString();
                editing=null;goBack();toast("Ввод отложен • Мастерская → Снимки");
            };
            if(project.pendingName!=null)new ru.tools.FieldDialog(this).setTitle("Заменить отложенный ввод?")
                .setMessage(entryName(project.pendingName)).setNegativeButton("Отмена",null)
                .setPositiveButton("Заменить",(d,n)->stash.run()).show();
            else stash.run();
        }));space(actions,8);flex(actions,commit);
        content.addView(actions,-1,-2);
        TextView name=label(entryName(p.file),14,accent);name.setMaxLines(2);name.setEllipsize(TextUtils.TruncateAt.MIDDLE);content.addView(name,-1,-2);
        content.addView(hint);
        space(content,8);ru.tools.Fields.paper(field);content.addView(field,new LinearLayout.LayoutParams(-1,0,1));
    }
    private void askBuild(){
        new ru.tools.FieldDialog(this).setTitle("Собрать отдельный APK?")
            .setMessage(LocalSigner.details()+"\n\nПравок в черновике — "+project.count()+". Используйте только свои приложения или материалы с разрешением на изменение.\n\nКопия получит новый сертификат из Android Keystore. Android отклонит обновление поверх оригинала с другим сертификатом. Сохраните установленное приложение и его данные.\n\nПосле удаления «Атлас One» или очистки его данных локальный ключ может быть утрачен.")
            .setNegativeButton("Отмена",null).setPositiveButton("Собрать",(d,n)->{
                push("build","Сборка копии","");
            }).show();
    }
    private void build(){
        read(()->{
            if(ready!=null)ready.delete();
            project.beginBuild();
            File result=LocalSigner.build(project,getCacheDir());
            project.accepted();
            ready=result;return result;
        },f->{
            content.addView(label("Подпись v2 и v3 проверена",18,accent));
            content.addView(label("Копия готова  ·  "+size(f.length())+"\nВыберите новое имя. Исходный APK останется на месте.",15,white));
            space(content,14);
            content.addView(action("Сохранить копию","exportApk",true,()->choose(EXPORT_APK,"Atlas-copy.apk","application/vnd.android.package-archive")),-1,-2);
        });
    }
    private boolean choose(int code,String name,String type){
        try{
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType(type)
                .putExtra(android.content.Intent.EXTRA_TITLE,name),code);
            return true;
        }catch(RuntimeException e){toast("Не удалось открыть диалог сохранения");return false;}
    }
    @Override protected void onActivityResult(int request,int result,android.content.Intent data){
        super.onActivityResult(request,result,data);
        if(request!=EXPORT_APK&&request!=EXPORT_JAVA&&request!=EXPORT_CARD)return;
        String javaText=pendingJava;pendingJava=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri target=data.getData();boolean binary=request==EXPORT_APK;
        if(!"content".equals(target.getScheme())||target.equals(getIntent().getData())){
            toast("Для копии выберите другой файл");return;
        }
        if((binary&&ready==null)||(!binary&&javaText==null)){toast("Повторите сохранение");return;}
        writing=true;
        read(()->{
            try(android.database.Cursor c=getContentResolver().query(target,new String[]{android.provider.OpenableColumns.SIZE},null,null,null)){
                if(c!=null&&c.moveToFirst()&&!c.isNull(0)&&c.getLong(0)>0)throw new IOException("Выберите новый пустой файл");
            }
            java.security.MessageDigest hash=java.security.MessageDigest.getInstance("SHA-256");
            try(InputStream in=binary?new FileInputStream(ready):new ByteArrayInputStream(javaText.getBytes(StandardCharsets.UTF_8));
                OutputStream out=getContentResolver().openOutputStream(target,"wt")){
                if(out==null)throw new IOException("Нет доступа для записи");
                copy(in,new java.security.DigestOutputStream(out,hash),Long.MAX_VALUE);
            }
            byte[] fingerprint=hash.digest();
            try(InputStream in=getContentResolver().openInputStream(target)){
                if(in==null)throw new IOException("Не удалось проверить копию");
                byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){ApkIndex.alive();hash.update(buf,0,n);}
            }
            if(!java.security.MessageDigest.isEqual(fingerprint,hash.digest()))throw new IOException("Содержимое копии не совпало. Повторите сохранение.");
            return Main.hex(fingerprint);
        },hash->{
            writing=false;
            if(binary){
                content.addView(label("APK сохранён и проверен",20,accent));
                TextView sum=label("SHA-256\n"+hash,14,dim);sum.setTextIsSelectable(true);content.addView(sum);
                content.addView(button("Вернуться к проекту",true,this::goBack),-1,-2);
                exported=true;
            }else{toast(request==EXPORT_CARD?"Карточка сохранена и проверена":"Файл Java сохранён и проверен");display();}
        });
    }
}
