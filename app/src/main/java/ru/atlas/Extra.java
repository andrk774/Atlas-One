package ru.atlas;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.provider.Settings;
import java.io.*;
import java.util.*;
final class Extra {
    static void rename(FilesActivity h,List<File> items){
        SharedPreferences p=h.getSharedPreferences("rename",0);
        h.ask("* имя · # номер · {дата} съёмка",p.getString("format","* - #"),pattern->{
            if(pattern.isEmpty())return;
            p.edit().putString("format",pattern).apply();preview(h,items,pattern,false,false);
        });
    }
    static void preview(FilesActivity h,List<File> items,String pattern,boolean fallback,boolean skip){
        List<String> missing=new ArrayList<>();
        h.task("Проверка имён",()->Changes.candidates(items,pattern,fallback,missing),plan->{
            if(!missing.isEmpty()&&!fallback&&!skip){
                h.choose("Нет EXIF • "+missing.size()+" · "+missing.get(0),new String[]{"Взять дату изменения","Пропустить без даты","Отмена"},n->{
                    if(n!=2)preview(h,items,pattern,n==0,n==1);
                });return;
            }
            if(plan.isEmpty()){h.toast("Нет изменений");return;}
            List<File> files=new ArrayList<>(plan.keySet());
            Set<File> names=new HashSet<>();String[] lines=new String[files.size()];boolean[] include=new boolean[files.size()];
            for(int i=0;i<files.size();i++){
                File src=files.get(i),dest=plan.get(src);
                boolean busy=dest.exists()||java.nio.file.Files.isSymbolicLink(dest.toPath());
                include[i]=!busy&&names.add(dest);
                lines[i]=src.getName()+" → "+dest.getName()+(include[i]?"":busy?" • занято":" • повтор");
            }
            new ru.tools.FieldDialog(h).setTitle("Переименование • "+files.size()+(missing.isEmpty()?"":(fallback?" · по дате изменения ":" · пропущено ")+missing.size()))
                .setMultiChoiceItems(lines,include,(d,i,on)->include[i]=on)
                .setNegativeButton("Отмена",null).setPositiveButton("Применить",(d,n)->{
                    Map<File,File> selected=new LinkedHashMap<>();
                    for(int i=0;i<include.length;i++)if(include[i])selected.put(files.get(i),plan.get(files.get(i)));
                    if(selected.isEmpty()){h.toast("Не выбраны файлы");return;}
                    h.task("Переименование",()->{Changes.rename(selected);return true;},ok->h.go(h.dir));
                }).show();
        });
    }
    static void edit(FilesActivity h,File src){
        if(!src.getName().toLowerCase(Locale.ROOT).endsWith(".zip")){h.toast("Правка доступна для ZIP");return;}
        h.choose("Изменить копию ZIP",new String[]{"Добавить файл из текущей папки","Переименовать запись","Удалить запись"},i->{
            if(i==0){
                List<File> choices=new ArrayList<>();
                for(File f:h.files)if(f.isFile()&&!f.equals(src))choices.add(f);
                if(choices.isEmpty()){h.toast("Поместите файл рядом с архивом");return;}
                h.choose("Добавить",choices.stream().map(File::getName).toArray(String[]::new),n->save(h,src,choices.get(n),null,null));
            }else h.task("Чтение ZIP",()->Packs.unpack(src,null,null,null,h::progress),entries->{
                entries.removeIf(e->e.folder);
                h.choose("Выберите запись",entries.stream().map(e->e.path).toArray(String[]::new),n->{
                    String path=entries.get(n).path;
                    if(i==1)h.ask("Новое имя",new File(path).getName(),name->save(h,src,null,path,name));
                    else save(h,src,null,path,null);
                });
            });
        });
    }
    static void save(FilesActivity h,File src,File add,String name,String replacement){
        h.ask("Сохранить копию ZIP","Копия-"+src.getName(),s->h.task("Правка и проверка",()->{
            File dest=Ops.child(h.dir,s.toLowerCase(Locale.ROOT).endsWith(".zip")?s:s+".zip");
            Changes.edit(src,dest,add,name,replacement);return true;
        },ok->h.go(h.dir)));
    }
    static void apps(FilesActivity h){
        PackageManager pm=h.getPackageManager();
        h.task("Список приложений",()->{
            Map<String,ApplicationInfo> list=new TreeMap<>();
            for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
                ApplicationInfo a=r.activityInfo.applicationInfo;list.put(a.loadLabel(pm)+"\n"+a.packageName,a);
            }
            return list;
        },list->{
            String[] labels=list.keySet().toArray(new String[0]);
            h.choose("Приложения • "+list.size(),labels,i->{
                ApplicationInfo info=list.get(labels[i]);String pkg=info.packageName;
                try{
                    String version=pm.getPackageInfo(pkg,0).versionName;
                    h.choose(info.loadLabel(pm)+" • "+version,new String[]{"Открыть","Сведения и удаление в Android","Экспорт APK в текущую папку"},n->{
                        try{
                            if(n==0)h.startActivity(pm.getLaunchIntentForPackage(pkg));
                            if(n==1)h.startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+pkg)));
                            if(n==2)h.task("Копирование APK",()->{
                                File target=Ops.child(h.dir,pkg+"-"+Ops.name(version));
                                File tmp=java.nio.file.Files.createTempDirectory(h.dir.toPath(),".apk-").toFile();
                                try{
                                    Ops.copy(new File(info.sourceDir),new File(tmp,"base.apk"),h::progress,0);
                                    if(info.splitSourceDirs!=null)for(String s:info.splitSourceDirs)Ops.copy(new File(s),Ops.child(tmp,new File(s).getName()),h::progress,0);
                                    Ops.move(tmp,target);
                                }finally{Ops.discard(tmp);}return target;
                            },h::go);
                        }catch(Exception e){h.error(e);}
                    });
                }catch(Exception e){h.error(e);}
            });
        });
    }
}
