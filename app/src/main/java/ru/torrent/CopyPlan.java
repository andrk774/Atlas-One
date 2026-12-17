package ru.torrent;

import android.util.AtomicFile;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Keep the selected paths and original hashes private until the verified export completes. */
final class CopyPlan {
    private final File dir;
    private final Jobs.Item job;
    private final AtomicFile plan;
    CopyPlan(Jobs jobs,Jobs.Item item)throws IOException{
        job=item;dir=Jobs.child(jobs.receipts,item.id);
        plan=new AtomicFile(Jobs.child(dir,"plan"));
    }
    void prepare(File stage,List<Selection.Part> parts,BooleanSupplier stop)throws Exception{
        FileOutputStream output=plan.startWrite();
        try{
            DataOutputStream out=new DataOutputStream(new BufferedOutputStream(output));
            out.writeUTF(job.id);out.writeUTF(job.destination);
            for(Selection.Part part:parts)if(Selection.wanted(job.mask,part.index)){
                File file=part.in(stage);
                if(!file.isFile()||file.length()!=part.size)throw new IOException("Размер файла изменился");
                out.writeBoolean(true);out.writeUTF(part.name);out.writeLong(part.size);
                try(InputStream in=new FileInputStream(file)){out.write(Storage.digest(in,null,stop));}
            }
            out.writeBoolean(false);out.flush();plan.finishWrite(output);
        }catch(Exception e){plan.failWrite(output);throw e;}
    }
    interface Target {
        String write(File file,String path,byte[] sha,BooleanSupplier stop)throws Exception;
        byte[] read(String location,BooleanSupplier stop)throws Exception;
    }
    int copy(File base,Target target,BooleanSupplier stop)throws Exception{
        int count=0;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(plan.openRead()))){
            if(!in.readUTF().equals(job.id)||!in.readUTF().equals(job.destination))throw new IOException("Папка изменилась");
            while(in.readBoolean()){
                if(stop.getAsBoolean())throw new InterruptedIOException();
                String path=in.readUTF();long size=in.readLong();
                byte[] hash=new byte[32];in.readFully(hash);
                File source=new Selection.Part(count,path,size,0).in(base);
                AtomicFile saved=new AtomicFile(Jobs.child(dir,"verified-"+count));
                count++;
                if(saved.getBaseFile().isFile()){
                    String uri;
                    try(DataInputStream record=new DataInputStream(saved.openRead())){uri=record.readUTF();}
                    if(!MessageDigest.isEqual(hash,target.read(uri,stop)))throw new IOException("Копия изменилась");
                    continue;
                }
                if(!source.isFile()||source.length()!=size)throw new IOException("Проверьте исходный файл");
                try(InputStream input=new FileInputStream(source)){
                    if(!MessageDigest.isEqual(hash,Storage.digest(input,null,stop)))throw new IOException("Файл изменился");
                }
                String location=target.write(source,path,hash,stop);
                if(!MessageDigest.isEqual(hash,target.read(location,stop)))throw new IOException("Копия не прошла проверку");
                FileOutputStream record=saved.startWrite();
                try{new DataOutputStream(record).writeUTF(location);saved.finishWrite(record);}
                catch(IOException e){saved.failWrite(record);throw e;}
            }
        }
        if(count==0)throw new IOException("Список пуст");
        return count;
    }
    File folder(){return dir;}
}
