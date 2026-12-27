package ru.tools;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import me.zhanghai.android.libarchive.Archive;
import org.tukaani.xz.SingleXZInputStream;
import static ru.tools.AiNet.require;

class OfflineArchive {
    final FileChannel in;
    final long size;
    OfflineArchive(FileChannel channel)throws IOException{in=channel;size=in.size();require(size>0,"Нужен файл с произвольным доступом на устройстве");}
    static ByteBuffer little(byte[] data){return ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);}
    static long uint(ByteBuffer b,int pos){return b.getInt(pos)&0xffffffffL;}
    byte[] read(long pos,int len)throws IOException{
        require(pos>=0&&len>=0&&len<=8388608&&pos<=size-len,"Повреждённый блок или превышен лимит 8 МиБ");
        ByteBuffer buf=ByteBuffer.allocate(len);
        while(buf.hasRemaining())require(in.read(buf,pos+buf.position())>0,"Не удалось прочитать локальный файл");
        return buf.array();
    }
    long offset(long index)throws IOException{return little(read(index,8)).getLong();}
    static byte[] zstd(byte[] data,int max)throws Exception{
        require(data.length>=4&&little(data).getInt(0)==0xfd2fb528,"Неверный заголовок Zstandard");
        long a=Archive.readNew();
        ByteBuffer input=ByteBuffer.allocateDirect(data.length);input.put(data);input.flip();
        try{
            Archive.readSupportFilterAll(a);Archive.readSupportFormatRaw(a);
            Archive.readOpenMemory(a,input);
            require(Archive.readNextHeader(a)!=0&&Archive.filterCode(a,0)==Archive.FILTER_ZSTD,"Нужна поддержка Zstandard");
            ByteArrayOutputStream out=new ByteArrayOutputStream();
            ByteBuffer buf=ByteBuffer.allocateDirect(32768);byte[] temp=new byte[32768];
            while(true){
                buf.clear();Archive.readData(a,buf);int n=buf.position();
                if(n==0)break;
                require(n<=max-out.size(),"Слишком большой распакованный блок");
                buf.flip();buf.get(temp,0,n);out.write(temp,0,n);
            }
            return out.toByteArray();
        }finally{synchronized(input){Archive.readFree(a);}}
    }
    static byte[] inflate(byte[] bytes,int flag,int max)throws Exception{
        if(flag==1){require(bytes.length<=max,"Блок слишком велик");return bytes;}
        if(flag==4)return zstd(bytes,max);
        require(flag==2,"Поддерживаются несжатые данные, gzip и Zstandard");
        try(InputStream stream=new GZIPInputStream(new ByteArrayInputStream(bytes))){return AiNet.read(stream,max);}
    }
    static final class Zim extends OfflineArchive {
        final long entries,clusters,paths,clusterTable,checksum;
        final List<String> types=new ArrayList<>();
        static class Row{
            String path,title,ns;long cluster,index;int mime;long redirect=-1;
            String key(){return ns+path;}
        }
        Zim(FileChannel f)throws IOException{
            super(f);ByteBuffer h=little(read(0,80));
            require(h.getInt(0)==0x044d495a&&(h.getShort(4)==5||h.getShort(4)==6),"Ожидается ZIM 5 или 6");
            entries=uint(h,24);clusters=uint(h,28);paths=h.getLong(32);clusterTable=h.getLong(48);
            long mime=h.getLong(56);checksum=h.getLong(72);
            require(entries>0&&clusters>0&&paths>=80&&paths<=size-8*entries&&clusterTable>=80&&clusterTable<=size-8*clusters&&mime>=80&&mime<size,"Повреждены таблицы ZIM");
            ByteBuffer names=little(read(mime,(int)Math.min(65536,size-mime)));
            while(names.hasRemaining()&&names.get(names.position())!=0)types.add(cstring(names));
        }
        static String cstring(ByteBuffer b)throws IOException{
            int pos=b.position();
            while(b.hasRemaining())if(b.get()==0)return new String(b.array(),pos,b.position()-pos-1,StandardCharsets.UTF_8);
            throw new AiNet.Problem("Неполная строка ZIM");
        }
        Row row(long i)throws IOException{
            require(i>=0&&i<entries,"Нет такой статьи");
            long at=offset(paths+i*8);
            require(at>=80&&at<=size-12,"Неверный индекс статьи");
            ByteBuffer b=little(read(at,(int)Math.min(8192,size-at)));
            Row r=new Row();r.mime=b.getShort(0)&65535;r.ns=String.valueOf((char)(b.get(3)&255));
            if(r.mime==65535){r.redirect=uint(b,8);b.position(12);}
            else if(r.mime>=65533)b.position(8);
            else{require(b.limit()>=16,"Неполная запись");r.cluster=uint(b,8);r.index=uint(b,12);b.position(16);}
            r.path=cstring(b);r.title=cstring(b);if(r.title.isEmpty())r.title=r.path;
            return r;
        }
        static int compare(String a,String b){
            byte[] x=AiMemory.bytes(a),y=AiMemory.bytes(b);
            for(int i=0;i<Math.min(x.length,y.length);i++)if(x[i]!=y[i])return (x[i]&255)-(y[i]&255);
            return x.length-y.length;
        }
        Map<Long,String> find(String text)throws IOException{
            String q=text.trim().replace(' ','_');
            Set<String> keys=new LinkedHashSet<>();keys.add(q);
            if(!q.isEmpty()){
                keys.add(q.substring(0,1).toUpperCase(Locale.ROOT)+q.substring(1));
                keys.add(q.toLowerCase(Locale.ROOT));
            }
            Map<Long,String> hits=new LinkedHashMap<>();
            for(String ns:new String[]{"C","A"})for(String key:keys){
                String prefix=ns+key;long l=0,h=entries;
                while(l<h){long m=(l+h)>>>1;if(compare(row(m).key(),prefix)<0)l=m+1;else h=m;}
                for(long i=l;i<Math.min(l+200,entries)&&hits.size()<32;i++){
                    Row r=row(i);if(!r.key().startsWith(prefix))break;
                    if(r.redirect>=0||(r.mime<types.size()&&types.get(r.mime).startsWith("text/")))hits.put(i,AiMemory.clip(r.title,180));
                }
            }
            return hits;
        }
        String article(long id)throws Exception{
            Row r=row(id);for(int i=0;r.redirect>=0&&i<12;i++)r=row(r.redirect);
            require(r.redirect<0&&r.cluster<clusters&&r.mime<types.size()&&types.get(r.mime).startsWith("text/"),"Нужен текстовый материал без циклических ссылок");
            long pos=offset(clusterTable+r.cluster*8);
            long end=r.cluster+1<clusters?offset(clusterTable+8*(r.cluster+1)):(checksum>0?checksum:size);
            require(pos>=80&&end<=size&&end>pos,"Неверный адрес кластера");
            int info=read(pos,1)[0]&255,step=(info&16)==0?4:8,mode=info&15;
            require(info<32&&r.index<=Integer.MAX_VALUE/step-2,"Неподдерживаемая структура кластера");
            int entry=(int)r.index*step;
            byte[] body;
            if(mode<=1){
                require(end-pos-1>=entry+2L*step,"Повреждённый индекс");
                ByteBuffer offsets=little(read(pos+1+entry,step*2));
                long a=ptr(offsets,0,step),b=ptr(offsets,step,step);
                require(a>=entry+2L*step&&b>=a&&b<=end-pos-1&&b-a<=2097152,"Материал больше 2 МиБ или повреждён");
                body=read(pos+1+a,(int)(b-a));
            }else{
                require(mode==4||mode==5,"Нужен ZIM с XZ или Zstandard");
                byte[] raw=read(pos+1,(int)Math.min(end-pos-1,8388608));
                byte[] data;
                if(mode==5)data=zstd(raw,8388608);
                else try(InputStream stream=new SingleXZInputStream(new ByteArrayInputStream(raw),32768)){data=AiNet.read(stream,8388608);}
                ByteBuffer b=little(data);require(entry<=data.length-2*step,"Повреждён индекс ZIM");
                long lo=ptr(b,entry,step),hi=ptr(b,entry+step,step);
                require(lo>=entry+2L*step&&hi>=lo&&hi<=data.length&&hi-lo<=2097152,"Неверный размер статьи");
                body=Arrays.copyOfRange(data,(int)lo,(int)hi);
            }
            String content=AiDeveloper.utf8(body);
            if(types.get(r.mime).contains("html")){
                org.jsoup.nodes.Document doc=org.jsoup.Jsoup.parse(content);
                doc.select("script,style,nav,noscript").remove();
                StringBuilder text=new StringBuilder();
                for(org.jsoup.nodes.Element e:doc.select("h1,h2,h3,p,li,pre"))if(e.hasText())text.append(e.text()).append("\n\n");
                content=text.length()>0?text.toString():doc.text();
            }
            require(!content.trim().isEmpty(),"В статье нет текста");
            return AiMemory.clip(content.trim(),KnowledgeStore.MAX_TEXT);
        }
        static long ptr(ByteBuffer b,int off,int step){return step==4?uint(b,off):b.getLong(off);}
    }
}
