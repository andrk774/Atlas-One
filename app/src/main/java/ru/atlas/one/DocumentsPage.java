package ru.atlas.one;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.OpenableColumns;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import org.json.JSONObject;
import ru.tools.FieldDialog;

public final class DocumentsPage extends SheetPage {
    static final int SNAP=1,RESTORE=2,BATCH=3,EXPORT=4,LEFT=5,RIGHT=6,IMPORT=8,VERIFY_TREE=9;
    private File versions;
    private String selected="",report="";
    private Uri left;
    private final Map<String,String> reference=new LinkedHashMap<>();
    static final String[] PROJECTION={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,Document.COLUMN_MIME_TYPE};
    static final class Entry{
        final Uri uri;final String mime,sha;
        Entry(Uri u,String type,String hash){uri=u;mime=type;sha=hash;}
    }
    static final class Tree {
        final Map<String,Uri> folders=new HashMap<>();
        final SortedMap<String,Entry> files=new TreeMap<>();
        final Set<String> visited=new HashSet<>();
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        versions=new File(getNoBackupFilesDir(),"snapshots");
        if(b!=null){selected=b.getString("id","");String u=b.getString("left");if(u!=null)left=Uri.parse(u);}
        String mode=getIntent().getStringExtra("task");
        if("sync".equals(mode)){
            showPage("Сверка папок","Выберите две доступные папки, включая сетевые хранилища Android. Новые файлы можно перенести в обе стороны. Различающиеся версии останутся на месте.");
            action("Выбрать первую папку",()->pick(LEFT));
            action("Выбрать вторую и сравнить",()->{if(left==null)status.setText("Сначала выберите первую папку");else pick(RIGHT);});
        }else if("hash".equals(mode)){
            showPage("Контроль файлов","Отметьте несколько документов. Первая проверка задаёт эталон для повторной сверки в этом окне.");
            action("Вычислить SHA-256",()->pick(BATCH));
            action("Сверить с первым набором",()->{if(reference.isEmpty())status.setText("Сначала вычислите хеши");else pick(7);});
            action("Загрузить SHA256SUMS",()->pick(IMPORT));
            action("Сверить папку с эталоном",()->{if(reference.isEmpty())status.setText("Сначала загрузите эталон");else pick(VERIFY_TREE);});
            action("Сохранить список SHA256SUMS",()->{if(!report.isEmpty())saveAs(EXPORT,"SHA256SUMS");else status.setText("Список пока пуст");});
        }else{
            showPage("Версии файлов","Снимки хранятся внутри приложения до удаления. Сохраните важные версии отдельно перед удалением приложения.");
            action("Автокопии перед перемещением в корзину    ▾",()->new FieldDialog(this)
                .setTitle("Лимит копий отдельных файлов · "+AutoVersions.limit(this)+" МиБ")
                .setItems(new String[]{"Выключить","16 МиБ","64 МиБ","256 МиБ","1 ГиБ"},(d,i)->{
                    int mb=AutoVersions.LIMITS[i];
                    getSharedPreferences(AutoVersions.PREF,0).edit().putInt("limit",mb).apply();
                    status.setText(mb==0?"Автокопии отключены":"Лимит "+mb+" МиБ. Старые автокопии удаляются при заполнении. Папки и ссылки пропускаются.");
                }).show());
            action("Сохранить текущую версию",()->pick(SNAP));
            action("Просмотреть и восстановить",this::list);
        }
    }
    @Override protected void onSaveInstanceState(Bundle b){
        b.putString("id",selected);if(left!=null)b.putString("left",left.toString());super.onSaveInstanceState(b);
    }
    private void pick(int code){
        boolean tree=code==LEFT||code==RIGHT||code==VERIFY_TREE;
        Intent i=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);
        if(!tree)i.setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,code==BATCH||code==7);
        startActivityForResult(i,code);
    }
    private void saveAs(int code,String name){
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(code==EXPORT?"text/plain":"application/octet-stream").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,name),code);
    }
    static String valid(String name)throws IOException{
        if(name==null||name.trim().isEmpty()||name.equals(".")||name.equals("..")||name.matches("(?s).*[\\\\/\\p{Cntrl}].*"))throw new IOException("Недопустимое имя");
        return name;
    }
    String name(Uri u)throws IOException{
        try(Cursor c=getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(c!=null&&c.moveToFirst())return valid(c.getString(0));
        }
        throw new IOException("Нет имени файла");
    }
    static String digest(InputStream src,OutputStream dst)throws Exception{
        if(src==null)throw new IOException("Ошибка чтения");
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        byte[] buf=new byte[65536];
        for(int n;(n=src.read(buf))!=-1;){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            sha.update(buf,0,n);if(dst!=null)dst.write(buf,0,n);
        }
        return String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,sha.digest()));
    }
    String hash(Uri u)throws Exception{
        try(InputStream in=getContentResolver().openInputStream(u)){return digest(in,null);}
    }
    String snapshot(Uri u)throws Exception{
        if(!versions.isDirectory()&&!versions.mkdirs())throw new IOException("Хранилище недоступно");
        String id=System.currentTimeMillis()+"-"+UUID.randomUUID();
        File data=new File(versions,id),desc=new File(versions,id+".json");
        try{
            String sha;
            try(InputStream in=getContentResolver().openInputStream(u);FileOutputStream out=new FileOutputStream(data)){
                sha=digest(in,out);out.getFD().sync();
            }
            JSONObject doc=new JSONObject().put("name",name(u)).put("sha",sha).put("date",System.currentTimeMillis());
            try(FileOutputStream out=new FileOutputStream(desc)){out.write(doc.toString().getBytes("UTF-8"));out.getFD().sync();}
            return "Снимок сохранён • "+doc.getString("name")+"\n"+sha;
        }catch(Exception e){data.delete();desc.delete();throw e;}
    }
    JSONObject meta(String id)throws Exception{
        return new JSONObject(new String(java.nio.file.Files.readAllBytes(new File(versions,id+".json").toPath()),"UTF-8"));
    }
    void list(){
        work(()->{
            File[] items=versions.listFiles((d,n)->n.endsWith(".json"));
            if(items==null&&!java.nio.file.Files.notExists(versions.toPath()))throw new IOException("Не удалось прочитать папку снимков");
            TreeMap<String,String> result=new TreeMap<>(Collections.reverseOrder());
            if(items!=null)for(File f:items){
                String id=f.getName().replace(".json","");
                try{
                    JSONObject doc=meta(id);
                    result.put(id,(doc.optBoolean("auto")?"Авто · ":"")+doc.getString("name")+"\n"+java.text.DateFormat.getDateTimeInstance().format(new Date(doc.getLong("date")))+" · "+doc.getString("sha").substring(0,10));
                }catch(Exception ignored){result.put(id,"Повреждённая запись");}
            }
            return result;
        },items->{
            if(items.isEmpty()){status.setText("Снимков пока нет");return;}
            new FieldDialog(this).setTitle("Версии").setItems(items.values().toArray(new String[0]),(d,k)->{
                String id=new ArrayList<>(items.keySet()).get(k);selected=id;
                new FieldDialog(this).setTitle(items.get(id)).setItems(new String[]{"Восстановить копию","Пробное восстановление","Удалить снимок"},(x,n)->{
                    if(n<2)work(()->{
                        JSONObject doc=meta(id);
                        String title=valid(doc.getString("name"));
                        String check=RestoreTrial.check(getCacheDir(),new File(versions,id),doc.getString("sha"),FileOutputStream::new);
                        return new String[]{title,check};
                    },result->{
                        status.setText(result[1]);
                        if(n==0)confirm("Сохранить отдельную копию?",result[0]+"\n"+result[1],()->saveAs(RESTORE,result[0]));
                    });
                    else confirm("Удалить снимок?",items.get(id),()->{
                        File data=new File(versions,id);
                        boolean ok=(!data.exists()||data.delete())&&new File(versions,id+".json").delete();
                        status.setText(ok?"Снимок удалён":"Не удалось удалить");
                    });
                }).show();
            }).show();
        });
    }
    private void walk(Tree t,Uri parent,String prefix,int depth)throws Exception{
        String id=DocumentsContract.getDocumentId(parent);
        if(depth>40||!t.visited.add(id)||t.visited.size()>4096)throw new IOException("Слишком глубокое дерево или цикл");
        t.folders.put(prefix,parent);
        ArrayList<RunnableEntry> rows=new ArrayList<>();
        try(Cursor c=getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(parent,id),PROJECTION,null,null,null)){
            if(c==null)throw new IOException("Папка недоступна");
            HashSet<String> unique=new HashSet<>();
            while(c.moveToNext()){
                String name=valid(c.getString(1));
                if(!unique.add(name)||rows.size()>=10000)throw new IOException("Повтор имени или слишком много файлов");
                rows.add(new RunnableEntry(DocumentsContract.buildDocumentUriUsingTree(parent,c.getString(0)),prefix+name,c.getString(2)));
            }
        }
        for(RunnableEntry r:rows){
            if(Thread.currentThread().isInterrupted())throw new CancellationException();
            if(Document.MIME_TYPE_DIR.equals(r.type))walk(t,r.uri,r.name+"/",depth+1);
            else{
                if(t.files.size()>=10000)throw new IOException("Более 10 000 файлов");
                t.files.put(r.name,new Entry(r.uri,r.type,hash(r.uri)));
            }
        }
    }
    static final class RunnableEntry {
        final Uri uri;final String name,type;
        RunnableEntry(Uri u,String n,String t){uri=u;name=n;type=t;}
    }
    Tree tree(Uri root)throws Exception{
        Tree t=new Tree();walk(t,DocumentsContract.buildDocumentUriUsingTree(root,DocumentsContract.getTreeDocumentId(root)),"",0);return t;
    }
    Uri folder(Tree t,String prefix)throws Exception{
        if(t.folders.containsKey(prefix))return t.folders.get(prefix);
        String path=prefix.substring(0,prefix.length()-1);
        int i=path.lastIndexOf('/')+1;
        Uri parent=folder(t,path.substring(0,i));
        Uri u=DocumentsContract.createDocument(getContentResolver(),parent,Document.MIME_TYPE_DIR,path.substring(i));
        if(u==null||!name(u).equals(path.substring(i)))throw new IOException("Конфликт папок • "+path);
        t.folders.put(prefix,u);return u;
    }
    int add(Tree from,Tree to)throws Exception{
        int total=0;
        for(String path:from.files.keySet()){
            if(to.files.containsKey(path)||to.folders.containsKey(path+"/"))continue;
            Entry e=from.files.get(path);
            int k=path.lastIndexOf('/')+1;String label=path.substring(k);
            Uri parent=folder(to,path.substring(0,k));
            ContentResolver cr=getContentResolver();
            Uri out=DocumentsContract.createDocument(cr,parent,e.mime==null?"application/octet-stream":e.mime,label);
            if(out==null)throw new IOException("Создание файла • "+path);
            try{
                if(!name(out).equals(label))throw new IOException("Имя занято • "+path);
                try(InputStream in=cr.openInputStream(e.uri);OutputStream dst=cr.openOutputStream(out)){
                    if(dst==null||!e.sha.equals(digest(in,dst)))throw new IOException("Исходник изменился");
                }
                if(!hash(out).equals(e.sha))throw new IOException("SHA-256 не совпал • "+path);
                total++;
            }catch(Exception ex){try{DocumentsContract.deleteDocument(cr,out);}catch(Exception ignored){}throw ex;}
        }
        return total;
    }
    String describe(Entry e){
        try(Cursor row=getContentResolver().query(e.uri,new String[]{Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED},null,null,null)){
            if(row!=null&&row.moveToFirst())return (row.isNull(0)?"—":row.getLong(0)+" Б")+" · "+
                (row.isNull(1)?"—":java.text.DateFormat.getDateTimeInstance().format(new Date(row.getLong(1))));
        }catch(RuntimeException ignored){}
        return "Размер и дата недоступны";
    }
    void conflicts(Tree a,Tree b){
        List<String> paths=new ArrayList<>();
        for(String path:a.files.keySet())if(b.files.containsKey(path)&&!a.files.get(path).sha.equals(b.files.get(path).sha))paths.add(path);
        if(paths.isEmpty())return;
        new FieldDialog(this).setTitle("Разные версии · "+paths.size()).setItems(paths.toArray(new String[0]),(dialog,pos)->{
            String path=paths.get(pos);
            Entry first=a.files.get(path),second=b.files.get(path);
            work(()->new String[]{describe(first)+"\nSHA-256  "+first.sha,describe(second)+"\nSHA-256  "+second.sha},info->{
                String[] options={"Оставить обе в обеих папках","Скопировать первую во вторую\n"+info[0],"Скопировать вторую в первую\n"+info[1],"Пропустить"};
                new FieldDialog(this).setTitle(path+" · без перезаписи").setItems(options,(d,choice)->{
                    if(choice==3)return;
                    work(()->{
                        int saved=0;
                        if(choice!=2)saved+=saveVariant(path,first,b);
                        if(choice!=1)saved+=saveVariant(path,second,a);
                        return "Дополнительные копии · "+saved+". Исходные файлы сохранены.";
                    },status::setText);
                }).show();
            });
        }).show();
    }
    int saveVariant(String path,Entry entry,Tree dest)throws Exception{
        int dot=path.lastIndexOf('.');
        if(dot<=path.lastIndexOf('/')+1)dot=path.length();
        String name=path.substring(0,dot)+" ("+entry.sha.substring(0,12)+")"+path.substring(dot);
        if(dest.files.containsKey(name)&&!dest.files.get(name).sha.equals(entry.sha))throw new IOException("Имя копии занято");
        Tree subset=new Tree();subset.files.put(name,entry);
        return add(subset,dest);
    }
    static String comparison(Map<String,String> a,Map<String,String> b){
        int same=0,changed=0,extra=0;StringBuilder lines=new StringBuilder();
        for(String key:a.keySet()){
            boolean absent=!b.containsKey(key);
            if(!absent&&a.get(key).equals(b.get(key))){same++;continue;}
            if(!absent)changed++;
            if(lines.length()<5000)lines.append(absent?"\nТолько в первом • ":"\nРазличаются • ").append(key);
        }
        for(String key:b.keySet())if(!a.containsKey(key)){extra++;if(lines.length()<5000)lines.append("\nТолько во втором • ").append(key);}
        return "Совпадают "+same+" · различаются "+changed+" · только в первом "+(a.size()-same-changed)+" · только во втором "+extra+lines;
    }
    Map<String,String> hashes(Tree t){
        Map<String,String> a=new TreeMap<>();t.files.forEach((k,v)->a.put(k,v.sha));return a;
    }
    @Override protected void onActivityResult(int code,int result,Intent i){
        super.onActivityResult(code,result,i);if(result!=RESULT_OK||i==null)return;
        Uri u=i.getData();
        if(code==BATCH||code==7){
            List<Uri> files=new ArrayList<>();ClipData clip=i.getClipData();
            if(clip!=null)for(int k=0;k<clip.getItemCount();k++)files.add(clip.getItemAt(k).getUri());
            else if(u!=null)files.add(u);
            work(()->{
                TreeMap<String,String> set=new TreeMap<>();
                for(Uri uri:files)if(set.put(name(uri),hash(uri))!=null)throw new IOException("Повторяются имена. Выберите один каталог.");
                return set;
            },set->{
                if(code==BATCH){reference.clear();reference.putAll(set);}
                StringBuilder lines=new StringBuilder();set.forEach((n,h)->lines.append(h).append("  ").append(n).append('\n'));
                report=lines.toString();
                status.setText(code==BATCH?"Файлов • "+set.size()+"\n"+report.substring(0,Math.min(report.length(),4000)):comparison(reference,set));
            });return;
        }
        if(u==null)return;
        if(code==IMPORT)work(()->{
            try(InputStream in=getContentResolver().openInputStream(u)){return ChecksumList.read(in);}
        },map->{reference.clear();reference.putAll(map);report="";status.setText("Эталон загружен · "+map.size()+" файлов");});
        if(code==VERIFY_TREE)work(()->{
            if(reference.isEmpty())throw new IOException("Повторно выберите эталон");
            return comparison(reference,hashes(tree(u))).replace("Только в первом","Отсутствует").replace("Только во втором","Лишний")
                .replace("только в первом","отсутствуют").replace("только во втором","лишние");
        },status::setText);
        if(code==SNAP)work(()->snapshot(u),status::setText);
        if(code==RESTORE||code==EXPORT)work(()->{
            if(code==EXPORT&&report.isEmpty())throw new IOException("Выберите файлы повторно");
            RestoreTrial.requireEmpty(getContentResolver(),u);
            try(OutputStream out=getContentResolver().openOutputStream(u)){
                if(out==null)throw new IOException("Запись недоступна");
                if(code==RESTORE)try(InputStream in=new FileInputStream(new File(versions,selected))){
                    if(!digest(in,out).equals(meta(selected).getString("sha")))throw new IOException("Ошибка проверки");
                }else out.write(report.getBytes("UTF-8"));
            }
            if(code==RESTORE&&!hash(u).equals(meta(selected).getString("sha")))throw new IOException("Ошибка проверки результата");
            return "Копия записана";
        },status::setText);
        if(code==LEFT){left=u;status.setText("Теперь выберите вторую папку");}
        if(code==RIGHT&&left!=null)work(()->{
            Tree a=tree(left),b=tree(u);
            if(Objects.equals(left.getAuthority(),u.getAuthority())&&!Collections.disjoint(a.visited,b.visited))throw new IOException("Папки пересекаются");
            return new Tree[]{a,b};
        },t->{
            String text=comparison(hashes(t[0]),hashes(t[1]));status.setText(text);
            new FieldDialog(this).setTitle("Результат сверки").setItems(new String[]{"Перенести недостающие файлы","Разобрать разные версии","Закрыть"},(dlg,index)->{
            if(index==1){conflicts(t[0],t[1]);return;}
            if(index!=0)return;
            confirm("Скопировать недостающие файлы?",text+"\nСовпадающие пути не перезаписываются.",()->work(()->{
                int forward=add(t[0],t[1]),back=add(t[1],t[0]);
                return "Скопировано и проверено • туда "+forward+" · обратно "+back;
            },status::setText));
            }).show();
        });
    }
}
