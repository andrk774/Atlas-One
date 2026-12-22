package ru.marshrut;
import android.net.Uri;
import android.util.AtomicFile;
import java.io.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;

final class TripBundle {
    static final int WITH_MAP=57,EXPORT=58;
    static AtomicFile local(Main h){return new AtomicFile(new File(h.getNoBackupFilesDir(),"trip.zip"));}
    static void copy(InputStream in,OutputStream out,int limit)throws IOException{
        if(in==null||out==null)throw new IOException("Нет доступа к файлу");
        byte[] buf=new byte[65536];int n;
        while((n=in.read(buf))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if((limit-=n)<0)throw new IOException("Выберите меньшую область карты");
            out.write(buf,0,n);
        }
    }
    static void build(OutputStream out,String points,InputStream map)throws Exception{
        JSONArray a=new JSONArray(points);
        if(a.length()<2)throw new IOException("Добавьте не менее двух остановок");
        if(points.getBytes(StandardCharsets.UTF_8).length>1048576)throw new IOException("Слишком много заметок");
        try(ZipOutputStream zip=new ZipOutputStream(new FilterOutputStream(out){public void close()throws IOException{flush();}
            public void write(byte[] b,int off,int n)throws IOException{out.write(b,off,n);}})){
            zip.putNextEntry(new ZipEntry("route.gpx"));zip.write(Gpx.track(a));zip.closeEntry();
            zip.putNextEntry(new ZipEntry("stops.json"));zip.write(points.getBytes(StandardCharsets.UTF_8));zip.closeEntry();
            if(map!=null){zip.putNextEntry(new ZipEntry("local.osm"));copy(map,zip,64<<20);zip.closeEntry();}
        }
    }
    static void menu(Main h){
        h.menu("Комплект поездки • GPX и текстовые заметки",new String[]{
            "Подготовить с картой .osm","Подготовить без карты","Проверить и открыть офлайн","Экспорт ZIP с координатами"},i->{
            if(i==2){
                h.work(()->load(local(h)),v->new ru.tools.FieldDialog(h).setTitle("Моя поездка")
                    .setMessage(v.summary+"\n\nПри открытии текущий маршрут перейдёт в резерв.")
                    .setPositiveButton("Открыть маршрут",(d,k)->{
                        h.finishNote();h.releaseAudio();
                        String before=h.stops.toString(),next=v.stops.toString();
                        if(!h.prefs.edit().putString("previous",before).putString("route",next).commit()){
                            h.say("Не удалось подтвердить сохранение. Проверьте место на устройстве.");return;
                        }
                        h.stops=v.stops;h.refresh();
                    }).setNegativeButton("Закрыть",null).show());return;
            }
            if(i==3){h.save("Atlas-Trip.zip","application/zip",EXPORT);return;}
            if(h.stops.length()<2){h.say("Добавьте две остановки");return;}
            h.confirm("Заменить локальный комплект? Сохранятся текущий маршрут и текстовые заметки. Аудио не включается.",()->{
                if(i==0)h.pick("*/*",WITH_MAP);else store(h,null);
            });
        });
    }
    static final class SavedTrip {
        final JSONArray stops;
        final String summary;
        SavedTrip(JSONArray stops,String summary){this.stops=stops;this.summary=summary;}
    }
    static String read(AtomicFile file)throws Exception{return load(file).summary;}
    static SavedTrip load(AtomicFile file)throws Exception{
        if(!file.getBaseFile().exists())throw new IOException("Сначала подготовьте поездку");
        try(ZipFile zip=new ZipFile(file.getBaseFile())){
            if(zip.getEntry("stops.json")==null||zip.getEntry("route.gpx")==null)throw new IOException("Не хватает остановок или GPX");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            try(InputStream in=zip.getInputStream(zip.getEntry("stops.json"))){copy(in,bytes,1<<20);}
            JSONArray list=new JSONArray(bytes.toString("UTF-8"));
            if(list.length()<2)throw new IOException("Не хватает остановок");
            bytes.reset();
            try(InputStream in=zip.getInputStream(zip.getEntry("route.gpx"))){copy(in,bytes,8<<20);}
            if(!java.util.Arrays.equals(bytes.toByteArray(),Gpx.track(list)))throw new IOException("GPX не совпадает с остановками");
            StringBuilder out=new StringBuilder("GPX и остановки • "+list.length()+"\n");
            for(int i=0;i<list.length();i++){
                JSONArray r=list.getJSONArray(i);
                if(!(Math.abs(r.getDouble(1))<=90&&Math.abs(r.getDouble(2))<=180))throw new IOException("Проверьте координаты");
                if(out.length()<12000)out.append("\n").append(i+1).append(". ").append(r.getString(0)).append(" • ").append(r.getString(1)).append(", ").append(r.getString(2));
            }
            if(zip.getEntry("local.osm")==null)return new SavedTrip(list,out+"\n\nНет карты .osm. Доступны точки и GPX.");
            try(InputStream in=zip.getInputStream(zip.getEntry("local.osm"))){
                FootPaths graph=FootPaths.read(in);
                if(graph.map.isEmpty())throw new IOException("Нет узлов OSM. Проверьте карту.");
                try{
                    out.append("\n\nПешком через остановки\n").append(graph.via(list));
                }catch(IOException outside){out.append("Пеший маршрут недоступен • ").append(outside.getMessage());}
                return new SavedTrip(list,out.toString());
            }
        }
    }
    static void save(AtomicFile target,File candidate)throws Exception{
        read(new AtomicFile(candidate));
        FileOutputStream f=target.startWrite();
        try{
            try(InputStream in=new FileInputStream(candidate)){copy(in,f,72<<20);}
            target.finishWrite(f);
        }catch(Exception e){target.failWrite(f);throw e;}
    }
    static void store(Main h,Uri uri){
        String points=h.stops.toString();
        h.work(()->{
            AtomicFile target=local(h);
            File candidate=File.createTempFile("trip-",".tmp",h.getCacheDir());
            try{
                try(InputStream in=uri==null?null:h.getContentResolver().openInputStream(uri);
                    FileOutputStream out=new FileOutputStream(candidate)){
                    if(uri!=null&&in==null)throw new IOException("Карта недоступна");
                    build(out,points,in);
                }
                save(target,candidate);
            }finally{candidate.delete();}
            return read(target);
        },v->h.show("Поездка сохранена",v));
    }
    static void export(Main h,Uri uri){
        h.work(()->{
            try(InputStream in=local(h).openRead();OutputStream out=h.getContentResolver().openOutputStream(uri,"wt")){copy(in,out,72<<20);}
            return "Комплект сохранён";
        },h::say);
    }
}
