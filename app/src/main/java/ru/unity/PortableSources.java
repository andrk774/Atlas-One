package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

/** ECMA-335 portable debug information. Source Link URLs are never resolved. */
final class PortableSources {
    static final String EMBEDDED="0e8a571b-6926-466e-b4ad-8ab04611f5fe";
    private final ByteBuffer data;
    private final int[] rows=new int[64];
    private int docs,docWidth,guidSize,blobSize,guids,guidsEnd,blobs,blobsEnd;
    private final List<Integer> values=new ArrayList<>(),documents=new ArrayList<>();
    final List<String> names=new ArrayList<>();

    private static byte[] unpack(ByteBuffer b,int len,int max)throws IOException{
        need(len>0&&len<=max,"Превышен размер распакованных данных PDB");
        Inflater decoder=new Inflater(true);
        try{
            decoder.setInput(b.array(),b.arrayOffset()+b.position(),b.remaining());
            byte[] out=new byte[len];int n=0;
            while(n<len){
                check();
                int got=decoder.inflate(out,n,Math.min(65536,len-n));
                need(got>0,"Неполный поток PDB");n+=got;
            }
            need(decoder.inflate(new byte[1])==0&&decoder.finished(),"Размер PDB не совпадает");
            return out;
        }catch(DataFormatException e){throw new IOException("Повреждено сжатие PDB",e);}
        finally{decoder.end();}
    }
    static byte[] insideDll(byte[] file)throws IOException{
        if(file.length<64||file[0]!='M'||file[1]!='Z')return null;
        ByteBuffer pe=ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        int p=pe.getInt(60);range(p,26,file.length);
        if(pe.getInt(p)!=0x4550)return null;
        int n=pe.getShort(p+6)&65535,sections=p+24+(pe.getShort(p+20)&65535);
        int debug=p+24+(pe.getShort(p+24)==523?112:96)+6*8;
        if(n>96||debug+8>sections||sections+40*n>file.length)return null;
        int rva=pe.getInt(debug),length=pe.getInt(debug+4);
        if(rva<=0||length<=0||length>28*256)return null;
        for(int i=0;i<n;i++){
            int s=sections+40*i;
            long delta=(long)rva-pe.getInt(s+12);
            if(delta<0||delta+length>pe.getInt(s+16))continue;
            long start=delta+pe.getInt(s+20);range(start,length,file.length);
            for(int j=(int)start;j+28<=start+length;j+=28){
                if(pe.getInt(j+12)!=17)continue;
                int pos=pe.getInt(j+24),size=pe.getInt(j+16);
                range(pos,size,file.length);
                need(size>=8&&pe.getInt(pos)==0x4244504d,"Неверный формат вложенного PDB");
                return unpack(ByteBuffer.wrap(file,pos+8,size-8),pe.getInt(pos+4),16*MB);
            }
        }
        return null;
    }
    PortableSources(byte[] pdb)throws IOException{
        data=ByteBuffer.wrap(pdb).order(ByteOrder.LITTLE_ENDIAN);
        try{parse();}
        catch(IndexOutOfBoundsException|IllegalArgumentException|BufferUnderflowException ex){
            throw new IOException("Повреждён Portable PDB",ex);
        }
    }
    private int get(int at,int size){return size==2?data.getShort(at)&65535:data.getInt(at);}
    private int index(int table){return rows[table]<65536?2:4;}
    private ByteBuffer blob(int idx)throws IOException{
        range(idx,1,blobsEnd-blobs);
        ByteBuffer b=ByteBuffer.wrap(data.array(),blobs+idx,blobsEnd-blobs-idx).slice().order(ByteOrder.LITTLE_ENDIAN);
        int length=Managed.compressed(b);range(b.position(),length,b.limit());b.limit(b.position()+length);return b;
    }
    private String guid(int idx)throws IOException{
        long off=(idx-1L)*16;range(off,16,guidsEnd-guids);
        int p=guids+(int)off;
        long high=((long)data.getInt(p)<<32)|((long)get(p+4,2)<<16)|get(p+6,2);
        return new UUID(high,Long.reverseBytes(data.getLong(p+8))).toString();
    }
    String sourcePath(int i)throws IOException{return path(documents.get(i));}
    private String name(int doc)throws IOException{return baseName(path(doc));}
    private String path(int doc)throws IOException{
        ByteBuffer path=blob(get(doc,blobSize));path.get();
        StringBuilder s=new StringBuilder();int parts=0;
        while(path.hasRemaining()){
            need(++parts<=256,"Длинный путь PDB");
            int idx=Managed.compressed(path);
            if(idx==0)continue;
            ByteBuffer text=blob(idx);
            need(text.remaining()<=1024&&s.length()+text.remaining()<=4096,"Длинное имя PDB");
            if(s.length()>0)s.append('/');
            s.append(StandardCharsets.UTF_8.decode(text));
        }
        return s.toString().replace('\\','/');
    }
    private void parse()throws IOException{
        need(data.getInt(0)==0x424a5342,"Нужен Portable PDB");
        int version=data.getInt(12);range(16,version,data.limit());
        int p=16+((version+3)&~3),count=get(p+2,2);p+=4;
        int t=0,end=0,external=0,limit=0;
        need(count<=32,"Много потоков PDB");
        for(int i=0;i<count;i++){
            int a=data.getInt(p),n=data.getInt(p+4);range(a,n,data.limit());p+=8;
            int start=p;while(data.get(p)!=0)need(++p-start<=32,"Неверное имя потока");
            String key=new String(data.array(),start,p-start,StandardCharsets.US_ASCII);p=(p+4)&~3;
            switch(key){
                case "#Pdb":external=a;limit=a+n;break;
                case "#~":t=a;end=a+n;break;
                case "#Blob":blobs=a;blobsEnd=a+n;break;
                case "#GUID":guids=a;guidsEnd=a+n;break;
            }
        }
        need(t>0&&external>0&&guids>0&&blobs>0,"Не найдены таблицы Portable PDB");
        readRows(external+24,limit,0,48);
        p=readRows(t+8,end,48,56);
        int flags=data.get(t+6),str=(flags&1)==0?2:4;
        guidSize=(flags&2)==0?2:4;blobSize=(flags&4)==0?2:4;
        int parent=2;
        for(int table:new int[]{6,4,1,2,8,9,10,0,14,23,20,17,26,27,32,35,38,39,40,42,44,43,48,50,51,52,53})
            if(rows[table]>=2048)parent=4;
        docs=p;docWidth=2*(blobSize+guidSize);
        int[] widths={docWidth,index(48)+blobSize,index(6)+index(53)+index(51)+index(52)+8,
            4+str,str+blobSize,index(53)+blobSize,2*index(6),parent+guidSize+blobSize};
        for(int i=0;i<8;i++){
            int n=rows[48+i]*widths[i];range(p,n,end);
            if(i==7)break;
            p+=n;
        }
        Map<Integer,Integer> embedded=new HashMap<>();
        for(int i=0;i<rows[55];i++,p+=widths[7]){
            check();int key=get(p,parent),number=key>>>5;
            if((key&31)!=22||!EMBEDDED.equals(guid(get(p+parent,guidSize))))continue;
            need(number>0&&number<=rows[48],"Неизвестный документ PDB");
            need(embedded.put(number,get(p+parent+guidSize,blobSize))==null,"Повторное вложение PDB");
        }
        need(rows[48]<=64000,"Слишком много документов PDB");
        for(int number=1;number<=rows[48];number++){
            check();
            int doc=docs+(number-1)*docWidth;
            String name=name(doc);
            if(!name.toLowerCase(Locale.ROOT).endsWith(".cs"))continue;
            need(names.size()<16000,"Слишком много документов");
            names.add(name);documents.add(doc);values.add(embedded.getOrDefault(number,0));
        }
    }
    private int readRows(int maskAt,int limit,int first,int last)throws IOException{
        long mask=data.getLong(maskAt);
        int p=maskAt+(first==0?8:16);
        for(int i=0;i<64;i++)if(((mask>>>i)&1)!=0){
            need(i>=first&&i<last&&p+4<=limit,"Неизвестная таблица PDB");
            rows[i]=data.getInt(p);p+=4;
            need(rows[i]>=0&&rows[i]<=1000000,"Много записей PDB");
        }
        return p;
    }
    boolean embedded(int i){return values.get(i)!=0;}
    byte[] extract(int i)throws IOException{
        need(embedded(i),"В PDB есть только ссылка и контрольная сумма");
        ByteBuffer src=blob(values.get(i));
        need(src.remaining()>=4,"Нет данных .cs");
        int length=src.getInt();byte[] bytes;
        if(length==0){
            need(src.remaining()>0&&src.remaining()<=4*MB,"Большой исходник");
            bytes=new byte[src.remaining()];src.get(bytes);
        }else bytes=unpack(src,length,4*MB);
        return reference(i).verify(bytes);
    }
    static final class Reference {
        final String name,digest;
        final byte[] expected;
        Reference(String name,String digest,byte[] expected){
            this.name=name;this.digest=digest;this.expected=expected;
        }
        String hex(){
            StringBuilder hex=new StringBuilder();
            for(byte b:expected)hex.append(Integer.toHexString(256+(b&255)).substring(1));
            return hex.toString();
        }
        boolean matches(byte[] data)throws IOException{
            try{return MessageDigest.isEqual(expected,MessageDigest.getInstance(digest).digest(data));}
            catch(NoSuchAlgorithmException e){throw new IOException(e);}
        }
        byte[] verify(byte[] data)throws IOException{
            need(matches(data),"Контрольная сумма .cs не совпала с PDB. Выберите соответствующую ревизию файла.");
            return data;
        }
    }
    Reference reference(int i)throws IOException{
        int p=documents.get(i)+blobSize;
        String alg=guid(get(p,guidSize));
        String digest="8829d00f-11b8-4213-878b-770e8597ac16".equals(alg)?"SHA-256":
            "ff1816ec-aa5e-4d10-87f7-6f4963833460".equals(alg)?"SHA-1":null;
        need(digest!=null,"Контрольная сумма документа неизвестна или отсутствует");
        ByteBuffer blob=blob(get(p+guidSize,blobSize));
        need(blob.remaining()==(digest.equals("SHA-256")?32:20),"Неверная длина хеша документа");
        byte[] expected=new byte[blob.remaining()];blob.get(expected);
        return new Reference(names.get(i),digest,expected);
    }
}
