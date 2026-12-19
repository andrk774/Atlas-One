package ru.atlas.one;

import java.io.*;
import java.nio.file.Files;
import android.content.ContentResolver;
import android.net.Uri;

public final class RestoreTrial {
    interface Writer { OutputStream open(File f) throws IOException; }
    static String check(File dir,File source,String expected,Writer writer)throws Exception{
        if(!source.isFile() || Files.isSymbolicLink(source.toPath()))throw new IOException("Копия недоступна");
        if(dir.getUsableSpace()<source.length())throw new IOException("Недостаточно места для проверки");
        File trial=Files.createTempDirectory(dir.toPath(),"restore-").toFile();
        File copy=new File(trial,"data");
        try{
            String actual;
            try(InputStream in=new FileInputStream(source);OutputStream out=writer.open(copy)){
                actual=DocumentsPage.digest(in,out);
                if(out instanceof FileOutputStream)((FileOutputStream)out).getFD().sync();
            }
            try(InputStream in=new FileInputStream(copy)){
                String restored=DocumentsPage.digest(in,null);
                if(!expected.equals(actual)||!expected.equals(restored))
                    throw new IOException("Расхождение SHA-256\nОжидалось "+expected+"\nСнимок "+actual+"\nКопия "+restored);
                return "Пробная копия проверена • "+copy.length()+" байт\nSHA-256 совпадает\n"+restored;
            }
        }finally{Files.deleteIfExists(copy.toPath());Files.deleteIfExists(trial.toPath());}
    }
    public static void requireEmpty(ContentResolver resolver,Uri uri)throws IOException{
        try(InputStream in=resolver.openInputStream(uri)){
            if(in==null||in.read()!=-1)throw new IOException("Выберите новый пустой файл. Перезапись отменена.");
        }
    }
}
