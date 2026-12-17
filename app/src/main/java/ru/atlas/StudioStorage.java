package ru.atlas;

import org.json.*;
import java.io.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Immutable text files plus one atomically published project index. */
final class StudioStorage implements Closeable {
    private static final Object LOCK=new Object();
    private static final Charset UTF=StandardCharsets.UTF_8;
    private final File dir,index;
    private String base;
    private boolean loaded;
    private File temp;
    private FileOutputStream stream;
    private Writer writer;
    private MessageDigest digest;
    private Reader reader;
    private final char[] buffer=new char[32768];

    StudioStorage(File dir){
        this.dir=dir;index=new File(dir,"projects.json");
    }
    private static String hex(byte[] hash){
        StringBuilder key=new StringBuilder();
        for(byte b:hash)key.append(Character.forDigit(b>>4&15,16)).append(Character.forDigit(b&15,16));
        return key.toString();
    }
    private File file(String key)throws IOException{
        if(key==null||!key.matches("[0-9a-f]{64}"))throw new IOException("Неверная ссылка на текст");
        return new File(dir,key+".txt");
    }
    private Set<String> referenced(String raw)throws Exception{
        JSONObject json=new JSONObject(raw);
        JSONArray items=json.getJSONArray("items");
        if(json.getInt("format")!=2||json.getInt("index")<0||json.getInt("index")>=items.length())throw new IOException("Некорректный проект");
        Set<String> refs=new HashSet<>();
        for(int i=0;i<items.length();i++){
            JSONObject p=items.getJSONObject(i),files=p.getJSONObject("files");
            if(!files.has(p.getString("file")))throw new IOException("Нет открытого файла");
            for(Iterator<String> it=files.keys();it.hasNext();){
                File f=file(files.getString(it.next()));
                if(!f.isFile())throw new IOException("Не найден текст проекта");
                refs.add(f.getName());
            }
        }
        return refs;
    }
    private String version()throws IOException{return index.exists()?hex(Ops.digest(index)):"";}
    String open()throws Exception{
        synchronized(LOCK){
            loaded=false;
            base=version();
            String raw=base.isEmpty()?"":TextDocument.decode(Files.readAllBytes(index.toPath()));
            if(!raw.isEmpty())referenced(raw);
            else if(!base.isEmpty())throw new IOException("Пустой индекс");
            loaded=true;return raw;
        }
    }
    private void ensure()throws IOException{
        if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Не удалось открыть хранилище");
    }
    synchronized void begin()throws IOException{
        abort();ensure();
        temp=File.createTempFile("draft-",".part",dir);
        digest=TextDocument.sha();
        stream=new FileOutputStream(temp);
        writer=new BufferedWriter(new OutputStreamWriter(new DigestOutputStream(stream,digest),UTF.newEncoder()));
    }
    synchronized void append(String text)throws IOException{
        if(writer==null||text.indexOf(0)>=0)throw new IOException("Требуется текст");
        writer.write(text);
    }
    synchronized String finish()throws IOException{
        if(writer==null)throw new IOException("Нет черновика");
        try{
            writer.flush();stream.getFD().sync();writer.close();writer=null;
            String id=hex(digest.digest());
            synchronized(LOCK){
                File dst=file(id);
                if(!dst.isFile()||dst.length()!=temp.length())
                    Files.move(temp.toPath(),dst.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                return id;
            }
        }finally{abort();}
    }
    synchronized void abort(){
        if(writer!=null)try{writer.close();}catch(IOException ignored){}
        writer=null;
        if(stream!=null)try{stream.close();}catch(IOException ignored){}
        stream=null;
        if(temp!=null){temp.delete();temp=null;}
    }
    synchronized void startRead(String id)throws IOException{
        endRead();
        reader=new InputStreamReader(new FileInputStream(file(id)),UTF.newDecoder());
    }
    synchronized String next()throws IOException{
        if(reader==null)throw new IOException("Нет открытого файла");
        int n=reader.read(buffer,0,buffer.length-1);
        if(n<0){endRead();return "";}
        if(Character.isHighSurrogate(buffer[n-1])){
            int tail=reader.read();
            if(tail<0||!Character.isLowSurrogate((char)tail))throw new IOException("Ошибка UTF-8");
            buffer[n++]=(char)tail;
        }
        return new String(buffer,0,n);
    }
    private void endRead(){
        if(reader!=null)try{reader.close();}catch(IOException ignored){}
        reader=null;
    }
    boolean commit(String raw)throws Exception{
        synchronized(LOCK){
            if(!loaded||!base.equals(version()))return false;
            Set<String> keep=referenced(raw);
            ensure();
            File staged=File.createTempFile("index-",".part",dir);
            try{
                byte[] bytes=raw.getBytes(UTF);
                String updated=hex(TextDocument.sha().digest(bytes));
                try(FileOutputStream out=new FileOutputStream(staged)){
                    out.write(bytes);out.getFD().sync();
                }
                Files.move(staged.toPath(),index.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                base=updated;
            }finally{staged.delete();}
            // Allow concurrent readers and imports a grace period before collecting unreferenced files.
            File[] files=dir.listFiles();
            long cutoff=System.currentTimeMillis()-86400000L;
            if(files!=null)for(File f:files){
                String name=f.getName();
                if(!keep.contains(name)&&f.lastModified()<cutoff&&
                    (name.matches("[0-9a-f]{64}[.]txt")||name.endsWith(".part")))f.delete();
            }
            return true;
        }
    }
    @Override public synchronized void close(){abort();endRead();}
}
