package ru.unity;

import android.graphics.Bitmap;
import android.util.JsonWriter;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

final class Exporter {
    static final class Picture {
        final int[] pixels;
        final Bitmap bitmap;
        Picture(int[] pixels,Texture t){
            this.pixels=pixels;
            bitmap=Bitmap.createBitmap(pixels,t.width,t.height,Bitmap.Config.ARGB_8888);
        }
    }
    static Picture picture(Catalog catalog,Catalog.Entry entry)throws IOException{
        int[] pixels=catalog.decode(entry);check();return new Picture(pixels,entry.tex);
    }
    interface Update{void show(int completed,int total);}
    static int archive(Catalog catalog,List<Catalog.Entry> list,File target,Update update)throws IOException{
        int success=0;
        try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(target)))){
            zip.setLevel(1);
            StringWriter metadata=new StringWriter();
            JsonWriter json=new JsonWriter(metadata);
            json.beginArray();
            for(int n=0;n<list.size();n++){
                check();Catalog.Entry entry=list.get(n);Texture t=entry.tex;
                String reason=t.issue,filename=entry.exportName(n+1);
                int[] pixels=null;
                if(reason==null)try{pixels=catalog.decode(entry);}
                catch(InterruptedIOException ex){throw ex;}
                catch(IOException|RuntimeException ex){reason=Catalog.message(ex);}
                json.beginObject().name("texture").value(t.name).name("pathId").value(Long.toString(t.id))
                    .name("width").value(t.width).name("height").value(t.height)
                    .name("format").value(Pixels.label(t.format)).name("unity").value(t.version)
                    .name("source").value(entry.src.path).name("node").value(t.node);
                if(pixels!=null){
                        need(target.getParentFile().getUsableSpace()>16L*MB+4L*t.width*t.height,"Недостаточно места для ZIP");
                        zip.putNextEntry(new ZipEntry(filename));Png.write(pixels,t.width,t.height,zip);zip.closeEntry();
                        json.name("file").value(filename);success++;
                }else json.name("error").value(reason);
                json.endObject();need(metadata.getBuffer().length()<=4*MB,"Слишком много строк для описи. Уточните поиск.");
                update.show(n+1,list.size());
            }
            json.endArray();json.close();
            need(success>0,"Не удалось экспортировать выбранные текстуры");
            zip.putNextEntry(new ZipEntry("textures.json"));zip.write(metadata.toString().getBytes("UTF-8"));zip.closeEntry();
        }
        return success;
    }
}
