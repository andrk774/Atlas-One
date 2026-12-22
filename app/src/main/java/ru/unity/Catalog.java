package ru.unity;

import java.util.*;
import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

/** A user-selected collection. Keeps names, ranges and one backing file, never a bitmap per row. */
final class Catalog implements Closeable {
    interface Open {InputStream open()throws IOException;}
    interface Progress {void update(int checked,int total,int found);}
    static final int MAX_FILES=16000, MAX_TEXTURES=20000;
    static final class Source {
        final File file;final Open reader;final String path;
        Source(String path,File file,Open reader){this.file=file;this.reader=reader;this.path=path;}
        InputStream open()throws IOException{return file!=null?new FileInputStream(file):reader.open();}
    }
    static final class Entry {
        final Source src,side;
        final Texture tex;
        Entry(Source src,Texture t,Source side){this.src=src;this.tex=t;this.side=side;}
        String exportName(int index){
            String stem=tex.name.replaceAll("[^\\p{L}\\p{N}._-]+","_");
            return String.format(Locale.ROOT,"%05d_",index)+stem.substring(0,Math.min(75,stem.length()))+".png";
        }
    }
    static final class Asset {
        Source source;String version,node;
        long id,at,len;int type;boolean little;
        String label(){
            switch(type){
                case 1:return "GameObject";case 4:return "Transform";case 21:return "Material";
                case 23:return "MeshRenderer";case 28:return "Texture2D";case 33:return "MeshFilter";
                case 43:return "Mesh";case 48:return "Shader";case 49:return "TextAsset";
                case 74:return "AnimationClip";case 83:return "AudioClip";case 91:return "AnimatorController";
                case 95:return "Animator";case 114:return "MonoBehaviour";case 137:return "SkinnedMeshRenderer";
                case 142:return "AssetBundle";case 213:return "Sprite";case 329:return "VideoClip";
                default:return "Class "+type;
            }
        }
        public String toString(){return label()+"  #"+id+"  ·  "+len+" Б\n"+source.path;}
    }
    final List<Source> descriptors=new ArrayList<>();
    final List<Source> projectFiles=new ArrayList<>(),cpp=new ArrayList<>(),backups=new ArrayList<>();
    private Catalog supplement;
    final List<Source> checks=new ArrayList<>();
    private boolean nested;
    private int archives;
    private long reserve=64L*MB;
    // One level only, explicitly named backups in the selected set.
    private void sourceZip(Source src)throws IOException{
        if(++archives>8||reserve<=0){problem("Лимит архивов резервных копий");return;}
        File file=File.createTempFile("sources-", ".zip",dir);
        Catalog child=new Catalog(dir);
        boolean keep=false;
        try{
            try(InputStream in=src.open();OutputStream out=new FileOutputStream(file)){
                need(in!=null,"Нет доступа к ZIP");
                byte[] buf=new byte[32768];int n;
                while((n=in.read(buf))!=-1){
                    check();need(n>0&&(reserve-=n)>=0&&dir.getUsableSpace()>8L*MB,"Не хватает места для резервной копии");
                    out.write(buf,0,n);
                }
            }
            child.nested=true;child.archive(new Source(file.getName(),file,null));
            need((visited+=child.visited)<=MAX_FILES,"Слишком много файлов в копиях");
            for(Source item:child.scripts){
                String key=item.path.toLowerCase(Locale.ROOT);
                if(key.endsWith(".cs")||key.endsWith(".pdb"))
                    backups.add(new Source(baseName(src.path)+"/"+item.path,null,item::open));
            }
            backups.addAll(child.backups);
            opened.add(()->{child.close();file.delete();});keep=true;
        }catch(InterruptedIOException e){throw e;}
        catch(IOException ex){problem("Резервный ZIP • "+message(ex));}
        finally{if(!keep){child.close();file.delete();}}
    }
    void backup(Catalog extra)throws IOException{
        need(extra!=this&&extra.supplement==null,"Неверная копия");
        List<Source> keep=new ArrayList<>();
        for(Source f:extra.scripts)if(f.path.toLowerCase(Locale.ROOT).matches(".*[.](cs|pdb)"))keep.add(f);
        keep.addAll(extra.backups);
        need(!keep.isEmpty()||!extra.descriptors.isEmpty()||!extra.projectFiles.isEmpty()||!extra.cpp.isEmpty(),"В копии не найдено файлов Unity или C#");
        if(supplement!=null){
            backups.removeAll(supplement.scripts);backups.removeAll(supplement.backups);
            descriptors.removeAll(supplement.descriptors);projectFiles.removeAll(supplement.projectFiles);cpp.removeAll(supplement.cpp);
            supplement.close();
        }
        supplement=extra;descriptors.addAll(extra.descriptors);backups.addAll(keep);projectFiles.addAll(extra.projectFiles);cpp.addAll(extra.cpp);
    }
    boolean hasBackup(){return supplement!=null;}
    boolean hasProject(){return !descriptors.isEmpty()||!projectFiles.isEmpty()||!backups.isEmpty();}
    final List<Source> scripts=new ArrayList<>();
    final List<Asset> objects=new ArrayList<>();
    final Map<String,Integer> counts=new TreeMap<>();
    int objectCount;
    boolean apk,unity,il2cpp,mono,metadata,assembly;
    final Set<String> abis=new TreeSet<>(),versions=new TreeSet<>();
    // File names are hints. An ABI split can contain only a subset of the runtime.
    String backend(){
        if(il2cpp&&mono)return "Обнаружены оба рантайма";
        if(il2cpp)return "IL2CPP";
        if(mono)return "Mono";
        return "Не определён";
    }
    private void classify(String p){
        if(p.startsWith("lib/")&&p.indexOf('/',4)>4){
            String abi=p.substring(4,p.indexOf('/',4));
            String leaf=p.substring(5+abi.length());
            boolean runtime=leaf.equals("libil2cpp.so"),managed=leaf.equals("libmono.so")||leaf.equals("libmonobdwgc-2.0.so");
            if(runtime||managed||leaf.equals("libunity.so")){
                if(abis.size()<12&&abi.matches("[a-z0-9_-]{1,32}"))abis.add(abi);
                il2cpp|=runtime;mono|=managed;unity|=runtime||leaf.equals("libunity.so");
            }
        }
        if(!p.startsWith("assets/bin/data/"))return;
        unity=true;
        metadata|=p.endsWith("/global-metadata.dat");
        assembly|=p.equals("assets/bin/data/managed/assembly-csharp.dll");
    }
    byte[] bytes(Asset a)throws IOException{
        need(a.little,"Для этого объекта требуется little-endian");
        need(a.len<=16*MB,"Объект больше 16 МиБ");
        return open(a.source).read(a.at,(int)a.len);
    }
    final List<Entry> entries=new ArrayList<>();
    final List<String> problems=new ArrayList<>();
    final List<Source> inputs=new ArrayList<>();
    final Map<String,Source> resources=new HashMap<>();
    final Set<String> ambiguous=new HashSet<>();
    private final File dir;
    private final List<Closeable> opened=new ArrayList<>();
    private File cached,zipCopy,stagedLibrary;
    private Source library;
    private boolean multipleLibraries;
    File typeLibrary()throws IOException{
        if(multipleLibraries)throw new IOException("Выберите одну libil2cpp.so той же сборки");
        if(library==null)return null;
        if(library.file!=null)return library.file;
        if(stagedLibrary==null)stagedLibrary=stage(library);
        return stagedLibrary;
    }
    private Source current;
    private UnityFile virtual;
    int failed,checked,unsupported,visited;
    Catalog(File dir){this.dir=dir;}
    static boolean candidate(String name){
        String n=baseName(name).toLowerCase(Locale.ROOT);
        return n.equals("__data")||n.endsWith(".bundle")||n.endsWith(".unity3d")||n.endsWith(".assets")||
            n.endsWith(".assetbundle")||n.endsWith(".unityfs")||n.endsWith(".ab")||n.startsWith("cab-")||
            n.matches("[a-f0-9]{32,64}")||n.equals("resources.assets")||n.equals("globalgamemanagers");
    }
    static String group(String key){return key.substring(0,key.lastIndexOf('/')+1);}
    void add(Source src,boolean force)throws IOException{
        check();need(++visited<=MAX_FILES&&src.path.length()<=2048,"Слишком много файлов или слишком длинный путь");
        String p=src.path.toLowerCase(Locale.ROOT);
        if(apk)classify(p);
        if(p.endsWith(".cpp")){cpp.add(src);return;}
        if(!apk){
            if(p.endsWith(".csproj")||p.endsWith(".sln")||p.endsWith(".slnx")){descriptors.add(src);return;}
            if(baseName(p).equals("atlaschecks.tsv")){checks.add(src);return;}
            if(!nested&&baseName(p).matches(".*(sources?|backup|symbols|debug|копия|исходники).*\\.zip")){sourceZip(src);return;}
            if(p.endsWith(".cs.bak")||p.endsWith(".cs.old")||p.endsWith(".cs.orig")||p.endsWith(".cs~")||p.endsWith(".cs.txt")||p.endsWith(".pdb.bak")){backups.add(src);return;}
            if(UnityWorkspace.accepts(src.path)){projectFiles.add(src);return;}
        }
        if(baseName(p).equals("libil2cpp.so")){
            if(library!=null)multipleLibraries=true;
            library=src;return;
        }
        if(baseName(p).equals("global-metadata.dat")){
            scripts.add(src);metadata=true;unity=true;return;
        }
        if(p.endsWith(".cs")||p.endsWith(".pdb")||p.endsWith(".dll")){
            if(baseName(p).equals("assembly-csharp.dll"))scripts.add(0,src);
            else scripts.add(src);
            return;
        }
        if(p.endsWith(".ress")||p.endsWith(".resource")){
            if(resources.put(p,src)!=null)ambiguous.add(p);
        }else if(force||candidate(p)||(apk&&p.startsWith("assets/bin/data/")&&
            (p.endsWith("/unity_builtin_extra")||baseName(p).matches("level[0-9]+"))))inputs.add(src);
    }
    static String projectRoot(String name){
        return "Assets".equals(name)||"ProjectSettings".equals(name)||"Packages".equals(name)?name+"/":"";
    }
    void local(File f)throws IOException{
        need(!Files.isSymbolicLink(f.toPath()),"Символическая ссылка не поддерживается");
        if(f.isDirectory()){walk(f,projectRoot(f.getName()),0);return;}
        need(f.isFile()&&f.canRead(),"Нет доступа к файлу");
        Source s=new Source(f.getName(),f,null);
        if(f.getName().toLowerCase(Locale.ROOT).matches(".*[.](apk|zip)")){archive(s);return;}
        add(s,true);
        File parent=f.getParentFile();
        File[] sides=parent==null?null:parent.listFiles(x->x.getName().toLowerCase(Locale.ROOT).endsWith(".ress")||x.getName().toLowerCase(Locale.ROOT).endsWith(".resource"));
        if(sides!=null)for(File side:sides)if(side.isFile()&&!Files.isSymbolicLink(side.toPath()))add(new Source(side.getName(),side,null),false);
    }
    void walk(File folder,String path,int depth)throws IOException{
        check();need(depth<=24&&++visited<=MAX_FILES,"Папка слишком большая или глубокая");
        File[] items=folder.listFiles();
        if(items==null){problem(path+" • нет доступа к папке");return;}
        for(File child:items){
            check();if(Files.isSymbolicLink(child.toPath()))continue;
            String next=path+child.getName();
            if(child.isDirectory())walk(child,next+"/",depth+1);
            else if(child.isFile())add(new Source(next,child,null),false);
        }
    }
    void archive(Source s)throws IOException{
        apk|=s.path.toLowerCase(Locale.ROOT).endsWith(".apk");
        File path=s.file;
        if(path==null)path=zipCopy=stage(s);
        ZipFile z=new ZipFile(path);opened.add(z);
        Enumeration<? extends ZipEntry> items=z.entries();
        Set<String> seen=new HashSet<>();int count=0;
        while(items.hasMoreElements()){
            check();ZipEntry item=items.nextElement();need(++count<=50000,"Слишком много записей ZIP");
            String name=item.getName().replace('\\','/');
            if(item.isDirectory()||name.startsWith("/")||Arrays.asList(name.split("/")).contains(".."))continue;
            need(seen.add(name),"В ZIP повторяются имена");
            add(new Source(name,null,()->z.getInputStream(item)),false);
        }
    }
    private File stage(Source s)throws IOException{
        File f=File.createTempFile("unity-", ".tmp",dir);
        boolean ok=false;
        try{
            long left=Math.min(512L*MB,dir.getUsableSpace()-24L*MB);
            try(InputStream in=s.open();FileOutputStream out=new FileOutputStream(f)){
                need(in!=null,"Файл недоступен");byte[] buf=new byte[65536];int n;
                while((n=in.read(buf))>=0){
                    check();need(n>0&&(left-=n)>=0,"Не хватает места или файл превышает 512 МиБ");out.write(buf,0,n);
                }
            }
            ok=true;return f;
        }finally{if(!ok)f.delete();}
    }
    private void release(){
        if(virtual!=null)try{virtual.close();}catch(IOException ignored){}
        virtual=null;current=null;
        if(cached!=null){cached.delete();cached=null;}
    }
    private UnityFile open(Source src)throws IOException{
        if(current==src&&virtual!=null)return virtual;
        release();
        File file=src.file;
        if(file==null)file=cached=stage(src);
        virtual=new UnityFile(file);current=src;return virtual;
    }
    void problem(String text){
        failed++;
        if(problems.size()<30)problems.add(text.substring(0,Math.min(text.length(),320)));
    }
    void scan(Progress progress)throws IOException{
        if(!apk&&inputs.isEmpty()&&(!scripts.isEmpty()||hasProject()))return;
        if(apk&&inputs.isEmpty()){
            need(unity,"В этом APK не найдены признаки Unity. Проверьте остальные части установки.");
            return;
        }
        need(!inputs.isEmpty(),"Нет файлов __data, UnityFS или .assets. Для другого имени выберите один файл.");
        try{
            for(Source s:inputs){
                check();if(entries.size()>=MAX_TEXTURES){problem("Достигнут лимит в 20 000 текстур");break;}
                try{
                    UnityFile file=open(s);
                    file.scan(new Visitor(){
                        public void asset(int type,long id,String version,String node,long at,long len,boolean little){
                            objectCount++;
                            if(versions.size()<8&&version!=null&&version.matches("[0-9][a-zA-Z0-9._-]{1,47}"))versions.add(version);
                            if(objects.size()>=20000)return;
                            Asset a=new Asset();a.source=s;a.node=file.nodeName(s.path,node);a.type=type;a.id=id;a.version=version;
                            a.at=at;a.len=len;a.little=little;
                            objects.add(a);String key=a.label();counts.put(key,counts.getOrDefault(key,0)+1);
                        }
                        public void texture(Texture t)throws IOException{
                            if(entries.size()>=MAX_TEXTURES)throw new Limit();
                            t.node=file.nodeName(s.path,t.node);
                            Source side=null;
                            if(t.sidecar!=null){
                                String key=(group(s.path)+t.sidecar).toLowerCase(Locale.ROOT);
                                side=resources.get(key);
                                if(ambiguous.contains(key))t.issue="Несколько файлов "+t.sidecar;
                                else if(side==null)t.issue="Нужен "+t.sidecar+" рядом с пакетом. Откройте папку.";
                            }
                            if(t.issue!=null)unsupported++;
                            entries.add(new Entry(s,t,side));
                        }
                        public void issue(String why){problem(s.path+" • "+why);}
                    });
                }catch(InterruptedIOException e){throw e;}
                catch(IOException|RuntimeException e){problem(s.path+" • "+message(e));}
                progress.update(++checked,inputs.size(),entries.size());
            }
        }finally{release();}
    }
    static String message(Throwable error){
        String m=error.getMessage();
        return m==null||m.isEmpty()?"Не удалось прочитать пакет":m;
    }
    byte[] audioData(Asset a,String path,long position,long size)throws IOException{
        need(size>0 && size<=MAX_BLOCK,"Размер аудиоданных должен быть от 1 байта до 32 МиБ");
        need(position>=0&&position<(1L<<36),"Неверное смещение звука");
        UnityFile file=open(a.source);
        if(path.isEmpty()){
            range(position,size,a.len);
            return file.read(a.at+position,(int)size);
        }
        String leaf=baseName(path);
        need(!leaf.isEmpty()&&!leaf.equals(".")&&!leaf.equals(".."),"Неверное имя аудиоресурса");
        Node node=file.resource(leaf);
        if(node!=null){
            range(position,size,node.len);
            return file.read(node.at+position,(int)size);
        }
        String key=(group(a.source.path)+leaf).toLowerCase(Locale.ROOT);
        Source side=resources.get(key);
        need(!ambiguous.contains(key),"Несколько файлов "+leaf);
        need(side!=null,"Откройте всю папку с файлом "+leaf);
        return readSide(side,position,(int)size);
    }
    private static byte[] readSide(Source side,long position,int size)throws IOException{
        try(InputStream in=side.open()){
            need(in!=null,"Ресурс недоступен");
            while(position>0){
                check();long k=in.skip(Math.min(position,MB));
                if(k<=0){if(in.read()<0)throw new EOFException("Ресурс обрезан");k=1;}
                position-=k;
            }
            byte[] data=new byte[size];
            DataInputStream input=new DataInputStream(in);
            for(int p=0;p<size;p+=65536){
                check();input.readFully(data,p,Math.min(65536,size-p));
            }
            return data;
        }
    }
    byte[] streamed(Entry entry)throws IOException{
        Texture t=entry.tex;
        need(t.size>0&&t.size<=MAX_BLOCK&&t.offset>=0&&t.offset<(1L<<36),"Проверьте размер внешней текстуры");
        return entry.side==null?open(entry.src).read(t.offset,(int)t.size):readSide(entry.side,t.offset,(int)t.size);
    }
    int[] decode(Entry entry)throws IOException{
        check();Texture t=entry.tex;
        if(t.issue!=null)throw new IOException(t.issue);
        long n=Pixels.length(t);need(n>0&&n<=MAX_BLOCK&&n<=t.size,"Проверьте размер текстуры");
        long required=n*2+12L*t.width*t.height;
        Runtime rt=Runtime.getRuntime();
        need(required<rt.maxMemory()-rt.totalMemory()+rt.freeMemory()-8L*MB,"Недостаточно памяти для этой текстуры");
        byte[] pixels;
        if(entry.side==null)pixels=open(entry.src).read(t.offset,(int)n);
        else{
            need(t.offset>=0&&t.offset<(1L<<36),"Неверная позиция ресурса");
            pixels=readSide(entry.side,t.offset,(int)n);
        }
        return Pixels.decode(t,pixels);
    }
    public void close(){
        if(supplement!=null)supplement.close();
        release();
        for(Closeable c:opened)try{c.close();}catch(IOException ignored){}
        opened.clear();if(zipCopy!=null)zipCopy.delete();if(stagedLibrary!=null)stagedLibrary.delete();
    }
}
