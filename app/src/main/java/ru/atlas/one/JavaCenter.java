package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.IntConsumer;
import ru.tools.*;
import static ru.atlas.one.JavaLibrary.*;

/** Library, per-file settings and document picker. Opening a file never runs it. */
public final class JavaCenter extends SheetPage {
    static final int IMPORT=10,PAIR=11,BACKUP=12,RESTORE=13,EXPORT=14,SOURCE_EXPORT=15;
    static final String SAMPLE="public class Hello {\n    public static void main(\n        String[] args) {\n        int total = 0;\n        for (int i=1; i<=10; i++)\n            total += i;\n        System.out.println(\n            \"Сумма от 1 до 10\");\n        System.out.println(total);\n    }\n}\n";
    File root;
    SharedPreferences db;
    Info item;
    Profile p;
    EditText editor;
    String id;
    int start;
    static SharedPreferences data(Context c){return c.getSharedPreferences("java.center",MODE_PRIVATE);}
    static Profile profile(Context c,String id)throws IOException{
        String raw=data(c).getString("p."+id,null);
        return raw==null?new Profile():Profile.restore(id,android.util.Base64.decode(raw,android.util.Base64.NO_WRAP));
    }
    static void save(Context c,String id,Profile p)throws IOException{
        data(c).edit().putString("p."+id,android.util.Base64.encodeToString(p.backup(id),android.util.Base64.NO_WRAP)).apply();
    }
    static File program(Context c,String id)throws IOException{
        if(id==null||!id.matches(ID))throw new IOException("Неизвестная программа");
        return new File(JavaShare.dir(c),id);
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);root=JavaShare.dir(this);db=data(this);
        id=getIntent().getStringExtra("id");
        if(b!=null)start=b.getInt("start");
        if(getIntent().getBooleanExtra("editor",false)){
            String text=b==null?getIntent().getStringExtra("source"):b.getString("editor");
            edit(text==null?SAMPLE:text);return;
        }
        if(id!=null){
            showPage("Java-центр","Открываю карточку…");
            work(()->{
                Info it=inspect(program(this,id),id,db.getString("name."+id,id));
                p=profile(this,id);return it;
            },info->{item=info;detail();});
        }else{
            library();
            String path=getIntent().getStringExtra("import");
            if(b==null&&path!=null){
                File f=new File(path);
                work(()->{try(InputStream input=new FileInputStream(f)){return add(root,f.getName(),input,null);}},this::added);
            }
        }
    }
    @Override protected void onSaveInstanceState(Bundle b){
        if(editor!=null)b.putString("editor",editor.getText().toString());
        b.putInt("start",start);super.onSaveInstanceState(b);
    }
    @Override protected void onRestart(){
        super.onRestart();
        if(editor==null&&id==null)library();
        if(item!=null)try{p=profile(this,id);detail();}catch(IOException e){status.setText(e.getMessage());}
    }
    private void card(View box){
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(10);page.addView(box,lp);
    }
    private void heading(String label){page.addView(Fields.heading(this,label));}
    private void note(String label){page.addView(Fields.note(this,label));}
    private void library(){
        showPage("Java-центр","Игры и программы на устройстве. Импорт создаёт копию и не запускает код.");
        action("＋   Добавить JAR, JAD, CLASS или JAVA",()->pick(IMPORT));
        action("〈 〉  Редактор Java",()->editor(null));
        LinearLayout demo=Fields.section(this);
        demo.addView(Fields.heading(this,"Орбита   ·   Игра J2ME"));
        demo.addView(Fields.note(this,"Собирайте оранжевые точки стрелками. Счёт и позиция сохраняются на телефоне."));
        TextView open=Fields.heading(this,"Добавить пример  →");open.setTextColor(Fields.BLUE);demo.addView(open);
        demo.setFocusable(true);demo.setOnClickListener(v->work(()->{
            try(InputStream in=getAssets().open("java-center/Orbit.jar")){return add(root,"Orbit.jar",in,null);}
        },this::added));card(demo);
        File[] files=root.listFiles(f->f.isFile()&&f.getName().matches(ID));
        if(files==null||files.length==0){heading("Моя библиотека");note("Здесь появятся добавленные игры, программы и исходники.");return;}
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
        if(start>=files.length)start=0;
        heading("Моя библиотека   ·   "+files.length);
        for(int k=start;k<Math.min(start+16,files.length);k++){
            String key=files[k].getName();
            String title=db.getString("title."+key,key);
            TextView row=action(title+"\n"+db.getString("type."+key,ext(key).toUpperCase(Locale.ROOT)),()->open(key));
            row.setTextColor(Fields.INK);row.setMaxLines(3);row.setEllipsize(TextUtils.TruncateAt.END);
            Drawable img=thumbnail(key);
            row.setCompoundDrawables(img,null,null,null);row.setCompoundDrawablePadding(dp(15));
        }
        if(start>0)action("←   Назад",()->{start-=16;library();});
        if(start+16<files.length)action("Следующие   →",()->{start+=16;library();});
    }
    Drawable thumbnail(String key){
        Bitmap bitmap=null;String raw=db.getString("cover."+key,null);
        if(raw!=null){byte[] b=android.util.Base64.decode(raw,0);bitmap=BitmapFactory.decodeByteArray(b,0,b.length);}
        if(bitmap==null){
            bitmap=Bitmap.createBitmap(108,108,Bitmap.Config.ARGB_8888);
            Canvas canvas=new Canvas(bitmap);Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
            int[] colors={0xff215ed0,0xff0b7b72,0xff623fb0,0xffa13960};
            pen.setColor(colors[Character.digit(key.charAt(0),16)%4]);
            canvas.drawRoundRect(0,0,108,108,25,25,pen);
            pen.setColor(Color.WHITE);pen.setTypeface(Typeface.DEFAULT_BOLD);pen.setTextSize(26);pen.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(ext(key).toUpperCase(Locale.ROOT),54,64,pen);
        }
        Drawable icon=new BitmapDrawable(getResources(),bitmap);icon.setBounds(0,0,dp(46),dp(46));return icon;
    }
    static String thumbnail(byte[] bytes){
        if(bytes==null)return null;
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);
        if(opts.outWidth<1||opts.outHeight<1||Math.max(opts.outWidth,opts.outHeight)>4096)return null;
        opts.inJustDecodeBounds=false;opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>112)opts.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeByteArray(bytes,0,bytes.length,opts);if(b==null)return null;
        ByteArrayOutputStream out=new ByteArrayOutputStream();b.compress(Bitmap.CompressFormat.PNG,100,out);
        return android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
    }
    void added(Info info){
        SharedPreferences.Editor e=db.edit().putString("title."+info.id,info.title).putString("type."+info.id,info.type());
        if(!db.contains("name."+info.id)){
            String name=info.title.replaceAll("[/\\\\]","_");
            if(!name.toLowerCase(Locale.ROOT).endsWith("."+info.ext))name+="."+info.ext;
            e.putString("name."+info.id,name);
        }
        String cover=thumbnail(info.cover);if(cover!=null)e.putString("cover."+info.id,cover);
        e.apply();open(info.id);
    }
    void open(String key){startActivity(new Intent(this,JavaCenter.class).putExtra("id",key));}
    void editor(String text){startActivity(new Intent(this,JavaCenter.class).putExtra("editor",true).putExtra("source",text));}
    private void edit(String text){
        showPage("Редактор Java","Простые консольные программы. Синтаксис Java 8, компилятор Janino. Исходный файл остаётся без изменений.");
        editor=new EditText(Fields.light(this));Fields.paper(editor);editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(13);editor.setMinLines(13);editor.setGravity(Gravity.TOP|Gravity.START);
        editor.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(SOURCE)});
        editor.setHorizontallyScrolling(true);editor.setHorizontalScrollBarEnabled(true);
        editor.setText(text);editor.setSaveEnabled(false);editor.setContentDescription("Код Java");card(editor);
        action("Сохранить в библиотеку",()->saveSource(false));
        action("Сохранить и запустить локально",()->saveSource(true));
        action("Экспортировать .java",()->create(SOURCE_EXPORT,"Example.java"));
    }
    private void saveSource(boolean run){
        String code=editor.getText().toString();
        work(()->{
            String name="Example";
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("\\bclass\\s+([\\w$]+)").matcher(code);
            if(m.find())name=m.group(1);
            return add(root,name+".java",new ByteArrayInputStream(code.getBytes(StandardCharsets.UTF_8)),null);
        },it->{
            if(!run){added(it);return;}
            db.edit().putString("title."+it.id,it.title).putString("name."+it.id,it.title).putString("type."+it.id,it.type()).apply();
            local(it.id);
        });
    }
    private void detail(){
        showPage(item.title,item.type()+"   ·   "+item.size+" байт");
        if(item.ext.equals("jad")){
            note("Выберите локальный JAR этого же выпуска. Файл из Интернета автоматически не скачивается.");
            action("Подобрать JAR на устройстве",()->pick(PAIR));
        }else{
            if(item.ext.equals("java"))action("Редактировать копию",()->work(()->new String(read(new FileInputStream(program(this,id)),SOURCE),StandardCharsets.UTF_8),this::editor));
            if(item.ext.equals("jar")||item.ext.equals("class")){
                String fileId=id,kind=item.ext;
                action("Совместимость API • без запуска",()->work(()->ApiSurvey.inspect(program(this,fileId),kind),
                    result->new FieldDialog(this).setTitle("Вызовы Java").setMessage(result).setPositiveButton("Закрыть",null).show()));
            }
            action("▶   Запустить",this::run);
            if(!item.ext.equals("java"))selector("Среда",ENGINES,p.engine,k->p.engine=k);
            if(p.engine==0){
                if(!item.diagnose().isEmpty())note("Диагностика · "+item.diagnose());
                note("Отдельный процесс без сети. Поддерживается часть байт-кода Java 8, 11, 17 и 21, Swing, AWT и Java ME. Редактор компилирует синтаксис Java 8.");
                if(!item.midlet.isEmpty()){
                    if(db.contains("checkpoint."+id)){
                        action("Продолжить с точки возврата",()->confirm("Вернуться к сохранённой игре?","После успешного повтора текущие записи RMS заменятся сохранёнными.",()->
                            startActivity(new Intent(this,JavaPlay.class).putExtra("id",id).putExtra("resume",true))));
                        action("Удалить точку возврата",()->confirm("Удалить точку возврата?","Записи RMS останутся.",()->{db.edit().remove("checkpoint."+id).apply();detail();}));
                    }
                    note("Экран принимает касания и перетаскивания. В игре можно сохранить точку возврата для повторяемых сеансов до 1024 событий.");
                    selector("Экран",SIZES,p.size,k->p.size=k);
                    selector("Масштаб",SCALES,p.scale,k->p.scale=k);
                    selector("При запуске",new String[]{"Обычный экран","На весь экран"},p.fullscreen?1:0,k->p.fullscreen=k!=0);
                    selector("Клавиатура",KEYSETS,p.keys,k->p.keys=k);
                    action("Редактор раскладки",this::layoutEditor);
                    action("Коды клавиш   ·   "+p.mapping,()->configure(true));
                }else action("Аргументы   ·   "+(p.args.isEmpty()?"нет":p.args),()->configure(false));
                selector("Память",new String[]{"1 МиБ","4 МиБ","8 МиБ"},p.heap,k->p.heap=k);
            }else{
                try{
                    getPackageManager().getApplicationInfo(PACKAGES[p.engine],0);
                    note("Приложение установлено. Память, сеть, экран и сохранения настраиваются в нём.");
                }catch(android.content.pm.PackageManager.NameNotFoundException e){
                    note("Среда не найдена. Для запуска её нужно установить отдельно.");
                }
            }
        }
        LinearLayout box=Fields.section(this);
        box.addView(Fields.heading(this,"Сведения о файле"));
        if(!item.vendor.isEmpty())Fields.detail(box,"Издатель",item.vendor);
        if(!item.version.isEmpty())Fields.detail(box,"Версия",item.version);
        if(!item.main.isEmpty())Fields.detail(box,"Main-Class",item.main);
        if(!item.midlet.isEmpty())Fields.detail(box,"MIDlet",item.midlet);
        if(!item.url.isEmpty())Fields.detail(box,"JAR из JAD",clean(item.url));
        if(item.jarSize>=0)Fields.detail(box,"Размер JAR",Long.toString(item.jarSize));
        if(item.major!=0)Fields.detail(box,"Байт-код",String.valueOf(item.major));
        if(item.count>0)Fields.detail(box,"Файлов",String.valueOf(item.count));
        Fields.detail(box,"SHA-256",id.substring(0,64));card(box);
        if(item.count>0){
            note(!item.midlet.isEmpty()?"Java ME · MIDlet. Встроенная среда поддерживает часть API и работает без сети.":
                !item.main.isEmpty()?"В архиве задан Main-Class. Встроенная среда поддерживает учебные программы без системных библиотек ПК.":
                "Точка входа в манифесте не указана. Библиотеку можно просмотреть без запуска.");
            String recent=data(this).getString("run."+id,"");
            if(!recent.isEmpty())note("Последний запуск · "+recent);
        }
        if(item.count>0)action("Содержимое JAR",()->contents(0));
        heading("Копии и сохранения");
        note("Профиль и локальные записи RMS этой программы. Точка возврата и данные внешних эмуляторов в копию не входят.");
        action("Сохранить копию   ·   "+p.records.length+" байт данных",()->create(BACKUP,id.substring(0,12)+".atlasjava"));
        action("Восстановить из копии",()->pick(RESTORE));
        action("Экспортировать файл",()->create(EXPORT,db.getString("name."+id,id)));
        action("Удалить из библиотеки",()->confirm("Удалить копию и сохранения?", "Исходный файл на устройстве останется.",()->{
            if(new File(root,id).delete()){
                SharedPreferences.Editor e=db.edit();
                for(String name:new String[]{"p.","name.","title.","type.","cover.","checkpoint."})e.remove(name+id);
                e.apply();finish();
            }else status.setText("Не удалось удалить копию");
        })).setTextColor(0xffaf3241);
    }
    private void contents(int offset){
        int end=Math.min(item.count,offset+60);
        FieldDialog d=new FieldDialog(this).setTitle("Файлы "+(offset+1)+"–"+end+" из "+item.count)
            .setMessage(TextUtils.join("\n",item.entries.subList(offset,end)));
        if(end<item.count)d.setPositiveButton("Далее",(v,i)->contents(end));
        if(offset>0)d.setNeutralButton("Назад",(v,i)->contents(offset-60));
        d.setNegativeButton("Закрыть",null).show();
    }
    void selector(String label,String[] options,int value,IntConsumer change){
        choiceRow(label,()->new FieldDialog(this).setTitle(label).setAdapter(new ChoiceList(options).selected(value),(d,i)->{
            change.accept(i);persist();
        }).show()).setText(options[value]);
    }
    private void layoutEditor(){
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.addView(Fields.note(this,"Нажмите две клавиши, чтобы поменять их местами. Можно менять местами клавиши из разных рядов."));
        final int[] selected={-1};
        char[] layout=p.layout.toCharArray();Button[] keys=new Button[layout.length];
        Runnable refresh=()->{
            for(int i=0;i<keys.length;i++){
                keys[i].setText(String.valueOf(layout[i]));
                keys[i].setTextColor(i==selected[0]?Color.WHITE:Fields.BLUE);
                keys[i].setBackgroundColor(i==selected[0]?Fields.BLUE:Fields.TINT);
            }
        };
        int next=0;
        for(int count:new int[]{5,3,3,3,3}){
            LinearLayout row=new LinearLayout(this);body.addView(row,-1,dp(52));
            for(int j=0;j<count;j++){
                int index=next++;
                Button key=keys[index]=new Button(Fields.light(this));key.setPadding(0,0,0,0);key.setTextSize(18);
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);
                lp.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(key,lp);
                key.setOnClickListener(v->{
                    if(selected[0]<0)selected[0]=index;
                    else{char a=layout[index];layout[index]=layout[selected[0]];layout[selected[0]]=a;selected[0]=-1;}
                    refresh.run();
                });
            }
        }
        refresh.run();
        ScrollView scroll=new ScrollView(this);scroll.addView(body);
        new FieldDialog(this).setTitle("Редактор раскладки").setView(scroll)
            .setPositiveButton("Сохранить",(d,k)->{p.layout=new String(layout);persist();})
            .setNeutralButton("Сбросить",(d,k)->{p.layout=KEYS;persist();})
            .setNegativeButton("Отмена",null).show();
    }
    private void configure(boolean keys){
        EditText e=new EditText(Fields.light(this));Fields.paper(e);e.setSingleLine();
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(keys?60:512)});
        e.setText(keys?p.mapping:p.args);
        new FieldDialog(this).setTitle(keys?"Вверх, вниз, влево, вправо, выбор":"Аргументы через пробел").setView(e)
            .setPositiveButton("Сохранить",(d,i)->{
                String old=p.mapping;if(keys)p.mapping=e.getText().toString().trim();else p.args=e.getText().toString().trim();
                if(!persist())p.mapping=old;
            }).setNegativeButton("Отмена",null).show();
    }
    private boolean persist(){
        try{save(this,id,p);detail();return true;}
        catch(Exception ex){status.setText(ex.getMessage());return false;}
    }
    void local(String key){startActivity(new Intent(this,JavaPlay.class).putExtra("id",key));}
    void run(){
        if(p.engine==0){local(id);return;}
        if(p.engine==1&&item.midlet.isEmpty()){status.setText("J2ME Loader предназначен для MIDlet");return;}
        confirm("Открыть во внешнем приложении?",ENGINES[p.engine]+" получит доступ на чтение к выбранной копии. Ограничения Java-центра там не действуют.",()->{
            Uri uri=JavaShare.uri(id,db.getString("name."+id,id));
            String target=PACKAGES[p.engine];
            Intent intent=new Intent(Intent.ACTION_VIEW).setPackage(target)
                .setDataAndType(uri,item.ext.equals("class")?"application/java-vm":"application/java-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try{startActivity(intent);}
            catch(ActivityNotFoundException|SecurityException ex){
                new FieldDialog(this).setTitle("Не удалось открыть файл")
                    .setMessage("Установите выбранную среду или экспортируйте копию и откройте её вручную из приложения.")
                    .setPositiveButton("Google Play",(d,i)->{
                        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://play.google.com/store/apps/details?id="+target)));}
                        catch(ActivityNotFoundException e){status.setText("Нет браузера");}
                    }).setNegativeButton("Закрыть",null).show();
            }
        });
    }
    void pick(int request){document(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),request);}
    void create(int request,String display){
        document(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(request==SOURCE_EXPORT?"text/plain":"application/octet-stream")
            .putExtra(Intent.EXTRA_TITLE,display.replaceAll("[/\\\\]","_")),request);
    }
    void document(Intent i,int request){
        try{startActivityForResult(i.addCategory(Intent.CATEGORY_OPENABLE),request);}
        catch(ActivityNotFoundException e){status.setText("Нет системного выбора документов");}
    }
    String name(Uri uri){
        try(Cursor cur=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null&&cur.moveToFirst()&&!cur.isNull(0))return cur.getString(0);
        }
        return String.valueOf(uri.getLastPathSegment());
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(!"content".equals(uri.getScheme())){status.setText("Выберите документ через Android");return;}
        if(request==IMPORT||request==PAIR){
            work(()->{
                String label=name(uri);
                try(InputStream in=getContentResolver().openInputStream(uri)){
                    if(in==null)throw new IOException("Нет доступа к файлу");
                    return add(root,label,in,request==PAIR?item:null);
                }
            },this::added);
        }else if(request==RESTORE){
            work(()->Profile.restore(id,read(getContentResolver().openInputStream(uri),70100)),
                next->confirm("Восстановить профиль?","Текущие настройки и локальные сохранения будут заменены.",()->{p=next;persist();}));
        }else if(request==BACKUP||request==EXPORT||request==SOURCE_EXPORT){
            String text=editor==null?null:editor.getText().toString();
            work(()->{
                try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                    if(out==null)throw new IOException("Нет доступа для записи");
                    if(request==BACKUP)out.write(profile(this,id).backup(id));
                    else if(request==SOURCE_EXPORT)out.write(text.getBytes(StandardCharsets.UTF_8));
                    else try(InputStream in=new FileInputStream(program(this,id))){copy(in,out,MAX);}
                }return "Файл сохранён";
            },message->status.setText(message));
        }
    }
}
