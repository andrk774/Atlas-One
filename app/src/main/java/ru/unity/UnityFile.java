package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.tukaani.xz.LZMAInputStream;

/** Read-only address space of one UnityFS or standalone serialized file.
 * Only the last requested block is kept. Node paths never become filesystem paths. */
final class UnityFile implements Closeable {
    static final int MB=1<<20, MAX_META=12*MB, MAX_BLOCK=32*MB;
    static void need(boolean b,String message)throws IOException{if(!b)throw new IOException(message);}
    static void check()throws IOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Прервано");}
    static void range(long off,long len,long total)throws IOException{
        need(off>=0&&len>=0&&off<=total&&len<=total-off,"Данные выходят за границы файла");
    }
    static final class In {
        final ByteBuffer buf;
        In(byte[] raw){buf=ByteBuffer.wrap(raw);}
        int u8(){return buf.get()&255;}
        int u16(){return buf.getShort()&65535;}
        int i(){return buf.getInt();}
        long u32(){return i()&0xffffffffL;}
        long l(){return buf.getLong();}
        int pos(){return buf.position();}
        int size(int limit)throws IOException{
            int n=i();need(n>=0&&n<=limit,"Некорректный размер в заголовке");return n;
        }
        void skip(long n)throws IOException{range(0,n,buf.remaining());buf.position(pos()+(int)n);}
        void align(int n)throws IOException{skip((-pos())&(n-1));}
        String zero()throws IOException{
            int a=pos();while(u8()!=0)need(pos()-a<=4096,"Слишком длинное имя");
            return new String(buf.array(),a,pos()-a-1,StandardCharsets.UTF_8);
        }
        String string()throws IOException{
            int n=size(4096),p=pos();skip(n);align(4);
            return new String(buf.array(),p,n,StandardCharsets.UTF_8);
        }
    }
    static final class Node {
        final long at,len;
        final String name;
        Node(String name,long at,long len){this.name=name;this.at=at;this.len=len;}
    }
    static final class Block {
        long start,file;int unpacked,packed,method;
    }
    private final RandomAccessFile input;
    private final List<Block> blocks=new ArrayList<>();
    private final List<Node> entries=new ArrayList<>();
    private long span;
    private Block cached;
    private byte[] cache;
    private String revision="";
    private boolean bundle;
    UnityFile(File file)throws IOException{
        input=new RandomAccessFile(file,"r");
        try{
            span=input.length();
            need(span>=20,"Файл слишком короткий");
            byte[] signature=raw(0,8);
            if(Arrays.equals(signature,"UnityFS\0".getBytes(StandardCharsets.US_ASCII)))openBundle();
            else entries.add(new Node(file.getName(),0,span));
        }catch(IOException|RuntimeException|Error e){input.close();throw e;}
    }
    public void close()throws IOException{cache=null;input.close();}
    private byte[] raw(long offset,int n)throws IOException{
        check();range(offset,n,input.length());need(n<=MAX_BLOCK+MB,"Слишком большой блок");
        byte[] data=new byte[n];input.seek(offset);input.readFully(data);return data;
    }
    private void openBundle()throws IOException{
        bundle=true;
        long length=span;
        In h=new In(raw(0,(int)Math.min(8192,length)));h.skip(8);
        int version=h.i();need(version>=6&&version<=9,"Версия UnityFS "+version+" не поддерживается");
        h.zero();revision=h.zero();
        long end=h.l();range(0,end,length);
        int packed=h.size(MAX_META),decoded=h.size(MAX_META),flags=h.i();
        need((flags&64)!=0,"Раздельный каталог UnityFS не поддерживается");
        if(version>=7)h.align(16);
        long data=h.pos(),info=(flags&128)!=0?end-packed:data;
        range(info,packed,end);
        In index=new In(inflate(raw(info,packed),decoded,flags&63));
        if(info==data)data+=packed;else end=info;
        if((flags&512)!=0)data=(data+15)&~15L;
        index.skip(16);int count=index.size(65536);
        span=0;
        for(int n=0;n<count;n++){
            Block b=new Block();b.start=span;b.file=data;
            b.unpacked=index.size(MAX_BLOCK);b.packed=index.size(MAX_BLOCK+MB);b.method=index.u16()&63;
            need(b.unpacked>0&&b.packed>0,"Пустой блок UnityFS");range(data,b.packed,end);
            data+=b.packed;span+=b.unpacked;blocks.add(b);
        }
        int files=index.size(16384);
        for(int i=0;i<files;i++){
            long pos=index.l(),len=index.l();index.skip(4);String name=index.zero();
            range(pos,len,span);entries.add(new Node(name,pos,len));
        }
    }
    static byte[] inflate(byte[] src,int len,int kind)throws IOException{
        check();need(len>=0&&len<=MAX_BLOCK,"Слишком большой блок UnityFS");
        if(kind==0){need(src.length==len,"Неверный размер блока");return src;}
        need(kind>=1&&kind<=3,"Метод сжатия UnityFS "+kind+" не поддерживается");
        byte[] dst=new byte[len];
        if(kind==1){
            need(src.length>=10,"Повреждено описание LZMA");
            int dict=ByteBuffer.wrap(src,1,4).order(ByteOrder.LITTLE_ENDIAN).getInt();
            need(dict>=0&&dict<=32*MB,"Словарь LZMA превышает 32 МиБ");
            try(LZMAInputStream in=new LZMAInputStream(new ByteArrayInputStream(src,5,src.length-5),len,src[0],dict)){
                in.enableRelaxedEndCondition();
                new DataInputStream(in).readFully(dst);
            }
            return dst;
        }
        // Unity stores raw LZ4 blocks (both normal and high compression).
        int a=0,d=0;
        while(a<src.length){
            int token=src[a++]&255,n=token>>>4;
            if(n==15){int add;do{need(a<src.length&&n<=len,"Повреждён LZ4");add=src[a++]&255;n+=add;}while(add==255);}
            range(a,n,src.length);range(d,n,len);
            System.arraycopy(src,a,dst,d,n);a+=n;d+=n;
            if(a==src.length)break;
            range(a,2,src.length);int back=(src[a]&255)|((src[a+1]&255)<<8);a+=2;
            need(back>0&&back<=d,"Неверная ссылка LZ4");
            n=(token&15)+4;
            if(n==19){int add;do{need(a<src.length&&n<=len,"Повреждён LZ4");add=src[a++]&255;n+=add;}while(add==255);}
            range(d,n,len);
            while(n>0){int part=Math.min(n,back);System.arraycopy(dst,d-back,dst,d,part);d+=part;n-=part;back*=2;}
        }
        need(d==len,"Неполный блок LZ4");return dst;
    }
    byte[] read(long off,int n)throws IOException{
        range(off,n,span);check();need(n<=MAX_BLOCK,"Превышен лимит чтения");
        if(!bundle)return raw(off,n);
        byte[] dst=new byte[n];int copied=0;
        while(copied<n){
            long p=off+copied;
            if(cached==null||p<cached.start||p>=cached.start+cached.unpacked){
                int lo=0,hi=blocks.size();
                while(lo+1<hi){int m=(lo+hi)>>>1;if(blocks.get(m).start<=p)lo=m;else hi=m;}
                Block b=blocks.get(lo);
                cached=null;cache=null;
                cache=inflate(raw(b.file,b.packed),b.unpacked,b.method);cached=b;
            }
            int relative=(int)(p-cached.start),part=Math.min(n-copied,cached.unpacked-relative);
            System.arraycopy(cache,relative,dst,copied,part);copied+=part;
        }
        return dst;
    }
    static final class Limit extends IOException {Limit(){super("Достигнут лимит текстур");}}
    interface Visitor {
        default void asset(int type,long id,String version,String node,long at,long len,boolean little){}
        void texture(Texture t)throws IOException;
        void issue(String description);
    }
    static final class Texture{
        String name,version,node,sidecar,issue;
        long id,offset,size;
        int width,height,format;
        String details(){return width+" × "+height+"  •  "+Pixels.label(format);}
    }
    static String baseName(String p){int k=Math.max(p.lastIndexOf('/'),p.lastIndexOf('\\'));return p.substring(k+1);}
    String nodeName(String source,String node){return bundle?node:baseName(source);}
    Node resource(String leaf)throws IOException{
        Node found=null;
        for(Node n:entries)if(baseName(n.name).equalsIgnoreCase(leaf)){
            need(found==null,"Неоднозначный ресурс");found=n;
        }
        return found;
    }
    void scan(Visitor visitor)throws IOException{
        boolean recognized=false;
        for(Node node:entries){
            check();
            if(node.name.toLowerCase(Locale.ROOT).endsWith(".ress")||node.name.endsWith(".resource")||node.len<20)continue;
            try{
                if(serialized(node,visitor))recognized=true;
            }catch(InterruptedIOException|Limit ex){throw ex;}
            catch(IOException ex){
                if(!bundle)throw ex;
                visitor.issue(node.name+" • "+ex.getMessage());
            }catch(BufferUnderflowException|IndexOutOfBoundsException ex){visitor.issue("Повреждён каталог "+node.name);}
        }
        if(!bundle&&!recognized)throw new IOException("Нужен UnityFS или файл ресурсов Unity 2018.2 и новее");
    }
    private boolean serialized(Node node,Visitor visitor)throws IOException{
        In head=new In(read(node.at,(int)Math.min(48,node.len)));
        long meta=head.u32(),fileSize=head.u32();int format=head.i();long offset=head.u32();int endian=head.u8();head.skip(3);
        if(format<17||format>23||endian>1)return false;
        if(format>=22){meta=head.u32();fileSize=head.l();offset=head.l();head.skip(8);}
        need(fileSize<=node.len&&fileSize>=offset&&meta<=MAX_META,"Некорректный размер файла ресурсов");
        range(head.pos(),meta,offset);
        In db=new In(read(node.at+head.pos(),(int)meta));
        if(endian==0)db.buf.order(ByteOrder.LITTLE_ENDIAN);
        String version=db.zero();
        if(version.isEmpty()||version.startsWith("0."))version=revision;
        String[] parts=version.split("\\.");
        int year,minor;
        try{year=Integer.parseInt(parts[0]);minor=Integer.parseInt(parts[1]);}
        catch(Exception ex){throw new IOException("Не распознана версия Unity");}
        need(year>=2018&&year<=6000&&(year>2018||minor>=2),"Версия Unity "+version+" не поддерживается");
        db.skip(4);boolean tree=db.u8()!=0;
        int[] types=new int[db.size(32768)];
        for(int j=0;j<types.length;j++){
            int type=types[j]=db.i();db.skip(3+(type==114?16:0)+16);
            if(tree){
                if(format==23)throw new IOException("Внешнее дерево типов не поддерживается");
                int nodes=db.size(200000),strings=db.size(MAX_META);
                db.skip((format>=19?32L:24L)*nodes+strings);
                if(format>=21)db.skip(4L*db.size(200000));
            }
        }
        int count=db.size(500000);
        for(int i=0;i<count;i++){
            if((i&127)==0)check();
            db.align(4);
            long id=db.l(),pos=format>=22?db.l():db.u32(),size=db.u32();int type=db.i();
            need(type>=0&&type<types.length,"Неверный индекс типа");
            if(pos>=0&&pos<=fileSize-offset&&size<=fileSize-offset-pos)
                visitor.asset(types[type],id,version,node.name,node.at+offset+pos,size,endian==0);
            else {visitor.issue("Неверная позиция объекта #"+id);continue;}
            if(types[type]!=28)continue;
            Texture t;
            try{
                range(pos,size,fileSize-offset);
                t=texture(node,offset+pos,size,year,minor,db.buf.order());
            }catch(InterruptedIOException ex){throw ex;}
            catch(IOException|BufferUnderflowException|IndexOutOfBoundsException ex){
                visitor.issue("Не прочитан Texture2D #"+id+" • "+(ex.getMessage()==null?"неполный заголовок":ex.getMessage()));continue;
            }
            t.id=id;t.version=version;t.node=node.name;
            if(t.name.trim().isEmpty())t.name="Texture_"+id;
            visitor.texture(t);
        }
        return true;
    }
    private Texture texture(Node node,long start,long len,int year,int minor,ByteOrder order)throws IOException{
        In r=new In(read(node.at+start,(int)Math.min(len,16384)));r.buf.order(order);
        Texture t=new Texture();t.name=r.string();
        boolean modern=year>2023||year==2023&&minor>=2;
        r.skip(modern?4:8);
        t.width=r.i();t.height=r.i();r.skip(year>=2020?8:4);
        t.format=r.i();r.skip(4);
        need(t.width>0&&t.height>0&&t.width<=65536&&t.height<=65536,"Ошибка размеров Texture2D");
        r.skip(4);
        if(year>2022||year==2022&&minor>=2){r.string();r.skip(4);}
        r.skip(4);int images=r.i(),dimension=r.i();
        r.skip(32);
        if(year>2020||year==2020&&minor>=2){r.skip(r.size(8192));r.align(4);}
        t.size=r.u32();
        if(t.size!=0){
            range(r.pos(),t.size,len);t.offset=node.at+start+r.pos();
        }else{
            long stream=year>=2020?r.l():r.u32();t.size=r.u32();String resource=baseName(r.string());
            need(!resource.isEmpty()&&!resource.equals(".")&&!resource.equals("..")&&stream>=0,"Нет файла с пикселями");
            Node found=resource(resource);
            if(found!=null){range(stream,t.size,found.len);t.offset=found.at+stream;}
            else {t.sidecar=resource;t.offset=stream;}
        }
        if(images!=1||dimension!=2)t.issue="Поддерживается только Texture2D";
        else if(order==ByteOrder.BIG_ENDIAN)t.issue="Порядок байтов платформы не поддерживается";
        else if(Pixels.length(t)<0)t.issue="Нет декодера для "+Pixels.label(t.format);
        else if(Pixels.length(t)>t.size)t.issue="Данных пикселей недостаточно";
        else if(Pixels.length(t)>MAX_BLOCK||(long)t.width*t.height>16777216)t.issue="Текстура слишком большая";
        return t;
    }
}
