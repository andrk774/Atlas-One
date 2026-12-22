package ru.atlas;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Pages use offsets in the original file. An insertion never shifts subsequent page keys. */
final class TextDocument implements Closeable {
    static final int PAGE = 64 * 1024;
    private static final Charset UTF = StandardCharsets.UTF_8;
    private static final String BAD = "В файле есть недопустимые символы или нулевые коды";
    static final class EncodingError extends IOException {
        EncodingError(){super("Укажите кодировку текста. В двоичном файле правка недоступна.");}
    }
    static String[] encodings(){
        List<String> names=new ArrayList<>();
        for(String name:new String[]{"UTF-8","windows-1251","KOI8-R","IBM866","UTF-16LE","UTF-16BE",
                "UTF-32LE","UTF-32BE","windows-1252","ISO-8859-1","ISO-8859-5","KOI8-U","windows-1250",
                "windows-1253","windows-1254","windows-1255","windows-1256","windows-1257","windows-1258"})
            if(Charset.isSupported(name))names.add(name);
        return names.toArray(new String[0]);
    }
    final Charset charset;
    final String encoding;
    private final int unit;
    private final boolean littleEndian;
    private static String signature(File f)throws IOException{
        try(InputStream in=new FileInputStream(f)){return signature(in);}
    }
    static String signature(InputStream in)throws IOException{
            int a=in.read(),b=in.read(),c=in.read(),d=in.read();
            if(a==0xef&&b==0xbb&&c==0xbf)return "UTF-8";
            if(a==255&&b==254&&c==0&&d==0)return "UTF-32LE";
            if(a==0&&b==0&&c==254&&d==255)return "UTF-32BE";
            if(a==255&&b==254)return "UTF-16LE";
            if(a==254&&b==255)return "UTF-16BE";
            return null;
    }
    private static final String CONFLICT = "Файл изменился. Сохранение отменено, чтобы не затереть чужие изменения.";
    static class Conflict extends IOException {Conflict(){super(CONFLICT);}}
    private final File source, cache;
    private final long length, modified;
    private final byte[] fingerprint;
    private final int prefix;
    final long count;
    private final SortedMap<Long, Edit> changes = new TreeMap<>();
    private RandomAccessFile scratch;
    private File scratchPath;

    private static final class Edit {
        final long from, until, offset;
        final int size;
        Edit(long from, long until, long offset, int size) {
            this.from=from;this.until=until;this.offset=offset;this.size=size;
        }
    }

    static MessageDigest sha() {
        try {return MessageDigest.getInstance("SHA-256");}
        catch (NoSuchAlgorithmException e) {throw new AssertionError(e);}
    }

    // Strict incremental decoding catches invalid trailing bytes even on pages never visited.
    private byte[] inspect(File file) throws IOException {
        MessageDigest hash=sha();
        try(InputStream in=new DigestInputStream(new FileInputStream(file),hash);
            Reader reader=new InputStreamReader(in,charset.newDecoder())) {
            char[] buf=new char[16384];
            for(int n;(n=reader.read(buf))!=-1;) {
                Ops.check();
                for(int i=0;i<n;i++)if(buf[i]==0)throw new EncodingError();
            }
        }catch(CharacterCodingException e){throw new EncodingError();}
        return hash.digest();
    }

