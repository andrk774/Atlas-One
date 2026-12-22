package ru.torrent;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import org.json.*;

/** Native seeding requires a filesystem path, so only app-owned volumes are offered. */
final class TorrentFiles {
    static final int INPUT=424;
    private final Torrents owner;
    TorrentFiles(Torrents owner){this.owner=owner;}
    static Map<String,File> volumes(Context context){
        Map<String,File> result=new LinkedHashMap<>();
        for(File dir:context.getExternalFilesDirs(null))if(dir!=null){
            File root=new File(dir,"AtlasTorrents");result.put(root.getAbsolutePath(),root);
        }
        return result;
    }
    static File payload(Context context,Jobs jobs,Jobs.Item job)throws IOException{
        if(job.volume.isEmpty())return Jobs.child(jobs.downloads,job.id);
        File root=volumes(context).get(job.volume);
        if(root==null)throw new IOException("Подключите накопитель раздачи");
        return Jobs.child(root,job.id);
    }
    static void mirror(File from,File to)throws Exception{
        if(Files.isSymbolicLink(from.toPath()))throw new IOException("Нельзя переносить ссылку");
        if(from.isDirectory()){
            if(!to.mkdir())throw new IOException("Не удалось создать папку");
            File[] children=from.listFiles();if(children==null)throw new IOException("Папка недоступна");
            for(File child:children)mirror(child,Jobs.child(to,child.getName()));
            return;
        }
        if(!from.isFile()||!to.createNewFile())throw new IOException("Нужен обычный файл и свободное имя");
        byte[] sha;
        try(InputStream in=new FileInputStream(from);OutputStream out=new FileOutputStream(to)){
            sha=Storage.digest(in,out);
        }
        try(InputStream in=new FileInputStream(to)){
            if(!MessageDigest.isEqual(sha,Storage.digest(in,null)))throw new IOException("Копия не прошла проверку");
        }
    }
    void relocate(Jobs.Item item){
        List<File> options=new ArrayList<>(volumes(owner).values());
        options.removeIf(folder->folder.getAbsolutePath().equals(item.volume));
        if(options.isEmpty()){owner.toast("Нет другого доступного накопителя");return;}
        String[] labels=options.stream().map(File::getAbsolutePath).toArray(String[]::new);
        new ru.tools.FieldDialog(owner).setTitle("Папка для продолжения раздачи")
            .setItems(labels,(d,n)->new ru.tools.FieldDialog(owner).setTitle("Скопировать и сверить SHA-256?")
                .setMessage(labels[n]+"\nИсточник останется доступен. После проверки можно запустить раздачу из новой папки. При удалении приложения данные будут удалены.")
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Перенести",(x,k)->owner.task(()->{
                    Jobs jobs=owner.jobs;
                    if(Transfer.owns(item.id)||jobs.get(item.id)==null)throw new IOException("Сначала остановите задание");
                    File from=payload(owner,jobs,item);
                    File dest=Jobs.child(options.get(n),item.id);
                    if(!from.isDirectory()||dest.exists())throw new IOException("Нет исходной папки или место уже занято");
                    Engine.space(options.get(n),item.total,0);
                    File staged=Files.createTempDirectory(options.get(n).toPath(),".move-").toFile();
                    try{
                        File output=Jobs.child(staged,item.id);
                        mirror(from,output);
                        Jobs.Item fresh=jobs.get(item.id);
                        if(Transfer.owns(item.id)||fresh==null||!fresh.volume.equals(item.volume)||dest.exists()||!output.renameTo(dest))
                            throw new IOException("Задание изменилось. Исходные данные сохранены");
                        fresh.volume=labels[n];fresh.note="Проверено • доступна раздача с накопителя";
                        if(!jobs.prefs.edit().putString(fresh.id,fresh.json()).commit())throw new IOException("Не удалось сохранить путь");
                        return from;
                    }finally{Jobs.purge(staged);}
                },source->{
                    owner.refresh();
                    new ru.tools.FieldDialog(owner).setTitle("Копия проверена")
                        .setMessage("Старая папка • "+source+"\nУдалить старые данные?")
                        .setNegativeButton("Сохранить",null)
                        .setPositiveButton("Удалить старые",(dlg,b)->owner.task(()->{
                            Jobs.Item current=owner.jobs.get(item.id);
                            if(current==null||!current.volume.equals(labels[n])||!payload(owner,owner.jobs,current).isDirectory())
                                throw new IOException("Проверьте подключение накопителя");
                            Jobs.purge(source);return true;
                        },ok->owner.toast("Старая копия удалена"))).show();
                })).show()).show();
    }
    void inbox(){
        new ru.tools.FieldDialog(owner).setTitle("Входящая папка .torrent")
            .setMessage("Проверяется до 100 документов за запуск. Новые задания добавляются на паузе. Журнал хранит 200 последних попыток.")
            .setNeutralButton("Журнал",(d,k)->journal())
            .setNegativeButton("Отмена",null).setPositiveButton("Выбрать папку",(d,k)->
                owner.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),INPUT)).show();
    }
    JSONArray records(){
        try{return new JSONArray(owner.jobs.prefs.getString("inboxLog","[]"));}
        catch(JSONException invalid){return new JSONArray();}
    }
    void scan(Uri tree){
        owner.task(()->{
            Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            ContentResolver resolver=owner.getContentResolver();
            JSONArray log=records();int count=0;
            try(Cursor c=resolver.query(children,new String[]{"document_id","_display_name"},null,null,null)){
                if(c==null)throw new IOException("Нет доступа к папке");
                while(count<100&&c.moveToNext()){
                    String name=c.getString(1);
                    if(name==null||!name.toLowerCase(Locale.ROOT).endsWith(".torrent"))continue;
                    count++;
                    String outcome,id="";
                    try(InputStream in=resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)))){
                        byte[] data=Jobs.read(in);Engine.Meta meta=Engine.parse(null,data);id=meta.id;
                        if(owner.jobs.get(id)==null){owner.jobs.add(meta,null,data);outcome="Добавлено на паузе";}
                        else outcome="Уже в списке";
                    }catch(Exception failure){outcome="Ошибка чтения или импорта";}
                    log.put(new JSONArray().put(java.text.DateFormat.getDateTimeInstance().format(new Date())+" • "+name+"\n"+outcome).put(id));
                    if(log.length()>200)log.remove(0);
                    owner.jobs.prefs.edit().putString("inboxLog",log.toString()).apply();
                }
            }
            return count;
        },count->{if(count==0)owner.toast("Документов .torrent нет");else journal();});
    }
    void journal(){
        JSONArray log=records();
        if(log.length()==0){owner.toast("Журнал пуст");return;}
        String[] labels=new String[log.length()];
        for(int i=0;i<labels.length;i++)labels[i]=log.optJSONArray(log.length()-1-i).optString(0);
        new ru.tools.FieldDialog(owner).setTitle("Журнал импорта").setItems(labels,(d,n)->{
            Jobs.Item job=owner.jobs.get(log.optJSONArray(log.length()-1-n).optString(1));
            if(job==null)owner.toast("Нет связанной задачи");else owner.tools.detail(job);
        }).setNegativeButton("Закрыть",null).show();
    }
}
