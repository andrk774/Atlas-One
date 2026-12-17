package ru.atlas;

import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;

final class RootText {
    static File snapshot(File file, File folder)throws IOException{
        File snapshot=new File(folder,"read-"+UUID.randomUUID()+".part");
        Root.export(file,snapshot);
        return snapshot;
    }
    static File backup(File folder,File file)throws Exception{
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(file.getPath().getBytes("UTF-8"));
        return new File(folder,"atlas-"+new java.math.BigInteger(1,hash).toString(16)+".bak");
    }
    // Pin the original inode across comparison and write. No remount, chmod or unlink.
    static String command(File file,File before,File after)throws IOException{
        String p=Root.path(file);
        return "p="+p+"; old="+Root.path(before)+"; new="+Root.path(after)+"; "+
            "[ -f \"$p\" ] && [ ! -L \"$p\" ] && [ -w \"$p\" ] || exit 1; "+
            "exec 3<\"$p\" || exit 1; fd=/proc/$$/fd/3; "+
            "d=\"$p\"; while [ -n \"$d\" ]; do [ ! -L \"$d\" ] || exit 1; d=${d%/*}; done; "+
            "[ \"$fd\" -ef \"$p\" ] && "+
            "[ \"$(/system/bin/stat -L -c %h \"$fd\")\" = 1 ] && "+
            "[ -r \"$new\" ] && [ -r \"$old\" ] || exit 1; "+
            "/system/bin/cmp -s \"$old\" \"$fd\" || { echo conflict; exit 0; }; "+
            "write_file() { /system/bin/cat <\"$1\" >\"$fd\" && /system/bin/cmp -s \"$1\" \"$fd\"; }; "+
            "if write_file \"$new\"; then echo saved; elif write_file \"$old\"; then echo restored; else echo failed; fi";
    }
    static void save(File file,File folder,File original,TextDocument document)throws Exception{
        File backup=backup(folder,file);
        File temp=File.createTempFile("write-",".tmp",folder);
        try{
            document.writeTo(temp);
            // Keep a previous backup when the file has already changed outside the editor.
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            Root.run("/system/bin/cmp -s "+Root.path(original)+" "+Root.path(file)+
                " && echo same || echo conflict",result,64,300);
            if(!"same".equals(result.toString("UTF-8").trim()))
                throw new IOException("Файл изменился или недоступен. Запись отменена.");
            File old=File.createTempFile("backup-",".tmp",folder);
            try{
                try(InputStream in=new FileInputStream(original);FileOutputStream out=new FileOutputStream(old)){
                    Ops.pipe(in,out,Long.MAX_VALUE);out.getFD().sync();
                }
                Ops.check();
                Files.move(old.toPath(),backup.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }finally{old.delete();}
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            try{Root.run(command(file,backup,temp),out,128,300);}
            catch(IOException e){throw new IOException("Запись не подтверждена. Проверьте файл и разрешения. Резервная копия сохранена.",e);}
            switch(out.toString("UTF-8").trim()){
                case "saved":return;
                case "conflict":throw new IOException("Файл изменился или недоступен. Запись отменена.");
                case "restored":throw new IOException("Не удалось записать изменения. Исходное содержимое восстановлено.");
                default:throw new IOException("Проверьте файл. Для восстановления откройте резервную копию.");
            }
        }finally{temp.delete();}
    }
}
