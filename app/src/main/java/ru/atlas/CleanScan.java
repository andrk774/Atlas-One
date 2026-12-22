package ru.atlas;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** Read-only inventory. A file belongs to one or more views but is counted only once. */
final class CleanScan {
    static final int CACHE=0,TEMP=1,DUP=2,PHOTO=3,APK=4,DOWNLOAD=5,LARGE=6,OLD=7,LEFT=8;
    static final String[] TITLES={"Кэш","Временные файлы","Точные копии","Похожие фото","Старые APK","Загрузки","Большие файлы","Давно не менялись","Следы приложений"};
    static final String[] NOTES={"В папках кэша, старше суток","TMP, PART и другие, старше суток","Совпадают размер и SHA-256","Близкие цвета, пропорции и яркость","Установщики старше 30 дней","Файлы в папке Download","От 100 МиБ","Без изменений 90 дней","От 30 дней, приложение не найдено или скрыто"};
    static final long DAY=86400000L;
    interface Platform {
        boolean packageUnknown(String id);
        Photo photo(File file)throws IOException;
        void progress(int count,String stage)throws IOException;
    }
    static final class Photo {
        final long hash;
        final int red,green,blue,ratio;
        final byte[] light;
        Photo(long hash,int r,int g,int b,int ratio){this(hash,r,g,b,ratio,null);}
        Photo(long hash,int r,int g,int b,int ratio,byte[] grid){
            this.hash=hash;red=r;green=g;blue=b;this.ratio=ratio;light=grid;
        }
        boolean similar(Photo b){
            if(Math.abs(ratio-b.ratio)>4||Long.bitCount(hash^b.hash)>3
                ||Math.abs(red-b.red)+Math.abs(green-b.green)+Math.abs(blue-b.blue)>=52)return false;
            // Horizontal gradients alone cannot distinguish vertical bands of uniform brightness.
            if(light==null||b.light==null)return true;
            if(light.length!=b.light.length)return false;
            int delta=0;
            for(int i=0;i<light.length;i++)delta+=Math.abs((light[i]&255)-(b.light[i]&255));
            return delta<=18*light.length;
        }
    }
    static final class Item {
        final File file;
        final long bytes,time;
        final Object key;
        int tags;
        boolean keep;
        Item same,like;
        byte[] digest;
        Photo photo;
        Item(File f,BasicFileAttributes attr){
            file=f;bytes=attr.size();time=attr.lastModifiedTime().toMillis();key=attr.fileKey();
        }
        void tag(int n){tags|=1<<n;}
        boolean has(int n){return (tags&(1<<n))!=0;}
        String reasons(){
            List<String> lines=new ArrayList<>();
            for(int type=0;type<NOTES.length;type++)if(has(type))lines.add(TITLES[type]+" • "+NOTES[type]);
            return String.join("\n",lines);
        }
        boolean stable()throws IOException{
            if(!file.getCanonicalFile().equals(file))return false;
            BasicFileAttributes a=attrs(file);
            return a.isRegularFile()&&bytes==a.size()&&time==a.lastModifiedTime().toMillis()&&Objects.equals(key,a.fileKey());
        }
        void check(Set<String> excluded)throws IOException{
            Ops.check();
            if(keep||tags==0||ignored(file,excluded)||!stable())throw new IOException("Список устарел");
            if(like!=null&&!like.stable())throw new IOException("Похожий снимок изменился");
            checkCopy(file);
        }
        void checkCopy(File candidate)throws IOException{
            if(same!=null&&(!same.stable()||!Arrays.equals(Ops.digest(same.file),digest)||!Arrays.equals(Ops.digest(candidate),digest)||!same.stable()))
                throw new IOException("Копии изменились");
        }
    }
    static BasicFileAttributes attrs(File f)throws IOException{
        return Files.readAttributes(f.toPath(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
    }
    static boolean ignored(File file,Set<String> excluded){
        for(File f=file;f!=null;f=f.getParentFile()){
            String s=f.getName();
            if(s.equalsIgnoreCase(".AtlasTrash")||s.equalsIgnoreCase(".Trash")||s.startsWith(".trashed-")||
               s.startsWith(".pending-")||s.startsWith(".atlas-")||excluded.contains(f.getPath()))return true;
        }
        return false;
    }
    final List<Item> items=new ArrayList<>();
    final int[] counts=new int[TITLES.length];
    final long[] sizes=new long[TITLES.length];
    final long[] slices=new long[TITLES.length];
    final Set<String> excluded;
    final long now;
    final Platform service;
    private final Map<String,Boolean> packages=new HashMap<>();
    private final Map<Long,List<Item>> bySize=new HashMap<>();
    private final int budget=(int)Math.min(100000L,Math.max(8000L,Runtime.getRuntime().maxMemory()/2048));
    int scanned,skipped,excludedCount,unreadablePhotos;
    boolean partial,imagesOnly;
    long volume,review;
    CleanScan(Platform p,long now,Set<String> ignored){
        this.service=p;this.now=now;excluded=new HashSet<>(ignored);
    }
    static String fileWord(int n){
        if(n%100>=11&&n%100<=14)return "файлов";
        if(n%10==1)return "файл";
        return n%10>=2&&n%10<=4?"файла":"файлов";
    }
    static boolean image(String name){
        int i=name.lastIndexOf('.');
        if(i<0)return false;
        switch(name.substring(i+1).toLowerCase(Locale.ROOT)){
            case "jpg":case "jpeg":case "webp":case "png":case "heic":case "heif":case "avif":case "bmp":return true;
            default:return false;
        }
    }
    private boolean unknown(File f){
        for(File app=f.getParentFile();app!=null&&app.getParentFile()!=null;app=app.getParentFile()){
            File category=app.getParentFile();
            if(category.getParentFile()!=null&&category.getParentFile().getName().equalsIgnoreCase("Android")
                &&(category.getName().equalsIgnoreCase("media")||category.getName().equalsIgnoreCase("data")||category.getName().equalsIgnoreCase("obb"))){
                String id=app.getName();
                return id.matches("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+")&&packages.computeIfAbsent(id,service::packageUnknown);
            }
        }
        return false;
    }
    private void add(File f,boolean ownCache)throws IOException{
        if(imagesOnly&&!image(f.getName()))return;
        BasicFileAttributes a=attrs(f);
        if(!a.isRegularFile())return;
        String name=f.getName().toLowerCase(Locale.ROOT),path=f.getParent().toLowerCase(Locale.ROOT)+"/";
        long time=a.lastModifiedTime().toMillis();
        long age=time>0&&now>=time?now-time:0;
        if(ownCache&&(age<DAY||name.startsWith("atlas-")||name.endsWith(".part")||name.endsWith(".lock")||name.startsWith("studio-")))return;
        Item x=new Item(f,a);scanned++;volume+=x.bytes;
        if(age>=DAY&&(ownCache||path.contains("/cache/")||path.contains("/.cache/")||path.contains("/.thumbnails/")))x.tag(CACHE);
        if(age>=DAY&&(name.endsWith(".tmp")||name.endsWith(".temp")||name.endsWith(".part")||name.endsWith(".crdownload")))x.tag(TEMP);
        if(age>=30*DAY&&(name.endsWith(".apk")||name.endsWith(".apks")||name.endsWith(".apkm")||name.endsWith(".xapk")))x.tag(APK);
        if(path.contains("/download/")||path.contains("/downloads/"))x.tag(DOWNLOAD);
        if(x.bytes>=100L*1024*1024)x.tag(LARGE);
        if(age>=90*DAY)x.tag(OLD);
        if(age>=30*DAY&&unknown(f))x.tag(LEFT);
        if(imagesOnly)x.tags=0;
        if(x.bytes>0)bySize.computeIfAbsent(x.bytes,k->new ArrayList<>()).add(x);
        items.add(x);
    }
    private void walk(File dir,boolean ownCache,int depth)throws IOException{
        Ops.check();
        if(depth>80||Files.isSymbolicLink(dir.toPath())){skipped++;return;}
        if(ignored(dir,excluded)){excludedCount++;return;}
        // Avoid allocating all child paths when a folder contains hundreds of thousands of files.
        try(DirectoryStream<Path> children=Files.newDirectoryStream(dir.toPath())){
          for(Path path:children){
            File f=path.toFile();
            Ops.check();
            if(scanned>=budget){partial=true;return;}
            if(ignored(f,excluded)){excludedCount++;continue;}
            if(Files.isSymbolicLink(f.toPath())){skipped++;continue;}
            try{
                if(f.isDirectory())walk(f,ownCache,depth+1);
                else if(f.isFile())add(f,ownCache);
            }catch(InterruptedIOException e){throw e;}
            catch(IOException|SecurityException e){skipped++;}
            if((scanned&127)==0)service.progress(scanned,"Поиск файлов");
          }
        }catch(DirectoryIteratorException e){skipped++;}
    }
    private void duplicates()throws IOException{
        for(List<Item> group:bySize.values()){
            if(group.size()<2)continue;
            Map<String,Item> originals=new HashMap<>();
            group.sort(Comparator.comparingInt((Item x)->Integer.bitCount(x.tags)).thenComparing(x->x.file.getPath()));
            for(Item x:group){
                Ops.check();service.progress(scanned,"Сверка копий");
                try{
                    byte[] bytes=Ops.digest(x.file);
                    if(!x.stable()){skipped++;continue;}
                    String key=Base64.getEncoder().encodeToString(bytes);
                    Item first=originals.get(key);
                    if(first==null){originals.put(key,x);continue;}
                    if(first.key!=null&&first.key.equals(x.key)){first.keep=x.keep=true;continue;}
                    first.keep=true;x.same=first;x.digest=bytes;x.tag(DUP);
                }catch(InterruptedIOException e){throw e;}
                catch(IOException|SecurityException e){skipped++;}
            }
        }
        bySize.clear();
    }
    private void photos()throws IOException{
        // Prefer the protected originals as reference photos regardless of directory iteration order.
        items.sort(Comparator.comparing((Item x)->!x.keep).thenComparing(x->x.file.getPath()));
        // Four 16-bit slices guarantee a shared bucket for hashes differing in at most three bits.
        Map<Integer,List<Item>> buckets=new HashMap<>();
        for(Item x:items){
            Ops.check();
            if(!image(x.file.getName())||x.has(DUP)||x.has(CACHE)||x.has(TEMP))continue;
            service.progress(scanned,"Сравнение фотографий");
            try{if(x.stable())x.photo=service.photo(x.file);}
            catch(InterruptedIOException e){throw e;}
            catch(IOException|RuntimeException e){x.photo=null;}
            if(x.photo==null){unreadablePhotos++;continue;}
            for(int j=0;j<4&&x.like==null;j++){
                int key=(j<<16)|(int)((x.photo.hash>>>(j*16))&0xffff);
                List<Item> bucket=buckets.computeIfAbsent(key,k->new ArrayList<>());
                for(Item match:bucket)if(x.photo.similar(match.photo)){
                    if(x.keep)continue;
                    match.keep=true;x.like=match;x.tag(PHOTO);break;
                }
                }
            if(x.like==null)for(int j=0;j<4;j++){
                int key=(j<<16)|(int)((x.photo.hash>>>(j*16))&0xffff);
                List<Item> bucket=buckets.get(key);
                if(bucket.size()<48)bucket.add(x);else partial=true;
            }
        }
    }
    CleanScan run(File root,boolean ownCache)throws IOException{
        if(!root.isDirectory()||!root.canRead()||!root.getCanonicalFile().equals(root))throw new IOException("Нет доступа к выбранной папке");
        walk(root,ownCache,0);
        duplicates();
        if(!ownCache)photos();
        items.removeIf(x->x.tags==0||x.keep);
        for(Item x:items){
            review+=x.bytes;
            int primary=x.has(DUP)?DUP:Integer.numberOfTrailingZeros(x.tags);
            slices[primary]+=x.bytes;
            for(int i=0;i<counts.length;i++)if(x.has(i)){counts[i]++;sizes[i]+=x.bytes;}
        }
        items.sort(Comparator.comparingLong((Item x)->x.bytes).reversed().thenComparing(x->x.file.getPath()));
        return this;
    }
    String prompt(){
        StringBuilder s=new StringBuilder("Дай краткие рекомендации по проверке памяти Android. Данные только по одной папке. Категории могут пересекаться. Не предлагай удаление без просмотра.\n");
        for(int i=0;i<counts.length;i++)s.append(TITLES[i]).append(" · ").append(counts[i]).append(" шт. · ").append(Ops.size(sizes[i])).append('\n');
        return s.append("Всего для просмотра без повторов · ").append(Ops.size(review)).toString();
    }
}
