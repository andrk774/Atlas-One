package ru.atlas;
import android.content.*;
import android.net.Uri;
import android.media.ExifInterface;
import java.io.*;
import java.nio.file.*;
import java.util.*;
class Plus {
    static void send(FilesActivity h,List<File> files,boolean install){
        if(h.root||files.isEmpty())return;
        String app=install?"ru.paket":"ru.most";
        try{
            ClipData clip=null;
            for(File f:files){
                Ops.regular(f);if(!f.isFile())throw new IOException("Выберите файлы");
                Uri u=Share.uri(f);
                if(clip==null)clip=ClipData.newRawUri("Архив",u);else clip.addItem(new ClipData.Item(u));
            }
            Intent i=new Intent(install?"ru.paket.INSTALL_SET":"ru.most.SEND").setClassName("ru.atlas.one",app+".Main").addFlags(1);
            i.setData(clip.getItemAt(0).getUri());i.setClipData(clip);h.startActivity(i);
        }catch(ActivityNotFoundException e){h.toast("Установите "+(install?"«Пакет»":"«Мост»"));}catch(Exception e){h.error(e);}
    }
    static void add(FilesActivity h,File f){
        if(!f.isFile())return;
        h.ask("Заметка",h.settings.getString("memo"+f,""),note->{
            Set<String> set=new TreeSet<>(h.settings.getStringSet("shelf",Collections.emptySet()));set.add(f.getPath());
            h.settings.edit().putStringSet("shelf",set).putString("memo"+f,note).apply();h.toast("Добавлено");
        });
    }
    static void collection(FilesActivity h){
        Set<String> set=new TreeSet<>(h.settings.getStringSet("shelf",Collections.emptySet()));
        List<File> files=new ArrayList<>();List<String> names=new ArrayList<>(Arrays.asList("Добавить файл","Поделиться подборкой"));
        for(String s:set){files.add(new File(s));names.add(s+"\n"+h.settings.getString("memo"+s,""));}
        h.choose("Подборка",names.toArray(new String[0]),n->{
            if(n==0){h.tools.pick(f->add(h,f));return;}
            if(n==1){
                try{
                    ArrayList<Uri> uris=new ArrayList<>();
                    for(File f:files)if(f.isFile()&&!Files.isSymbolicLink(f.toPath())&&f.getCanonicalFile().equals(f))uris.add(Share.uri(f));
                    if(uris.isEmpty()){h.toast("Нет доступных файлов");return;}
                    h.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris).addFlags(1),"Поделиться"));
                }catch(Exception e){h.error(e);}return;
            }
            File f=files.get(n-2);
            h.choose(f.getName(),new String[]{"Открыть папку","Изменить заметку","Убрать"},k->{
                if(k==0)h.go(f.getParentFile());
                if(k==1)add(h,f);
                if(k==2){set.remove(f.getPath());h.settings.edit().putStringSet("shelf",set).remove("memo"+f).apply();}
            });
        });
    }
    static Map<String,File> scan(File root)throws Exception{
        Map<String,File> files=new TreeMap<>();
        Packs.visit(root,"",(f,s)->{
            if(files.size()>20000)throw new IOException("Больше 20 000 объектов");
            if(!root.equals(f))files.put(root.toPath().relativize(f.toPath()).toString(),f);
        },0);return files;
    }
    static void compare(FilesActivity h){
        File a=new File(h.settings.getString("left",""));
        h.choose("Папки • SHA-256",new String[]{"Запомнить текущую как A","Сравнить с A • "+a},n->{
            if(n==0){h.settings.edit().putString("left",h.dir.getPath()).apply();h.toast("Перейдите во вторую папку");return;}
            if(!a.isDirectory()){h.toast("Сначала запомните A");return;}
            File b=h.dir;
            h.task("Сравнение папок",()->{
                Map<String,File> x=scan(a),y=scan(b);Set<String> names=new TreeSet<>(x.keySet());names.addAll(y.keySet());
                StringBuilder out=new StringBuilder("A • "+a+"\nБ • "+b+"\n");int diff=0;
                for(String k:names){
                    Ops.check();File l=x.get(k),r=y.get(k);
                    String state=l==null?"Только Б":r==null?"Только A":l.isDirectory()!=r.isDirectory()?"Конфликт типов":l.isFile()&&(l.length()!=r.length()||!Arrays.equals(Ops.digest(l),Ops.digest(r)))?"Изменён":null;
                    if(state==null)continue;
                    diff++;if(out.length()>100000)continue;
                    out.append("\n"+state+" • "+k);
                    if(state.equals("Изменён")&&Packs.ext(l).matches("txt|md|csv|json|xml")&&Math.max(l.length(),r.length())<64000){
                        String[] first=Tools.read(l,64000).split("\n",-1),second=Tools.read(r,64000).split("\n",-1);
                        for(int i=0;i<Math.max(first.length,second.length)&&out.length()<100000;i++){
                            String one=i<first.length?first[i]:"",two=i<second.length?second[i]:"";
                            if(!one.equals(two))out.append("\n"+(i+1)+"  − "+one+"\n    + "+two);
                        }
                    }
                }return "Отличий • "+diff+"\n"+out+(out.length()>100000?"\nСписок сокращён":"");
            },s->h.tools.hub.report("Сравнение",s));
        });
    }
    static void clean(FilesActivity h,File f){
        h.task("Копия JPEG",()->{
            File tmp=File.createTempFile(".clean-",".jpg",h.dir);
            try{
                int rotation=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
                android.graphics.BitmapFactory.Options o=new android.graphics.BitmapFactory.Options();o.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeFile(f.getPath(),o);
                if(!"image/jpeg".equals(o.outMimeType)||o.outWidth<=0||(long)o.outWidth*o.outHeight>16000000)throw new IOException("Нужен JPEG до 16 Мп");
                android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeFile(f.getPath());
                if(image==null)throw new IOException("Ошибка JPEG");
                try(OutputStream out=new FileOutputStream(tmp)){if(!image.compress(android.graphics.Bitmap.CompressFormat.JPEG,96,out))throw new IOException();}finally{image.recycle();}
                ExifInterface exif=new ExifInterface(tmp.getPath());exif.setAttribute(ExifInterface.TAG_ORIENTATION,""+rotation);exif.saveAttributes();
                Ops.move(tmp,Ops.child(h.dir,"clean-"+f.getName()+".jpg"));return true;
            }finally{tmp.delete();}
        },ok->h.go(h.dir));
    }
}