    TextDocument(File file, File cache, boolean create) throws IOException {
        this(file,cache,create,null);
    }
    TextDocument(File file,File cache,boolean create,String selected)throws IOException{
        this.cache=cache;
        source=file;
        if(Files.isSymbolicLink(file.toPath()))throw new IOException("Выберите сам файл, а не ссылку");
        if(!create&&!file.isFile())throw new IOException("Нет доступа к файлу");
        String mark=create?null:signature(file);
        encoding=selected!=null?selected:mark!=null?mark:"UTF-8";
        if(!Arrays.asList(encodings()).contains(encoding))throw new IOException("Кодировка недоступна на этом устройстве");
        if(mark!=null&&!encoding.equals(mark))throw new IOException("Файл с меткой "+mark+". Выберите автоматическое определение.");
        charset=Charset.forName(encoding);
        unit=encoding.startsWith("UTF-16")?2:encoding.startsWith("UTF-32")?4:1;
        littleEndian=encoding.endsWith("LE");
        prefix=mark==null?0:unit==1?3:unit;
        if(create){
            if(file.exists())throw new IOException("Файл уже существует");
            length=0;modified=0;fingerprint=null;
        }else{
            length=file.length();modified=file.lastModified();
            fingerprint=inspect(file);
            if((length-prefix)%unit!=0)throw new EncodingError();
            checkFile();
        }
        count=length-prefix<=0?1:1+(length-prefix-1)/PAGE;
    }
    boolean dirty(){return !changes.isEmpty();}
    int changedPages(){return changes.size();}
    long firstEdit(){return changes.firstKey();}
    private void checkFile() throws IOException {
        if(Files.isSymbolicLink(source.toPath())||
           (fingerprint==null ? source.exists() : !source.isFile()||source.length()!=length||source.lastModified()!=modified))
            throw new Conflict();
    }

