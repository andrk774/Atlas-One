package ru.atlas.one;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;
import java.util.jar.*;
import java.util.zip.*;

/** No archive entry or descriptor URL is ever resolved as a filesystem path. */
final class JavaLibrary {
    static final int MAX=32<<20, SOURCE=64<<10, MAX_ENTRIES=10000;
    static final String ID="[0-9a-f]{64}\\.(jar|class|java|jad)";
    static final String[] SIZES={"176 × 220","240 × 320","320 × 240","360 × 640"};
    static final int[] WIDTH={176,240,320,360}, HEIGHT={220,320,240,640}, HEAP={1,4,8};
    static final String[] ENGINES={"Локально · без сети","J2ME Loader","Jar Runner · Java 17","Jar Runner Pro · Java 21"};
    static final String[] PACKAGES={"","ru.playsoftware.j2meloader","com.coobbi.jre","com.coobbi.jre.pro"};
    static final String[] KEYSETS={"Стрелки и цифры","Только стрелки","Только цифры","Без клавиш"};
    static final String[] SCALES={"Вписать","Растянуть","Целое увеличение"};
    static final String KEYS="←↑●↓→123456789*0#";
    static final class Profile {
        int engine,size=1,heap=1,keys,scale;
        String layout=KEYS;
        boolean fullscreen;
        int key(char label){
            int pos=KEYS.indexOf(label);
            if(pos<0)throw new IllegalArgumentException("Нет такой клавиши");
            return pos<5?codes()[new int[]{2,0,4,1,3}[pos]]:label;
        }
        String args="", mapping="-1 -2 -3 -4 -5";
        byte[] records=new byte[0];
        int[] codes(){
            String[] keys=mapping.trim().split("\\s+");
            if(keys.length!=5)throw new IllegalArgumentException("Нужно пять кодов клавиш");
            int[] values=new int[5];
            for(int i=0;i<5;i++)values[i]=Integer.parseInt(keys[i]);
            return values;
        }
        void validate()throws IOException{
            if(engine<0||engine>=ENGINES.length||size<0||size>=SIZES.length||heap<0||heap>=HEAP.length||
               keys<0||keys>=KEYSETS.length||args.length()>512||mapping.length()>60||records.length>65536)
                throw new IOException("Неверные настройки");
            if(scale<0||scale>=SCALES.length||layout.length()!=KEYS.length())throw new IOException("Проверьте масштаб и раскладку");
            for(int k=0;k<KEYS.length();k++)if(layout.indexOf(KEYS.charAt(k))<0)throw new IOException("Повтор клавиши");
            try{codes();}catch(IllegalArgumentException e){throw new IOException("Проверьте пять кодов клавиш");}
        }
        byte[] backup(String id)throws IOException{
            validate();
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            DataOutputStream out=new DataOutputStream(bytes);
            out.writeUTF("AtlasJava2");out.writeUTF(id);
            out.writeInt(engine);out.writeInt(size);out.writeInt(heap);out.writeInt(keys);
            out.writeUTF(args);out.writeUTF(mapping);out.writeUTF(layout);out.writeInt(scale);out.writeBoolean(fullscreen);out.writeInt(records.length);out.write(records);
            out.write(digest().digest(bytes.toByteArray()));return bytes.toByteArray();
        }
        static Profile restore(String id,byte[] data)throws IOException{
            int n=data.length-32;
            if(n<0||n>70000||!MessageDigest.isEqual(Arrays.copyOfRange(data,n,data.length),digest().digest(Arrays.copyOf(data,n))))
                throw new IOException("Повреждённая копия Java-центра");
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(data,0,n));
            String version=in.readUTF();
            if(!("AtlasJava1".equals(version)||"AtlasJava2".equals(version))||!id.equals(in.readUTF()))throw new IOException("Копия относится к другой программе");
            Profile p=new Profile();p.engine=in.readInt();p.size=in.readInt();p.heap=in.readInt();p.keys=in.readInt();
            p.args=in.readUTF();p.mapping=in.readUTF();
            if(version.equals("AtlasJava2")){p.layout=in.readUTF();p.scale=in.readInt();p.fullscreen=in.readBoolean();}
            int len=in.readInt();if(len<0||len!=in.available())throw new IOException("Ошибка размера сохранения");
            p.records=new byte[len];in.readFully(p.records);p.validate();return p;
        }
    }
    static class Info {
        final String id,ext;
        String title,main="",midlet="",icon="",vendor="",version="",url="";
        byte[] cover;
        int count,major,classes;
        boolean preview;
        String issue="";
        String diagnose(){
            if(!issue.isEmpty())return issue;
            if(preview)return "Экспериментальный байт-код. Пересоберите программу без --enable-preview.";
            if(major>65)return "Java "+(major-44)+" (CLASS "+major+"). Для локального запуска пересоберите с --release 21 или ниже.";
            if(classes>256)return "В JAR "+classes+" классов. Локальный предел — 256.";
            if(ext.equals("jar")&&classes==0)return "В JAR нет классов Java для запуска.";
            if(ext.equals("jar")&&midlet.isEmpty()&&main.isEmpty())return "Нет Main-Class. Локальный запуск найдёт единственный public static void main(String[]).";
            return "";
        }
        long size,jarSize=-1;
        final List<String> entries=new ArrayList<>();
        Info(String id,String name){this.id=id;ext=ext(id);title=name;}
        void metadata(Attributes a)throws IOException{
            if(a==null)return;
            main=get(a,"Main-Class");
            String[] parts=get(a,"MIDlet-1").split(",",-1);
            if(parts.length==3){midlet=parts[2].trim();icon=parts[1].trim();}
            String label=get(a,"MIDlet-Name");
            if(label.isEmpty()&&parts.length==3)label=parts[0].trim();
            if(label.isEmpty())label=get(a,"Implementation-Title");
            if(!label.isEmpty())title=clean(label);
            vendor=clean(get(a,"MIDlet-Vendor"));version=clean(get(a,"MIDlet-Version"));
            url=get(a,"MIDlet-Jar-URL");String size=get(a,"MIDlet-Jar-Size");
            if(!size.isEmpty())try{jarSize=Long.parseLong(size);if(jarSize<0)throw new NumberFormatException();}
                catch(NumberFormatException e){throw new IOException("Ошибка MIDlet-Jar-Size");}
            if(icon.isEmpty())icon=get(a,"MIDlet-Icon");
            if(icon.startsWith("/"))icon=icon.substring(1);
        }
        void pair(Info jar)throws IOException{
            if(!"jad".equals(ext)||!"jar".equals(jar.ext)||jar.midlet.isEmpty()||
                jarSize>=0&&jarSize!=jar.size||!midlet.isEmpty()&&!midlet.equals(jar.midlet)||
                !vendor.isEmpty()&&!vendor.equals(jar.vendor)||!version.isEmpty()&&!version.equals(jar.version)||
                !title.equals(jar.title))throw new IOException("JAR не соответствует описанию JAD. Проверьте имя, размер и версию.");
        }
        String type(){
            if("jad".equals(ext))return "Описание JAD";
            if("java".equals(ext))return "Исходник Java";
            if(!midlet.isEmpty())return "Java ME · MIDlet";
            if(ext.equals("jar")&&main.isEmpty())return "Библиотека JAR";
            return ext.toUpperCase(Locale.ROOT)+(major>=45?" · Java "+(major-44):"");
        }
    }
    static String clean(String text){
        text=text.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();
        return text.substring(0,Math.min(140,text.length()));
    }
    static String get(Attributes a,String key){String v=a.getValue(key);return v==null?"":v.trim();}
    static String ext(String name){return name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);}
    static MessageDigest digest(){try{return MessageDigest.getInstance("SHA-256");}catch(Exception e){throw new AssertionError(e);}}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte x:b)s.append(Integer.toHexString(256+(x&255)).substring(1));return s.toString();}
    static byte[] read(InputStream in,int limit)throws IOException{
        try(InputStream source=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            if(source==null)throw new IOException("Не удалось открыть файл");
            copy(source,out,limit);return out.toByteArray();
        }
    }
    static void copy(InputStream in,OutputStream out,int cap)throws IOException{
        byte[] b=new byte[16384];int n;
        while((n=in.read(b))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if((cap-=n)<0)throw new IOException("Файл превышает лимит");
            out.write(b,0,n);
        }
    }
    static Info add(File dir,String name,InputStream input,Info jad)throws IOException{
        String ext=ext(name);
        if(!ext.matches("jar|jad|java|class"))throw new IOException("Выберите JAR, JAD, CLASS или JAVA");
        if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Не удалось создать библиотеку");
        File tmp=File.createTempFile("import-",".tmp",dir);
        try{
            MessageDigest hash=digest();
            try(OutputStream out=new java.security.DigestOutputStream(new FileOutputStream(tmp),hash)){
                copy(input,out,ext.matches("java|jad")?SOURCE:MAX);
            }
            if(tmp.length()==0)throw new IOException("Пустой файл");
            String id=hex(hash.digest())+"."+ext;
            Info info=inspect(tmp,id,clean(name));
            if(jad!=null)jad.pair(info);
            File file=new File(dir,id);
            if(!file.exists())Files.move(tmp.toPath(),file.toPath());
            return info;
        }finally{tmp.delete();}
    }
    private static void header(Info info,InputStream source)throws IOException{
        try(DataInputStream in=new DataInputStream(source)){
            if(in.readInt()!=0xcafebabe)throw new IOException("Некорректный заголовок CLASS");
            info.preview=in.readUnsignedShort()==65535;info.major=in.readUnsignedShort();
            if(info.major<45)throw new IOException("Некорректная версия CLASS "+info.major);
        }catch(EOFException e){throw new IOException("Неполный заголовок CLASS");
        }
    }
    static Info inspect(File f,String id,String name)throws IOException{
        if(!id.matches(ID)||!f.isFile())throw new IOException("Нет файла в библиотеке");
        Info info=new Info(id,name);info.size=f.length();
        switch(info.ext){
        case "java":break;
        case "class":header(info,new FileInputStream(f));
            if(f.length()>524288)info.issue="Файл CLASS превышает локальный предел 512 КиБ.";
            break;
        case "jad":{
            Attributes attrs=new Attributes();
            String raw=new String(read(new FileInputStream(f),SOURCE),StandardCharsets.UTF_8).replaceFirst("^\uFEFF","");
            for(String line:raw.replaceAll("\\r?\\n ","").split("\\r?\\n")){
                int i=line.indexOf(':');if(i<=0)continue;
                try{attrs.putValue(line.substring(0,i).trim(),line.substring(i+1).trim());}
                catch(IllegalArgumentException e){throw new IOException("Некорректная строка JAD");}
            }
            info.metadata(attrs);
            if(info.midlet.isEmpty()&&info.url.isEmpty())throw new IOException("Описание JAD не содержит сведений о MIDlet");
            break;
        }
        case "jar":
            try(ZipFile zip=new ZipFile(f)){
                if(zip.size()>MAX_ENTRIES)throw new IOException("Слишком много записей в JAR");
                Enumeration<? extends ZipEntry> entries=zip.entries();
                Set<String> unique=new HashSet<>();ZipEntry mf=null;
                while(entries.hasMoreElements()){
                    ZipEntry e=entries.nextElement();String n=e.getName();
                    if(n.length()>512||!unique.add(n)||n.startsWith("/")||n.contains("\\")||Arrays.asList(n.split("/")).contains(".."))
                        throw new IOException("Недопустимое имя в JAR");
                    if(n.equalsIgnoreCase("META-INF/MANIFEST.MF")){
                        if(mf!=null)throw new IOException("В JAR несколько манифестов");
                        mf=e;
                    }
                    if(!e.isDirectory()){info.entries.add(n);info.count++;}
                    if(n.endsWith(".class")&&!n.startsWith("META-INF/")&&!n.equals("module-info.class")){
                        info.classes++;
                        if(e.getSize()>524288)info.issue=clean(n)+" превышает локальный предел 512 КиБ.";
                    }
                }
                if(mf!=null)info.metadata(new java.util.jar.Manifest(new ByteArrayInputStream(read(zip.getInputStream(mf),SOURCE))).getMainAttributes());
                String entry=info.midlet.isEmpty()?info.main:info.midlet;
                if(!entry.isEmpty()){
                    ZipEntry cls=zip.getEntry(entry.replace('.','/')+".class");
                    if(cls!=null)header(info,zip.getInputStream(cls));
                    else info.issue="В JAR нет объявленного класса "+clean(entry)+". Проверьте манифест и комплектность архива.";
                }
                if(!info.icon.isEmpty()){
                    ZipEntry img=zip.getEntry(info.icon);
                    if(img!=null&&img.getSize()>0&&img.getSize()<=262144)info.cover=read(zip.getInputStream(img),262144);
                }
            }
        }
        return info;
    }
}
