package ru.atlas;

import android.content.Intent;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.text.DateFormat;
import org.json.JSONObject;
import ru.atlas.one.AutoVersions;

/** File-specific timeline. The general versions page also sees these records. */
final class FileHistory {
    final FilesActivity host;
    final File source,folder;
    FileHistory(FilesActivity h,File src){
        host=h;source=src;
        folder=new File(h.getNoBackupFilesDir(),"snapshots");
    }

    static void hub(FilesActivity h){
        h.choose("История и версии",new String[]{"Версии файлов · все снимки","Журнал изменений папок","Автокопии текстового редактора","Версии файла в папке"},i->{
            if(i==0)h.startActivity(new Intent(h,ru.atlas.one.DocumentsPage.class));
            if(i==1)h.tools.journal();
            if(i==2)settings(h);
            if(i==3)h.tools.pick(f->new FileHistory(h,f).show());
        });
    }
    static void settings(FilesActivity h){
        int now=AutoVersions.editLimit(h);
        h.choose("До сохранения текста · "+(now==0?"выключено":now+" МиБ"),new String[]{"Выключить","16 МиБ","64 МиБ","256 МиБ","1 ГиБ"},n->{
            int limit=new int[]{0,16,64,256,1024}[n];
            if(limit==0){AutoVersions.editLimit(h,0);h.toast("Автокопии редактора выключены");return;}
            h.confirm("Хранить предыдущий текст?","Перед сохранением изменённого файла в редакторе Атлас создаст приватную копию. Общий лимит для редактора · "+limit+" МиБ. Старые автокопии редактора будут вытесняться. Для файла больше лимита понадобится подтверждение записи без версии. Файлы root исключены.","Включить",()->AutoVersions.editLimit(h,limit));
        });
    }
    static final class Version {
        final File file;
        final String hash,label;
        Version(File file,JSONObject meta)throws Exception{
            this.file=file;hash=meta.getString("sha");
            String reason=meta.optString("reason");
            String kind="trash".equals(reason)?"До корзины":"edit".equals(reason)?"До правки":"Вручную";
            label=DateFormat.getDateTimeInstance().format(new Date(meta.getLong("date")))+"\n"+kind+" · "+Ops.size(file.length())+" · "+hash.substring(0,10);
        }
    }
    static List<Version> list(File folder,File source)throws IOException{
        List<Version> versions=new ArrayList<>();
        File[] files=folder.listFiles((dir,name)->name.endsWith(".json"));
        if(files==null)return versions;
        Arrays.sort(files,Comparator.comparing(File::getName).reversed());
        for(File desc:files){
            Ops.check();
            try{
                if(desc.length()>65536||Files.isSymbolicLink(desc.toPath()))continue;
                JSONObject doc=new JSONObject(new String(Files.readAllBytes(desc.toPath()),"UTF-8"));
                if(!source.getAbsolutePath().equals(doc.optString("path")))continue;
                File content=new File(folder,desc.getName().replace(".json",""));
                if(content.isFile()&&!Files.isSymbolicLink(content.toPath()))versions.add(new Version(content,doc));
            }catch(Exception ignored){/* Other versions remain usable. */}
        }
        return versions;
    }
    static File restore(Version version,File parent,String name)throws IOException{
        if(!parent.isDirectory()||!parent.getCanonicalFile().equals(parent.getAbsoluteFile()))throw new IOException("Папка изменилась");
        File destination=Ops.child(parent,name);
        File temp=Ops.child(parent,".atlas-"+UUID.randomUUID());
        try{
            Ops.copy(version.file,temp,n->{},0);
            String sha=String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,Ops.digest(temp)));
            if(!version.hash.equals(sha))throw new IOException("Снимок повреждён");
            Ops.move(temp,destination);
            return destination;
        }finally{temp.delete();}
    }
    static String compare(Version a,Version b)throws IOException{
        StringBuilder out=new StringBuilder();
        for(Version v:new Version[]{a,b}){
            String sha=String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,Ops.digest(v.file)));
            if(!sha.equals(v.hash))throw new IOException("Контрольная сумма снимка изменилась");
            out.append(v.label).append("\nSHA-256  ").append(sha).append("\n\n");
        }
        if(a.hash.equals(b.hash))return out+"Содержимое одинаковое";
        if(Math.max(a.file.length(),b.file.length())>524288)return out+"Для построчного просмотра выберите текст до 512 КиБ";
        String x=new String(Files.readAllBytes(a.file.toPath()),"UTF-8"),y=new String(Files.readAllBytes(b.file.toPath()),"UTF-8");
        if(x.indexOf(0)>=0||y.indexOf(0)>=0||x.contains("�")||y.contains("�"))return out+"Двоичные данные или другая кодировка";
        try(BufferedReader one=new BufferedReader(new StringReader(x));BufferedReader two=new BufferedReader(new StringReader(y))){
            int differences=0;
            for(int i=1;;i++){
                String l=one.readLine(),r=two.readLine();if(l==null&&r==null)break;
                if(Objects.equals(l,r))continue;
                if(++differences>150||out.length()>32000){out.append("… показано начало различий");break;}
                out.append("Строка ").append(i).append("\n");
                if(l!=null)out.append("− ").append(l.substring(0,Math.min(512,l.length()))).append("\n");
                if(r!=null)out.append("+ ").append(r.substring(0,Math.min(512,r.length()))).append("\n");
            }
            if(differences==0)out.append("Различаются окончания строк");
        }
        return out.toString();
    }
    void show(){
        if(!source.isFile()||TrashStore.inTrash(source)){host.toast("Выберите обычный файл");return;}
        host.task("История файла",()->list(folder,source),versions->{
            List<String> entries=new ArrayList<>(Arrays.asList("Сохранить текущую версию","Автокопии редактора","Все снимки и журнал"));
            for(Version version:versions)entries.add(version.label);
            if(versions.size()>1)entries.add(0,"Сравнить две версии");
            host.choose(source.getName()+" · версий "+versions.size(),entries.toArray(new String[0]),i->{
                if(versions.size()>1&&i==0){
                    String[] names=versions.stream().map(v->v.label).toArray(String[]::new);
                    host.choose("Первая версия",names,a->host.choose("Вторая версия",names,b->
                        host.task("Сравнение",()->compare(versions.get(a),versions.get(b)),result->
                            new ru.tools.FieldDialog(host).setTitle("Изменения по строкам").setMessage(result).setPositiveButton("Закрыть",null).show())));
                    return;
                }
                if(versions.size()>1)i--;
                if(i==0)host.task("Сохранение версии",()->{AutoVersions.manual(host,source);return true;},ok->show());
                else if(i==1)settings(host);
                else if(i==2)hub(host);
                else{
                    Version version=versions.get(i-3);
                    host.ask("Восстановить рядом · без перезаписи","Копия-"+source.getName(),name->
                        host.task("Восстановление",()->restore(version,source.getParentFile(),name),copy->{
                            host.toast("SHA-256 совпадает · "+copy.getName());host.go(copy.getParentFile());
                        }));
                }
            });
        });
    }
}