    private int code(byte[] bytes,int start){
        int n=0;
        for(int j=0;j<unit;j++)n=(n<<8)|(bytes[start+(littleEndian?unit-j-1:j)]&255);
        return n;
    }
    // Keep line endings, multi-byte characters and UTF-16 surrogate pairs on one page.
    private long boundary(RandomAccessFile in,long index)throws IOException{
        if(index==0)return prefix;
        if(index==count)return length;
        long at=prefix+index*PAGE;
        byte[] look=new byte[2048];
        in.seek(at-look.length);in.readFully(look);
        for(int k=look.length-unit;k>=0;k-=unit)if(code(look,k)=='\n')return at-look.length+k+unit;
        if(!charset.equals(UTF)){
            int last=code(look,look.length-unit);
            return last=='\r'||unit==2&&last>=0xd800&&last<=0xdbff?at-unit:at;
        }
        int k=look.length;
        while((in.read()&0xc0)==0x80){
            if(--k<look.length-3)throw new IOException(BAD);
            in.seek(--at);
        }
        return look[k-1]=='\r'?at-1:at;
    }
    private byte[] originalBytes(long index,long[] range)throws IOException{
        if(index<0||index>=count)throw new IOException("Страница вне диапазона");
        checkFile();
        if(fingerprint==null)return new byte[0];
        try(RandomAccessFile in=new RandomAccessFile(source,"r")){
            long start=boundary(in,index),end=boundary(in,index+1);
            range[0]=start;range[1]=end;
            byte[] bytes=new byte[(int)(end-start)];
            in.seek(start);in.readFully(bytes);return bytes;
        }
    }
    static String decode(byte[] bytes)throws IOException{return decode(bytes,UTF);}
    private static String decode(byte[] bytes,Charset encoding)throws IOException{
        try{
            String s=encoding.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            if(s.indexOf(0)<0)return s;
        }catch(CharacterCodingException e){throw new IOException(BAD,e);}
        throw new IOException(BAD);
    }
    String original(long i)throws IOException{return decode(originalBytes(i,new long[2]),charset);}
    String read(long index)throws IOException{
        Edit edit=changes.get(index);
        if(edit==null)return original(index);
        byte[] b=new byte[edit.size];
        scratch.seek(edit.offset);scratch.readFully(b);
        return decode(b,charset);
    }
    void put(long index,String text)throws IOException{
        if(text.indexOf(0)>=0)throw new IOException(BAD);
        ByteBuffer encoded;
        try{encoded=charset.newEncoder().encode(CharBuffer.wrap(text));}
        catch(CharacterCodingException e){throw new IOException("Невозможно записать часть символов в "+encoding+". Файл не изменён.",e);}
        byte[] bytes=new byte[encoded.remaining()];encoded.get(bytes);
        long[] range=new long[2];
        if(Arrays.equals(bytes,originalBytes(index,range))){changes.remove(index);return;}
        if(scratch==null){
            scratchPath=File.createTempFile("atlas-edit-",".part",cache);
            scratch=new RandomAccessFile(scratchPath,"rw");
            // Keep only the descriptor so private drafts disappear even if Android kills the process.
            if(scratchPath.delete())scratchPath=null;
        }
        long off=scratch.length();
        scratch.seek(off);scratch.write(bytes);
        changes.put(index,new Edit(range[0],range[1],off,bytes.length));
    }
    private static void transfer(RandomAccessFile in,long size,OutputStream out,byte[] buf,MessageDigest hash)throws IOException{
        while(size>0){
            Ops.check();
            int n=(int)Math.min(buf.length,size);
            in.readFully(buf,0,n);
            if(hash!=null)hash.update(buf,0,n);
            if(out!=null){
                out.write(buf,0,n);
                Ops.Meter meter=Ops.meter.get();if(meter!=null)meter.tick(n);
            }
            size-=n;
        }
    }
    // Both unmodified and replaced ranges of the original participate in the conflict check.
    void writeTo(File tmp)throws IOException{
        checkFile();
        MessageDigest hash=sha();
        byte[] buf=new byte[PAGE];
        try(RandomAccessFile in=fingerprint==null?null:new RandomAccessFile(source,"r");
            FileOutputStream out=new FileOutputStream(tmp)){
            long cursor=0;
            for(Edit e:changes.values()){
                transfer(in,e.from-cursor,out,buf,hash);
                transfer(in,e.until-e.from,null,buf,hash);
                scratch.seek(e.offset);
                transfer(scratch,e.size,out,buf,null);
                cursor=e.until;
            }
            transfer(in,length-cursor,out,buf,hash);
            if(fingerprint!=null&&!Arrays.equals(fingerprint,hash.digest()))throw new Conflict();
            out.getFD().sync();
        }
        checkFile();
    }
    static String visible(String text){
        StringBuilder marked=new StringBuilder();
        for(int i=0;i<text.length();i++){
            char c=text.charAt(i);
            if(c==' ')marked.append('·');
            else if(c=='\t')marked.append('⇥');
            else if(c=='\r'){
                marked.append('␍');
                if(i+1==text.length()||text.charAt(i+1)!='\n')marked.append('\n');
            }else if(c=='\n')marked.append("␊\n");
            else marked.append(c);
        }
        return marked.toString();
    }
    void unchanged(File target)throws IOException{
        if(!target.isFile()||Files.isSymbolicLink(target.toPath())||target.length()!=length
                ||!Arrays.equals(fingerprint,Ops.digest(target)))throw new Conflict();
    }
    // The editor owns an immutable private source, so a conflict can be saved in full,
    // including untouched pages and the original encoding.
    void publish(File target,boolean replace)throws IOException{
        if(replace)unchanged(target);
        File tmp=File.createTempFile(".atlas-edit-",".tmp",target.getParentFile());
        try{
            writeTo(tmp);Ops.check();
            if(replace){
                unchanged(target);
                Files.move(tmp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            }else Ops.move(tmp,target);
        }finally{tmp.delete();}
    }
    void save()throws IOException{
        if(!dirty()&&fingerprint!=null){checkFile();return;}
        File tmp=File.createTempFile(".atlas-edit-",".tmp",source.getParentFile());
        try{
            writeTo(tmp);
            Ops.check();checkFile();
            if(fingerprint==null)Ops.move(tmp,source);
            else Files.move(tmp.toPath(),source.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{tmp.delete();}
    }
    @Override public void close()throws IOException{
        try{if(scratch!=null)scratch.close();}
        finally{if(scratchPath!=null)scratchPath.delete();changes.clear();}
    }
}
