package ru.paket;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import java.nio.file.*;
import java.security.MessageDigest;
class Installer {
    final Main h;
    final List<List<ApkPart>> queue=new ArrayList<>();
    final List<String> obb=new ArrayList<>();
    Set<String> selected;String mode="";
    File temp;long remaining;byte[] toc;int number;
    Installer(Main h){this.h=h;}
    static void remove(File dir){
        if(dir==null)return;File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();
    }
    void clear(){remove(temp);temp=null;queue.clear();obb.clear();toc=null;selected=null;}
    void entry(Intent data,boolean archive){
        List<Uri> paths=new ArrayList<>();ClipData clip=data.getClipData();
        if(clip!=null){for(int i=0;i<clip.getItemCount();i++)paths.add(clip.getItemAt(i).getUri());}
        else paths.add(data.getData());
        if(paths.isEmpty()||paths.size()>160||archive&&paths.size()!=1){h.toast("Проверьте число файлов");return;}
        for(Uri u:paths)if(u==null||!"content".equals(u.getScheme())){h.toast("Выберите файлы через Android");return;}
        h.toast("Читаю состав комплекта…");
        h.job(()->{try{stage(paths,archive);return true;}catch(Exception e){clear();throw e;}catch(LinkageError e){clear();throw new IOException("Модуль проверки недоступен");}},ok->next());
    }
    ApkPart extract(InputStream in,String name)throws Exception{
        if(name==null||name.trim().isEmpty())name="APK "+(number+1);
        if(++number>160||name.length()>512)throw new IOException("Лимит 160 APK");
        File file=new File(temp,"item"+number+".apk");
        try(OutputStream out=new FileOutputStream(file)){remaining-=Main.copy(in,out,remaining);}
        return new ApkPart(file,name);
    }
    void stage(List<Uri> paths,boolean archive)throws Exception{
        clear();number=0;temp=Files.createTempDirectory(h.getCacheDir().toPath(),"sets-").toFile();remaining=ApkSize.staging(temp.getUsableSpace(),false);
        if(archive||paths.size()>1)remaining=Math.min(remaining,SplitSet.LIMIT);
        Map<String,List<ApkPart>> groups=new LinkedHashMap<>();Set<String> names=new HashSet<>();
        for(Uri u:paths)try(InputStream in=h.getContentResolver().openInputStream(u)){
            if(!archive){
                String name="APK "+(number+1);
                try(android.database.Cursor c=h.getContentResolver().query(u,new String[]{"_display_name"},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}
                ApkPart p=extract(in,name);groups.computeIfAbsent(p.pkg,k->new ArrayList<>()).add(p);
            }else try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(in))){
                ZipEntry e;int entries=0;
                while((e=zip.getNextEntry())!=null){
                    if(++entries>10000)throw new IOException("Слишком много файлов");
                    String name=e.getName(),low=name.toLowerCase(Locale.ROOT);
                    if(low.endsWith(".apk")){
                        if(!names.add(name))throw new IOException("Повтор имени");
                        ApkPart p=extract(zip,name);groups.computeIfAbsent(p.pkg,k->new ArrayList<>()).add(p);
                    }else if(name.equals("toc.pb")){
                        if(toc!=null)throw new IOException("Повтор toc.pb в комплекте");
                        ByteArrayOutputStream out=new ByteArrayOutputStream();remaining-=Main.copy(zip,out,Math.min(remaining,4000000L));toc=out.toByteArray();
                    }else{
                        long size=Main.copy(zip,new OutputStream(){public void write(int n){}public void write(byte[] b,int off,int len){}},remaining);remaining-=size;
                        if(low.endsWith(".obb"))obb.add(name+" • "+Main.mb(size));
                    }
                }
            }
        }
        if(groups.isEmpty())throw new IOException("Нет APK. Для одиночного файла выберите «Отдельные APK»");
        queue.addAll(groups.values());mode="Ручной выбор";
        if(toc!=null&&groups.size()==1)try{
            LocaleList loc=h.getResources().getConfiguration().getLocales();List<String> langs=new ArrayList<>();
            for(int n=0;n<loc.size();n++)langs.add(loc.get(n).getLanguage());
            Set<String> matched=new Toc(Build.VERSION.SDK_INT,h.getResources().getDisplayMetrics().densityDpi,Arrays.asList(Build.SUPPORTED_ABIS),langs).choose(toc);
            if(names.containsAll(matched)){selected=matched;mode="Подбор по toc.pb";}
        }catch(Exception ignored){mode="Нужен ручной выбор • сложный toc.pb";}
    }
    void next(){
        if(queue.isEmpty()){clear();h.toast("Очередь завершена");return;}
        List<ApkPart> group=queue.get(0);
        boolean[] flags=new boolean[group.size()];
        long bases=group.stream().filter(p->p.split.isEmpty()).count();
        for(int j=0;j<flags.length;j++)flags[j]=selected!=null?selected.contains(group.get(j).name):bases==1;
        preview(group,flags);
    }
    void skip(){if(!queue.isEmpty())queue.remove(0);next();}
    void preview(List<ApkPart> group,boolean[] flags){
        String[] titles=group.stream().map(p->p.role()+" • "+Main.mb(p.file.length())+"\n"+p.name.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ")).toArray(String[]::new);
        new ru.tools.FieldDialog(h).setTitle(group.get(0).pkg+" • "+queue.size()+" в очереди\n"+mode+" • "+Build.SUPPORTED_ABIS[0]+" • "+h.getResources().getDisplayMetrics().densityDpi+" dpi")
            .setMultiChoiceItems(titles,flags,(d,i,on)->flags[i]=on)
            .setOnCancelListener(d->clear()).setNegativeButton("Отмена",(d,i)->clear())
            .setNeutralButton("Пропуск",(d,i)->skip()).setPositiveButton("Проверить",(d,i)->{
                List<ApkPart> chosen=new ArrayList<>();for(int j=0;j<flags.length;j++)if(flags[j])chosen.add(group.get(j));
                h.toast("Проверяю подписи и зависимости…");
                h.job(()->{try{return report(chosen);}catch(Exception e){return "⚠ "+e.getMessage();}},msg->{
                    boolean bad=msg.startsWith("⚠");
                    AlertDialog.Builder box=new ru.tools.FieldDialog(h).setTitle(bad?"Проверка не пройдена":"Проверка перед установкой").setMessage(msg).setNegativeButton("Назад",(x,y)->preview(group,flags)).setOnCancelListener(x->clear());
                    if(!bad)box.setPositiveButton("Передать Android",(x,y)->{
                        if(!h.pm.canRequestPackageInstalls()){
                            h.toast("Разрешите установку и вернитесь к проверке");
                            preview(group,flags);h.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+h.getPackageName())));return;
                        }
                        h.job(()->{try{install(chosen);return true;}catch(Exception e){InstallResult.log(h,"Сбой передачи");throw e;}},ok->{
                            queue.remove(0);
                            h.toast("Передано Android");
                            if(!queue.isEmpty())new ru.tools.FieldDialog(h).setMessage("После решения Android перейдите к следующему приложению. Осталось "+queue.size()).setPositiveButton("Далее",(q,z)->next()).setNegativeButton("Стоп",(q,z)->clear()).setOnCancelListener(q->clear()).show();
                            else clear();
                        });
                    });
                    else InstallResult.log(h,"Проверка комплекта не пройдена");
                    box.show();
                });
            }).show();
    }
    static void checkVersion(long installed,long candidate)throws IOException{
        if(candidate<installed)throw new IOException("Понижение версии запрещено. Установлен код "+installed+", выбран "+candidate);
    }
    String report(List<ApkPart> chosen)throws Exception{
        ApkPart base=ApkPart.validate(chosen,Build.VERSION.SDK_INT);
        long size=0;Set<String> perms=new TreeSet<>();
        for(ApkPart p:chosen){size+=p.file.length();perms.addAll(p.permissions);}
        long free=h.getFilesDir().getUsableSpace();
        if(free<size)throw new IOException("Недостаточно свободного места");
        StringBuilder s=new StringBuilder(base.pkg+" • "+chosen.size()+" APK\nКод версии "+base.version+" • API от "+base.sdk+"\nОбъём "+Main.mb(size)+"\nСвободно "+Main.mb(free)+"\nОриентир с запасом "+Main.mb(size*2+(32L<<20))+"\n");
        try{
            PackageInfo old=h.pm.getPackageInfo(base.pkg,h.flags());
            checkVersion(Main.version(old),base.version);
            long bytes=0;for(File f:Main.files(old.applicationInfo))bytes+=f.length();
            s.append("\nУстановлено "+Main.version(old)+" • "+Main.mb(bytes)+" • API от "+old.applicationInfo.minSdkVersion+"\n"+Workbench.delta(Workbench.perms(old),perms));
            String decision=base.updateStatus(old,Build.VERSION.SDK_INT);
            if(!ApkPart.compatible(decision))throw new IOException(decision+". Сохраните установленное приложение и его данные.");
            s.append("\n").append(decision);
        }catch(PackageManager.NameNotFoundException e){s.append("Нет видимой установленной версии.\nЗапросы разрешений "+perms);}
        if(!obb.isEmpty())s.insert(0,"OBB не устанавливаются. Загрузите ресурсы через приложение.\n"+String.join("\n",obb)+"\n");
        return s.toString()+"\n\nСверены подписи частей и SHA-256. Убедитесь, что доверяете источнику.";
    }
    void install(List<ApkPart> chosen)throws Exception{
        PackageInstaller installer=h.pm.getPackageInstaller();
        PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
        int id=installer.createSession(params);boolean done=false;
        try(PackageInstaller.Session session=installer.openSession(id)){
            for(ApkPart p:chosen){
                MessageDigest md=MessageDigest.getInstance("SHA-256");
                try(InputStream in=new java.security.DigestInputStream(new FileInputStream(p.file),md);OutputStream out=session.openWrite(p.file.getName(),0,p.file.length())){
                    Main.copy(in,out,p.file.length());session.fsync(out);
                }
                if(!MessageDigest.isEqual(p.hash,md.digest()))throw new IOException("Файл изменился");
            }
            PendingIntent callback=PendingIntent.getBroadcast(h,id,new Intent(h,InstallResult.class),PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0));
            InstallResult.log(h,InstallResult.tag(id)+"Записано и проверено • "+chosen.size()+" APK");
            session.commit(callback.getIntentSender());done=true;InstallResult.log(h,InstallResult.tag(id)+"Передано Android • "+chosen.size()+" APK");
        }finally{if(!done)installer.abandonSession(id);}
    }
}
