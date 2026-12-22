package ru.atlas.one;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;
import ru.tools.FieldDialog;

/** A user-selected, read-only tree. Never treat an unreadable directory as an empty one. */
public final class FolderAudit extends SheetPage {
    boolean unity;
    String report;
    byte[] export;
    AtomicFile baseline;
    static String change(String old,String now){
        if("?".equals(old)||"?".equals(now))return "Не прочитан";
        if(old==null)return "Добавлен";
        if(now==null)return "Удалён";
        return old.equals(now)?"Без изменений":"Изменён";
    }
    static String quote(String s){
        if(s.matches("(?s)^[\\s]*[=+@-].*"))s="'"+s;
        return "\""+s.replace("\"","\"\"")+"\"";
    }
    static String kind(String path){
        String s=path.toLowerCase(Locale.ROOT);
        if(s.endsWith(".texture2d"))return "Текстура";
        if(s.endsWith(".mat"))return "Материал";
        if(s.matches(".*[.](png|jpg|jpeg|psd|tga|bmp|exr|hdr|tif|tiff|dds|ktx2?|webp|rendertexture)"))return "Текстура";
        if(s.matches(".*[.](assets|bundle|unity3d|ress|resource)"))return "Контейнер";
        return "Файл";
    }
    static class Snapshot {
        static final Pattern GUID=Pattern.compile("\\bguid:[ \\t]*([a-fA-F0-9]{32})\\b");
        final List<String> unresolved=new ArrayList<>();
        final TreeMap<String,String> files=new TreeMap<>();
        final HashMap<String,String> assets=new HashMap<>();
        final Set<String> folders=new HashSet<>(),seen=new HashSet<>();
        final Map<String,Set<String>> references=new TreeMap<>();
        int skipped,links,entries,chars;
        void inspect(String path,String content){
            Matcher m=GUID.matcher(content);
            while(m.find()){
                String id=m.group(1).toLowerCase(Locale.ROOT);
                if(id.matches("0{16}[0ef]0{15}"))continue;
                if(path.endsWith(".meta")&&(m.start()==0||content.charAt(m.start()-1)=='\n')){
                    assets.put(id,path.substring(0,path.length()-5));continue;
                }
                if(++links>20000){skipped++;break;}
                references.computeIfAbsent(path,k->new TreeSet<>()).add(id);
            }
        }
        List<String> missing(){
            List<String> result=new ArrayList<>(unresolved);
            for(Map.Entry<String,Set<String>> r:references.entrySet())for(String id:r.getValue()){
                String p=assets.get(id);
                if(p==null||(!files.containsKey(p)&&!folders.contains(p)))result.add(r.getKey()+" → "+id);
            }
            return result;
        }
        static long size(String value){
            if(value==null)return 0;
            int split=value.indexOf(' ');
            if(split<=0)return -1;
            try{return Math.max(-1,Long.parseLong(value.substring(0,split)));}
            catch(NumberFormatException bad){return -1;}
        }
        long impact(String path,Snapshot other){
            long a=size(files.get(path)),b=size(other.files.get(path));
            return a<0||b<0?-1:Math.max(a,b);
        }
        String compare(Snapshot other,StringBuilder summary){
            SortedSet<String> all=new TreeSet<>(files.keySet());all.addAll(other.files.keySet());
            StringBuilder csv=new StringBuilder("Состояние,Тип,Относительный путь,Размер до и SHA-256,Размер после и SHA-256\r\n");
            Map<String,Integer> totals=new LinkedHashMap<>();StringBuilder sample=new StringBuilder();
            List<String> ordered=new ArrayList<>(all);
            ordered.sort(Comparator.comparingLong((String path)->impact(path,other)).reversed());
            int unknown=0;
            for(String path:ordered){
                String a=files.get(path),b=other.files.get(path),state=other.skipped>0&&b==null?"Не проверено":change(a,b);
                totals.put(state,totals.getOrDefault(state,0)+1);
                long bytes=impact(path,other);
                if(bytes<0)unknown++;
                if(!state.equals("Без изменений")&&sample.length()<2600)sample.append("\n").append(state).append(" • ")
                    .append(bytes<0?"Размер неизвестен":bytes+" Б").append(" • ").append(path);
                csv.append(state).append(',').append(kind(path)).append(',').append(quote(path)).append(',')
                   .append(quote(a==null?"":a)).append(',').append(quote(b==null?"":b)).append("\r\n");
            }
            for(Map.Entry<String,Integer> v:totals.entrySet())summary.append(v.getKey()).append(" • ").append(v.getValue()).append("\n");
            if(unknown>0)summary.append("Размер неизвестен • ").append(unknown).append("\n");
            List<String> missing=other.missing();
            if(!missing.isEmpty())summary.append("Ссылки без цели в наборе • ").append(missing.size()).append("\n");
            for(String dep:missing){
                if(csv.length()>12000000)throw new IllegalArgumentException("Слишком большой отчёт связей");
                csv.append("Ссылка без цели,Связь,").append(quote(dep)).append(",,\r\n");
            }
            if(other.skipped>0)summary.append("Связи проверены не полностью • ").append(other.skipped).append("\n");
            summary.append(sample);
            return csv.toString();
        }
    }
    @Override public Object onRetainNonConfigurationInstance(){return report;}
    @Override public void onCreate(Bundle b){
        if(getLastNonConfigurationInstance() instanceof String)report=(String)getLastNonConfigurationInstance();
        super.onCreate(b);unity=getIntent().getBooleanExtra("unity",false);
        baseline=new AtomicFile(new File(getNoBackupFilesDir(),unity?"unity-baseline.json":"folder-baseline.json"));
        showPage(unity?"Сравнение ресурсов Unity":"Снимки папок",
          "Сохраняются относительные пути, размеры и SHA-256. Выберите папку для эталона и затем её новую версию. Содержимое останется без изменений."+
          (unity?" Для текстовых ресурсов Unity проверяются ссылки GUID по .meta. Для отдельных сборок сравниваются объекты Material и Texture2D по пути и ID. У сборок и папок разные эталоны.":""));
        if(unity){
            action("Запомнить сборку • APK, ZIP, UnityFS",()->confirm("Создать эталон сборки?","Прежний эталон сборки заменится после чтения.",()->pickBuild(34)));
            action("Сравнить другую сборку",()->{
                if(buildFile().getBaseFile().exists())pickBuild(35);else status.setText("Сначала запомните сборку");
            });
            action("Удалить эталон сборки",()->confirm("Удалить эталон сборки?","Исходный файл останется на месте.",()->{
                buildFile().delete();report=null;status.setText("Эталон сборки удалён");
            }));
        }
        action("Сохранить эталон папки",()->{
            if(baseline.getBaseFile().exists())confirm("Заменить эталон?","Предыдущий снимок заменится после успешного чтения.",()->pick(31));
            else pick(31);
        });
        action("Сравнить с эталоном",()->{if(baseline.getBaseFile().exists())pick(32);else status.setText("Сначала создайте эталон");});
        if(!unity){
            action("Создать SHA256SUMS для папки",()->pick(36));
            action("Занятое место по типам",()->pick(38));
        }
        action("Сохранить полную таблицу CSV",()->{
            if(report==null){status.setText("Сначала выполните сравнение");return;}
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv").putExtra(Intent.EXTRA_TITLE,"Atlas-compare.csv"),33);
        });
        action("Удалить локальный эталон",()->confirm("Удалить эталон?","Исходные файлы останутся на месте.",()->{
            baseline.delete();report=null;status.setText("Эталон удалён");
        }));
    }
    static String category(String path){
        int dot=path.lastIndexOf('.');
        return dot<=path.lastIndexOf('/')+1||dot==path.length()-1?"Без расширения":path.substring(dot+1).toUpperCase(Locale.ROOT);
    }
    void chart(Snapshot snapshot){
        Map<String,List<String>> groups=new TreeMap<>();Map<String,Long> sizes=new HashMap<>();
        long total=0;int unknown=0;
        for(Map.Entry<String,String> row:snapshot.files.entrySet()){
            long bytes=Snapshot.size(row.getValue());
            if(bytes<0){unknown++;continue;}
            String type=category(row.getKey());
            groups.computeIfAbsent(type,k->new ArrayList<>()).add(row.getKey()+" • "+bytes+" Б");
            sizes.put(type,sizes.getOrDefault(type,0L)+bytes);total+=bytes;
        }
        String title="Всего "+total+" Б • недоступно "+unknown;
        status.setText(title);
        List<String> keys=new ArrayList<>(groups.keySet());
        keys.sort(Comparator.comparingLong((String k)->sizes.get(k)).reversed());
        long sum=total;
        android.widget.ListView bars=new android.widget.ListView(this);
        bars.setAdapter(new android.widget.BaseAdapter(){
            public int getCount(){return keys.size();}
            public String getItem(int i){return keys.get(i);}
            public long getItemId(int i){return i;}
            public android.view.View getView(int i,android.view.View unused,android.view.ViewGroup parent){
                String key=getItem(i);long bytes=sizes.get(key);
                android.widget.LinearLayout row=new android.widget.LinearLayout(FolderAudit.this);row.setOrientation(1);row.setPadding(dp(18),dp(10),dp(18),dp(10));
                android.widget.TextView t=new android.widget.TextView(FolderAudit.this);t.setText(key+" • "+bytes+" Б • "+groups.get(key).size());row.addView(t);
                android.widget.ProgressBar bar=new android.widget.ProgressBar(FolderAudit.this,null,android.R.attr.progressBarStyleHorizontal);
                bar.setMax(1000);bar.setProgress(sum==0?0:(int)Math.round(1000d*bytes/sum));row.addView(bar,-1,dp(14));
                return row;
            }
        });
        bars.setOnItemClickListener((v,row,i,id)->new FieldDialog(this).setTitle(keys.get(i))
            .setItems(groups.get(keys.get(i)).toArray(new String[0]),null).setPositiveButton("Закрыть",null).show());
        new FieldDialog(this).setTitle(title).setView(bars).setPositiveButton("Закрыть",null).show();
    }
    AtomicFile buildFile(){return new AtomicFile(new File(getNoBackupFilesDir(),"unity-objects.json"));}
    void pickBuild(int n){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),n);}
    void pick(int n){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),n);}
    static void check()throws InterruptedIOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();}
    void visit(Snapshot s,Uri tree,String id,String prefix,int depth)throws Exception{
        check();
        if(depth>40||!s.seen.add(id))throw new IOException("Повтор каталога или превышена глубина");
        ContentResolver cr=getContentResolver();
        String[] fields={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
        try(Cursor c=cr.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,id),fields,null,null,null)){
            if(c==null||c.getExtras().containsKey(DocumentsContract.EXTRA_ERROR)||c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING))throw new IOException("Каталог ещё недоступен");
            while(c.moveToNext()){
                check();
                String child=c.getString(0),name=c.getString(1);
                if(name==null||name.isEmpty()||name.contains("/")||name.equals(".")||name.equals(".."))throw new IOException("Неоднозначное имя документа");
                String path=prefix+name;
                if(++s.entries>10000||path.length()>1024||(s.chars+=path.length())>2000000)throw new IOException("Слишком большая папка. Выберите подпапку.");
                if(s.files.containsKey(path)||s.folders.contains(path))throw new IOException("Повтор пути • "+path);
                if(Document.MIME_TYPE_DIR.equals(c.getString(2))){
                    s.folders.add(path);visit(s,tree,child,path+"/",depth+1);continue;
                }
                boolean yaml=unity&&path.matches("(?i).*[.](meta|mat|unity|asset|prefab|anim|controller)");
                ByteArrayOutputStream text=yaml?new ByteArrayOutputStream():null;
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                try(InputStream in=cr.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree,child))){
                    if(in==null)throw new IOException();
                    long length=0;byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))!=-1){
                        check();md.update(buf,0,n);length+=n;
                        if(yaml&&length<=2097152)text.write(buf,0,n);
                    }
                    if(yaml){
                        if(length<=2097152)s.inspect(path,text.toString("UTF-8"));
                        else s.skipped++;
                    }
                    s.files.put(path,length+" "+String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,md.digest())));
                }catch(InterruptedIOException e){throw e;}
                 catch(IOException|SecurityException bad){s.files.put(path,"?");}
            }
        }
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        if(code==36||code==38){
            work(()->{
                Snapshot s=new Snapshot();visit(s,uri,DocumentsContract.getTreeDocumentId(uri),"",0);
                if(code==36)export=ChecksumList.export(s.files);
                return s;
            },s->{
                if(code==38){chart(s);return;}
                startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("text/plain").putExtra(Intent.EXTRA_TITLE,"SHA256SUMS"),37);
            });return;
        }
        if(code==37){
            byte[] payload=export;export=null;
            if(payload==null){status.setText("Выберите папку повторно");return;}
            work(()->{
                RestoreTrial.requireEmpty(getContentResolver(),uri);
                try(OutputStream out=getContentResolver().openOutputStream(uri)){
                    if(out==null)throw new IOException("Запись недоступна");
                    out.write(payload);
                }
                return "Ведомость SHA256SUMS сохранена";
            },status::setText);return;
        }
        if(code==33){
            String payload=report;if(payload==null){status.setText("Повторите сравнение");return;}
            work(()->{try(OutputStream stream=getContentResolver().openOutputStream(uri,"wt")){
                if(stream==null)throw new IOException("Нет доступа к записи");
                stream.write(payload.getBytes(StandardCharsets.UTF_8));}return "CSV сохранён";},status::setText);
            return;
        }
        boolean binary=unity&&(code==34||code==35);
        if(code!=31&&code!=32&&!binary)return;
        AtomicFile store=binary?buildFile():baseline;
        report=null;
        work(()->{
            Snapshot current=new Snapshot();
            if(binary){
                ru.unity.BuildInventory inventory=ru.unity.BuildInventory.inspect(this,uri);
                current.files.putAll(inventory.files);current.unresolved.addAll(inventory.missing);current.skipped=inventory.skipped;
            }else visit(current,uri,DocumentsContract.getTreeDocumentId(uri),"",0);
            if(code==31||code==34){
                if(binary&&current.skipped>0||current.files.containsValue("?"))throw new IOException("Есть непрочитанные файлы. Эталон не изменён.");
                byte[] body=new JSONObject(current.files).toString().getBytes(StandardCharsets.UTF_8);
                FileOutputStream f=store.startWrite();
                try{f.write(body);store.finishWrite(f);}catch(Exception e){store.failWrite(f);throw e;}
                return new String[]{"Снимок сохранён • "+current.files.size()+" • Неполных проверок "+current.skipped,null};
            }
            Snapshot old=new Snapshot();JSONObject o=new JSONObject(new String(store.readFully(),StandardCharsets.UTF_8));
            for(Iterator<String> it=o.keys();it.hasNext();){String k=it.next();old.files.put(k,o.getString(k));}
            StringBuilder summary=new StringBuilder();
            String resultCsv=old.compare(current,summary);
            return new String[]{summary.length()>0?summary.toString():"Обе папки пусты",resultCsv};
        },pair->{report=pair[1];status.setText(pair[0]);if(report!=null)new FieldDialog(this).setTitle("Результат сравнения").setMessage(pair[0]).setPositiveButton("Готово",null).show();});
    }
}
