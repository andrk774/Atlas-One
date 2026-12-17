package ru.torrent;

import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.security.*;
import java.util.*;
import java.util.function.BooleanSupplier;
import android.util.AtomicFile;

/** Never overwrite an existing user document. Keep the internal copy through export failures. */
final class Storage implements CopyPlan.Target {
    private final ContentResolver resolver;
    private final Uri root;
    private final AtomicFile top;
    private final Map<String,Uri> folders=new HashMap<>();
    Storage(Context c,String tree,CopyPlan plan)throws IOException{
        top=new AtomicFile(Jobs.child(plan.folder(),"root"));
        resolver=c.getContentResolver();Uri base=Uri.parse(tree);
        if(!"content".equals(base.getScheme())||!DocumentsContract.isTreeUri(base))throw new IOException("Выберите папку ещё раз");
        root=DocumentsContract.buildDocumentUriUsingTree(base,DocumentsContract.getTreeDocumentId(base));
    }
    static boolean safe(String name){return name!=null&&!name.isEmpty()&&!name.equals(".")&&!name.equals("..")&&!name.contains("/")&&!name.contains("\\");}
    private Uri create(Uri dir,String mime,String name)throws IOException{
        if(!safe(name))throw new IOException("Недопустимое имя в описи");
        Uri u=DocumentsContract.createDocument(resolver,dir,mime,name);
        if(u==null)throw new IOException("Носитель не создал файл");
        return u;
    }
    static byte[] digest(InputStream in,OutputStream out)throws Exception{
        return digest(in,out,()->false);
    }
    static byte[] digest(InputStream in,OutputStream out,BooleanSupplier stop)throws Exception{
        byte[] b=new byte[131072];int n;MessageDigest d=MessageDigest.getInstance("SHA-256");
        if(in==null)throw new IOException("Не удалось проверить файл");
        while((n=in.read(b))!=-1){
            if(Thread.currentThread().isInterrupted()||stop.getAsBoolean())throw new InterruptedIOException("Копирование остановлено");
            if(n==0)throw new IOException("Ошибка чтения носителя");
            if(out!=null)out.write(b,0,n);d.update(b,0,n);
        }
        return d.digest();
    }
    private Uri folder()throws IOException{
        if(folders.containsKey(""))return folders.get("");
        Uri dir;
        if(top.getBaseFile().isFile()){
            try(DataInputStream in=new DataInputStream(top.openRead())){dir=Uri.parse(in.readUTF());}
        }else{
            dir=create(root,Document.MIME_TYPE_DIR,"Atlas-"+System.currentTimeMillis()+"-"+UUID.randomUUID().toString().substring(0,6));
            FileOutputStream record=top.startWrite();
            try{new DataOutputStream(record).writeUTF(dir.toString());top.finishWrite(record);}
            catch(IOException e){top.failWrite(record);throw e;}
        }
        folders.put("",dir);return dir;
    }
    public String write(File input,String name,byte[] sha,BooleanSupplier stop)throws Exception{
        String[] path=name.split("/");String key="";Uri dir=folder();
        for(int i=0;i<path.length-1;i++){
            key+=path[i]+"/";Uri sub=folders.get(key);
            if(sub==null){
                String file=UUID.nameUUIDFromBytes(key.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
                AtomicFile checkpoint=new AtomicFile(new File(top.getBaseFile().getParentFile(),"sub-"+file));
                if(checkpoint.getBaseFile().exists()){
                    try(DataInputStream record=new DataInputStream(checkpoint.openRead())){sub=Uri.parse(record.readUTF());}
                }else{
                    sub=create(dir,Document.MIME_TYPE_DIR,path[i]);
                    FileOutputStream record=checkpoint.startWrite();
                    try{new DataOutputStream(record).writeUTF(sub.toString());checkpoint.finishWrite(record);}
                    catch(IOException e){checkpoint.failWrite(record);throw e;}
                }
                folders.put(key,sub);
            }
            dir=sub;
        }
        Uri dest=create(dir,"application/octet-stream",path[path.length-1]);
        try{
            try(InputStream in=new FileInputStream(input);OutputStream out=resolver.openOutputStream(dest,"w")){
                if(out==null)throw new IOException("Нет доступа для записи");
                if(!MessageDigest.isEqual(sha,digest(in,out,stop)))throw new IOException("Источник изменился");
            }
            return dest.toString();
        }catch(Exception ex){try{DocumentsContract.deleteDocument(resolver,dest);}catch(Exception ignored){}throw ex;}
    }
    public byte[] read(String location,BooleanSupplier stop)throws Exception{
        try(InputStream in=resolver.openInputStream(Uri.parse(location))){return digest(in,null,stop);}
    }
}
