package ru.atlas;

import java.io.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

interface FlipperStore {
    final class Entry {
        final String name;final boolean dir;final long size;
        Entry(String name,boolean dir,long size){this.name=name;this.dir=dir;this.size=size;}
    }
    List<Entry> list(String path)throws IOException;
    boolean exists(String path)throws IOException;
    void mkdir(String path)throws IOException;
    String md5(String path)throws IOException;
    void rename(String source,String dest)throws IOException;
    void read(String path,OutputStream sink)throws IOException;
    void write(String path,InputStream source,long length)throws IOException;
    long[] space()throws IOException;
}

/** File operations are confined to the removable card. All outputs are new files. */
final class FlipperFiles {
    private static final long MAX=0xffffffffL;
    private static final String INDEX="atlas-sha256.txt";
    interface Progress {void show(String text);}
    static String relative(String name)throws IOException{
        if(name.length()>235||name.indexOf('\u007f')>=0||name.indexOf('\ufffd')>=0)throw new IOException("Недопустимый путь");
        for(String part:name.split("/",-1)){
            Ops.name(part);
            if(part.matches(".*[:*?\"<>|].*")||part.endsWith(" ")||part.endsWith("."))throw new IOException("Недопустимое имя на карте");
        }
        return name;
    }
    static String writable(String name)throws IOException{
        if(!relative(name).matches("[ -~]+"))throw new IOException("Для записи на Flipper используйте латиницу, цифры и простые знаки");
        return name;
    }
    static String join(String dir,String name)throws IOException{
        String p=dir+"/"+Ops.name(name);FlipperRpc.path(p);return p;
    }
    static String tag(){return UUID.randomUUID().toString().substring(0,12);}
    static MessageDigest hash(String type){
        try{return MessageDigest.getInstance(type);}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    static String hex(byte[] bytes){
        String digits="0123456789abcdef";StringBuilder s=new StringBuilder();
        for(byte b:bytes)s.append(digits.charAt((b>>4)&15)).append(digits.charAt(b&15));return s.toString();
    }
    static void free(FlipperStore store,long size)throws IOException{
        long[] capacity;
        try{capacity=store.space();}catch(FlipperRpc.DeviceError unsupported){capacity=null;}
        checkSpace(capacity,size);
    }
    static void checkSpace(long[] capacity,long size)throws IOException{
        if(capacity==null||capacity.length<2||capacity[1]<0||capacity[1]>capacity[0])
            throw new IOException("Flipper не сообщил объём свободного места. Запись не начата. Проверьте microSD и обновите сведения.");
        if(size<0||capacity[1]<size)throw new IOException("Недостаточно места на microSD • свободно "+capacity[1]+" Б, требуется "+size+" Б");
    }
    static void vacant(FlipperStore store,String path)throws IOException{
        if(store.exists(path))throw new IOException("Такое имя уже занято. Перезапись отменена");
    }
    static void upload(FlipperStore store,File file,String dest)throws IOException{
        FlipperRpc.path(dest);writable(dest.substring(5));
        Ops.regular(file);
        if(!file.isFile()||file.length()>MAX)throw new IOException("Нужен файл меньше 4 ГиБ");
        long length=file.length();free(store,length);vacant(store,dest);
        String tmp=join(dest.substring(0,dest.lastIndexOf('/')),"atlas-"+tag()+".part");
        vacant(store,tmp);
        MessageDigest digest=hash("MD5");
        try(InputStream in=new DigestInputStream(new BufferedInputStream(new FileInputStream(file)),digest)){
            store.write(tmp,in,length);
            if(in.read()!=-1)throw new IOException("Размер файла изменился");
        }
        if(!hex(digest.digest()).equalsIgnoreCase(store.md5(tmp)))throw new IOException("Копия на карте не совпала");
        Ops.check();vacant(store,dest);store.rename(tmp,dest);
    }
    static String copy(FlipperStore store,String remote,long expected,OutputStream out)throws IOException{
        if(expected<0||expected>MAX)throw new IOException("Недопустимый размер");
        MessageDigest md=hash("MD5"),sha=hash("SHA-256");
        long[] transferred={0};
        store.read(remote,new OutputStream(){
            public void write(int b)throws IOException{write(new byte[]{(byte)b});}
            public void write(byte[] data,int start,int len)throws IOException{
                Ops.check();transferred[0]+=len;
                if(transferred[0]>expected)throw new IOException("Размер на карте изменился");
                md.update(data,start,len);sha.update(data,start,len);out.write(data,start,len);
            }
        });
        if(transferred[0]!=expected||!hex(md.digest()).equalsIgnoreCase(store.md5(remote)))
            throw new IOException("Проверка переданного файла не прошла");
        return hex(sha.digest());
    }
    static File download(FlipperStore store,String folder,FlipperStore.Entry item,File target)throws IOException{
        File dest=Ops.child(target,item.name);
        if(item.size>target.getUsableSpace())throw new IOException("На телефоне недостаточно места");
        File tmp=File.createTempFile(".atlas-flip-",".part",target);
        try{
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                copy(store,join(folder,item.name),item.size,out);
            }
            Ops.check();Ops.move(tmp,dest);return dest;
        }finally{tmp.delete();}
    }
    private static void pack(FlipperStore store,String base,String relative,ZipOutputStream zip,
                             StringBuilder index,int[] entries,Progress progress)throws IOException{
        String path=relative.isEmpty()?base:base+"/"+relative;
        for(FlipperStore.Entry e:store.list(path)){
            Ops.check();
            if(++entries[0]>20000)throw new IOException("Выберите папку с меньшим числом файлов");
            String name=relative.isEmpty()?e.name:relative+"/"+e.name;
            String source=join(path,e.name);
            writable(name);
            if(name.split("/").length>32||name.length()>204)throw new IOException("Слишком глубокая вложенность для восстановления");
            progress.show("Резервная копия · "+entries[0]);
            zip.putNextEntry(new ZipEntry("card/"+name+(e.dir?"/":"")));
            if(e.dir){
                zip.closeEntry();
                pack(store,base,name,zip,index,entries,progress);
            }else{
                String digest=copy(store,source,e.size,zip);
                index.append(digest).append("  ").append(name).append('\n');zip.closeEntry();
            }
        }
    }
    static File backup(FlipperStore store,String folder,File target,Progress progress)throws IOException{
        FlipperRpc.path(folder);
        File dest=Ops.child(target,"Flipper-"+tag()+".zip"),tmp=File.createTempFile(".atlas-backup-",".part",target);
        try{
            try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(tmp)))){
                StringBuilder index=new StringBuilder("Atlas Flipper 1\n");
                int[] count={0};pack(store,folder,"",out,index,count,progress);
                if(count[0]==0)throw new IOException("Пустая папка");
                out.putNextEntry(new ZipEntry(INDEX));out.write(index.toString().getBytes(UTF_8));out.closeEntry();
            }
            Ops.check();Ops.move(tmp,dest);return dest;
        }finally{tmp.delete();}
    }
    static final class Plan {
        final Map<String,String> hashes=new LinkedHashMap<>();
        final Set<String> dirs=new TreeSet<>();
        long size;
    }
    private static String verify(ZipFile zip,ZipEntry entry,OutputStream dest)throws IOException{
        if(entry.getSize()<0||entry.getSize()>MAX)throw new IOException("Неверная длина файла");
        MessageDigest sha=hash("SHA-256");
        try(InputStream in=new DigestInputStream(zip.getInputStream(entry),sha)){
            long n=Ops.pipe(in,dest,entry.getSize());
            if(n!=entry.getSize())throw new IOException("Неполный архив");
        }
        return hex(sha.digest());
    }
    static Plan inspect(ZipFile zip,long available,Progress progress)throws IOException{
        IOException bad=new IOException("Повреждённый или неподдерживаемый архив Атласа");
        ZipEntry index=zip.getEntry(INDEX);
        if(index==null||index.getSize()<0||index.getSize()>6000000||zip.size()>20001)throw bad;
        Plan p=new Plan();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(zip.getInputStream(index),UTF_8))){
            if(!"Atlas Flipper 1".equals(in.readLine()))throw bad;
            String line;
            while((line=in.readLine())!=null){
                if(line.length()<67||!line.substring(0,66).matches("[0-9a-f]{64}  "))throw bad;
                if(p.hashes.put(writable(line.substring(66)),line.substring(0,64))!=null)throw bad;
            }
        }
        int files=0,indices=0;
        HashSet<String> seen=new HashSet<>();
        for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){
            Ops.check();ZipEntry e=it.nextElement();String full=e.getName();
            if(full.equals(INDEX)){indices++;continue;}
            if(!full.startsWith("card/"))throw bad;
            String name=writable(full.substring(5,full.length()-(e.isDirectory()?1:0)));
            if(name.length()>204||!seen.add(name.toLowerCase(Locale.ROOT)))throw bad;
            int slash=name.lastIndexOf('/');
            if(slash>=0&&!p.dirs.contains(name.substring(0,slash)))throw bad;
            if(e.isDirectory()){
                if(e.getSize()!=0)throw bad;p.dirs.add(name);
            }else{
                if(e.getSize()<0||e.getSize()>MAX)throw bad;
                p.size+=e.getSize();
                if(p.size>available)throw new IOException("Недостаточно места на карте");
                progress.show("Проверка архива · "+(++files));
                String sha=verify(zip,e,new OutputStream(){
                    public void write(int ignored){}
                    public void write(byte[] b,int off,int n){}
                });
                if(!sha.equals(p.hashes.get(name)))throw bad;
            }
        }
        if(indices!=1||files!=p.hashes.size()||seen.isEmpty())throw bad;
        return p;
    }
    static String restore(FlipperStore store,File archive,File cache,Progress progress)throws IOException{
        try(ZipFile zip=new ZipFile(archive)){
            Plan plan=inspect(zip,store.space()[1],progress);
            String root="/ext/Atlas-"+tag();vacant(store,root);
            for(String dir:plan.dirs)FlipperRpc.path(root+"/"+dir);
            for(String file:plan.hashes.keySet()){
                String path=root+"/"+file;
                FlipperRpc.path(path);FlipperRpc.path(path.substring(0,path.lastIndexOf('/'))+"/atlas-000000000000.part");
                if(zip.getEntry("card/"+file).getSize()>cache.getUsableSpace())throw new IOException("Недостаточно временного места на телефоне");
            }
            Ops.check();store.mkdir(root);
            for(String dir:plan.dirs){Ops.check();store.mkdir(root+"/"+dir);}
            int n=0;
            for(String name:plan.hashes.keySet()){
                Ops.check();progress.show("Восстановление · "+(++n)+" из "+plan.hashes.size());
                File tmp=File.createTempFile("atlas-card-",".part",cache);
                try{
                    try(OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                        if(!verify(zip,zip.getEntry("card/"+name),out).equals(plan.hashes.get(name)))throw new IOException("Архив изменился");
                    }
                    upload(store,tmp,root+"/"+name);
                }finally{tmp.delete();}
            }
            return root;
        }
    }
    static final class Difference{
        final String name,label;final boolean incoming,allowed;
        final FlipperStore.Entry entry;final File file;final long size,changed;
        Difference(String name,String label,boolean incoming,boolean allowed,FlipperStore.Entry entry,File file){
            this.name=name;this.label=label;this.incoming=incoming;this.allowed=allowed;
            this.entry=entry;this.file=file;size=file.length();changed=file.lastModified();
        }
        void copyTo(FlipperStore store,String dir,File local)throws IOException{
            Ops.check();
            if(!allowed)throw new IOException("Не разрешена перезапись");
            if(incoming){
                if(file.exists())throw new IOException("Имя занято • "+name);
                download(store,dir,entry,local);
            }else{
                if(!file.isFile()||size!=file.length()||changed!=file.lastModified())throw new IOException("Файл изменился • "+name);
                upload(store,file,join(dir,writable(name)));
            }
        }
    }
    static List<Difference> compare(FlipperStore store,String dir,File local)throws IOException{
        TreeMap<String,File> here=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        TreeMap<String,FlipperStore.Entry> there=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        TreeSet<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for(File f:Ops.list(local)){
            if(here.put(f.getName(),f)!=null)throw new IOException("Имена различаются только регистром");
            names.add(f.getName());
        }
        for(FlipperStore.Entry entry:store.list(dir)){
            Ops.name(entry.name);
            if(there.put(entry.name,entry)!=null)throw new IOException("Неоднозначное имя на карте");
            names.add(entry.name);
        }
        if(names.size()>500)throw new IOException("Выберите папки до 500 элементов");
        ArrayList<Difference> result=new ArrayList<>();
        byte[] buffer=new byte[65536];
        for(String name:names){
            Ops.check();
            File f=here.get(name);FlipperStore.Entry entry=there.get(name);
            boolean incoming=f==null,possible=false;String status;
            if((f!=null&&(!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath())))||(entry!=null&&entry.dir)||name.endsWith(".part")){
                status="Пропуск • папка, ссылка или временный файл";
            }else if(incoming){possible=true;status="На телефон";}
            else if(entry==null){
                try{writable(name);possible=true;status="На карту";}catch(IOException e){status="Недоступное имя";}
            }else{
                status="Конфликт • пропуск";
                if(f.length()==entry.size){
                    MessageDigest md=hash("MD5");
                    try(InputStream in=new FileInputStream(f)){
                        int n;while((n=in.read(buffer))!=-1){Ops.check();md.update(buffer,0,n);}
                    }
                    if(hex(md.digest()).equalsIgnoreCase(store.md5(join(dir,entry.name))))status="Совпадает";
                }
            }
            result.add(new Difference(name,status,incoming,possible,entry,f==null?new File(local,name):f));
        }
        return result;
    }
}
