package ru.paket;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.jf.baksmali.BaksmaliOptions;
import org.jf.baksmali.Adaptors.ClassDefinition;
import org.jf.baksmali.formatter.BaksmaliWriter;
import org.jf.dexlib2.dexbacked.DexBackedDexFile;
import org.jf.dexlib2.iface.ClassDef;

/** Local, read-only inspection. Never load classes, execute assets or extract ZIP paths. */
final class ApkIndex {
    final File source;
    final List<String> entries=new ArrayList<>(),dex=new ArrayList<>(),res=new ArrayList<>();
    final Map<String,Long> sizes=new HashMap<>();
    static final int TEXT=1<<20;
    static final String MORE="\n… Показано начало. Просмотр ограничен по объёму.";
    static void require(boolean ok)throws IOException{
        if(!ok)throw new IOException("Не удалось прочитать структуру файла");
    }
    static void alive()throws IOException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
    }
    ApkIndex(File source)throws IOException{
        this.source=source;
        try(ZipFile z=new ZipFile(source)){
            if(z.size()>100000)throw new IOException("Более 100 000 записей в APK");
            Enumeration<? extends ZipEntry> data=z.entries();int names=0;
            while(data.hasMoreElements()){
                alive();ZipEntry e=data.nextElement();if(e.isDirectory())continue;
                String n=e.getName();names+=n.length();
                require(names<=5000000&&n.length()<=4096&&sizes.put(n,e.getSize())==null);
                entries.add(n);
                if(n.endsWith(".dex"))dex.add(n);
                if(n.startsWith("res/")||n.startsWith("assets/")||n.equals("resources.arsc"))res.add(n);
            }
        }
        if(!sizes.containsKey("AndroidManifest.xml"))throw new IOException("В APK отсутствует AndroidManifest.xml");
        Collections.sort(entries);Collections.sort(res);Collections.sort(dex);
    }
    // Android PackageManager only accepts compiled AXML. Keep plain XML viewable.
    boolean compiledManifest()throws IOException{
        try(ZipFile z=new ZipFile(source)){
            ZipEntry entry=z.getEntry("AndroidManifest.xml");
            if(entry==null||entry.getSize()<8)return false;
            try(InputStream in=z.getInputStream(entry)){
                return in.read()==3 && in.read()==0 && in.read()==8 && in.read()==0;
            }
        }
    }
    byte[] bytes(String name,int limit)throws IOException{
        try(ZipFile z=new ZipFile(source)){
            ZipEntry e=z.getEntry(name);
            if(e==null||e.getSize()<0)throw new IOException("Нет файла "+name);
            if(e.getSize()>limit)throw new IOException("Файл больше лимита просмотра "+(limit>>20)+" МиБ");
            byte[] b=new byte[(int)e.getSize()];
            try(DataInputStream in=new DataInputStream(z.getInputStream(e))){
                for(int off=0;off<b.length;off+=65536){alive();in.readFully(b,off,Math.min(65536,b.length-off));}
                require(in.read()==-1);
            }
            CRC32 crc=new CRC32();crc.update(b);require(crc.getValue()==e.getCrc());return b;
        }
    }
    static String escape(String s){
        return s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;");
    }
    String xml(String entry)throws Exception{
        byte[] raw=bytes(entry,8<<20);
        if(raw.length>0&&raw[0]!=3){
            String text=new String(raw,StandardCharsets.UTF_8).replace("\uFEFF","").trim();
            require(text.startsWith("<"));return text.length()>TEXT?text.substring(0,TEXT)+MORE:text;
        }
        return new Binary(raw).xml();
    }
    String resources()throws IOException{return new Binary(bytes("resources.arsc",24<<20)).resources();}
    DexBackedDexFile readDex(String name)throws IOException{
        byte[] b=bytes(name,(int)Math.min(48L<<20,Runtime.getRuntime().maxMemory()/4));
        require(b.length>=112&&b[0]=='d'&&b[1]=='e'&&b[2]=='x'&&b[3]=='\n');
        ByteBuffer header=ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        require(header.getInt(32)==b.length&&header.getInt(96)>=0&&header.getInt(96)<=65536);
        try{return new DexBackedDexFile(null,b);}
        catch(RuntimeException bad){throw new IOException("Неподдерживаемый или повреждённый DEX");}
    }
    List<String> classes(String name)throws IOException{
        DexBackedDexFile data=readDex(name);
        ArrayList<String> list=new ArrayList<>();int chars=0;
        for(ClassDef cls:data.getClasses()){
            alive();String t=cls.getType();
            require(t.length()>2&&t.startsWith("L")&&t.endsWith(";")&&(chars+=t.length())<6000000);
            list.add(t.substring(1,t.length()-1).replace('/','.'));
        }
        Collections.sort(list);return list;
    }
    String smali(String name,String dotted)throws IOException{
        String descriptor="L"+dotted.replace('.','/')+";";
        for(ClassDef cls:readDex(name).getClasses()){
            alive();if(!descriptor.equals(cls.getType()))continue;
            StringBuilder out=new StringBuilder();
            class End extends IOException {}
            Writer limit=new Writer(){
                public void write(char[] c,int off,int count)throws IOException{
                    alive();if(count>TEXT-out.length())throw new End();
                    out.append(c,off,count);
                }
                public void flush(){}
                public void close(){}
            };
            BaksmaliOptions options=new BaksmaliOptions();
            options.debugInfo=false;
            try(BaksmaliWriter writer=new BaksmaliWriter(new BufferedWriter(limit))){
                new ClassDefinition(options,cls).writeTo(writer);
            }catch(End truncated){out.append(MORE);}
            return out.toString();
        }
        throw new IOException("Класс не найден в DEX");
    }

    // Android resource chunks. Offsets refer to the start of the enclosing chunk.
    static final class Binary {
        final ByteBuffer b;
        Binary(byte[] data){b=ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);}
        int u(int offset){return b.getShort(offset)&65535;}
        int i(int offset){return b.getInt(offset);}
        int octet(int offset){return b.get(offset)&255;}
        int end(int at,int stop)throws IOException{
            require(at>=0&&at<=stop-8&&u(at+2)>=8&&i(at+4)>=u(at+2)&&i(at+4)<=stop-at);
            return at+i(at+4);
        }
        final class Pool {
            final int offsets,start,count,stop;
            final boolean eight;
            Pool(int at,int bound)throws IOException{
                stop=end(at,bound);require(u(at)==1&&u(at+2)>=28);
                offsets=at+u(at+2);count=i(at+8);start=at+i(at+20);eight=(i(at+16)&256)!=0;
                require(count>=0&&count<=(stop-offsets)/4&&start>=offsets+count*4&&start<=stop);
            }
            String get(int n)throws IOException{
                if(n==-1)return "";
                require(n>=0&&n<count);
                int p=start+i(offsets+n*4);require(p>=start&&p<stop);
                int len;
                if(eight){
                    p+=(octet(p)&128)==0?1:2;
                    len=octet(p++);if(len>=128)len=((len&127)<<8)+octet(p++);
                }else{
                    len=u(p);p+=2;
                    if(len>=32768){len=((len&32767)<<16)|u(p);p+=2;}
                    require(len<=(stop-p)/2);len*=2;
                }
                require(len>=0&&len<=stop-p&&len<=TEXT);
                return new String(b.array(),p,len,eight?StandardCharsets.UTF_8:StandardCharsets.UTF_16LE);
            }
        }
        String hex(int v){return String.format(Locale.ROOT,"0x%08x",v);}
        String value(Pool pool,int type,int v)throws IOException{
            switch(type){
                case 0:return "@null";
                case 1:case 7:return "@"+hex(v);
                case 2:case 8:return "?"+hex(v);
                case 3:return pool.get(v);
                case 4:return Float.toString(Float.intBitsToFloat(v));
                case 5:case 6:
                    float val=(v&~255)*new float[]{1/256f,1/32768f,1/8388608f,1/2147483648f}[(v>>4)&3];
                    int unit=v&15;
                    if(type==6)return Float.toString(val*100)+(unit==1?"%p":"%");
                    return unit<6?val+new String[]{"px","dp","sp","pt","in","mm"}[unit]:hex(v);
                case 16:return Integer.toString(v);
                case 18:return String.valueOf(v!=0);
                case 28:case 29:case 30:case 31:return "#"+hex(v).substring(2);
                default:return hex(v);
            }
        }
        void indent(StringBuilder out,int depth){
            for(int k=0;k<Math.min(18,depth);k++)out.append("  ");
        }
        String xml()throws IOException{
            int stop=end(0,b.limit());require(u(0)==3);
            Pool pool=null;StringBuilder out=new StringBuilder();int depth=0;
            Map<Integer,String> prefixes=new HashMap<>();List<String> declarations=new ArrayList<>();
            for(int at=u(2),next;at<stop;at=next){
                alive();next=end(at,stop);int kind=u(at),p=at+u(at+2);
                if(out.length()>TEXT)return out.append(MORE).toString();
                if(kind==1){pool=new Pool(at,stop);continue;}
                if(kind<256||kind>260)continue;
                require(pool!=null&&next-p>=8);
                if(kind==256){
                    String pre=pool.get(i(p)),uri=pool.get(i(p+4));
                    prefixes.put(i(p+4),pre.isEmpty()?"":pre+":");
                    declarations.add(" xmlns"+(pre.isEmpty()?"":":"+pre)+"=\""+escape(uri)+"\"");
                    require(declarations.size()<256);continue;
                }
                if(kind==257){prefixes.remove(i(p+4));continue;}
                if(kind==260){out.append(escape(pool.get(i(p)))).append('\n');continue;}
                String tag=prefixes.getOrDefault(i(p),"")+pool.get(i(p+4));
                if(kind==259){
                    require(depth>0);indent(out,--depth);out.append("</").append(tag).append(">\n");continue;
                }
                require(next-p>=20);indent(out,depth++);out.append('<').append(tag);
                for(String ns:declarations)out.append(ns);
                declarations.clear();
                int first=p+u(p+8),step=u(p+10),count=u(p+12);
                require(step>=20&&first>=p+20&&first<=next&&count<=(next-first)/step);
                for(int j=0;j<count;j++){
                    int a=first+step*j;
                    String v=i(a+8)!=-1?pool.get(i(a+8)):value(pool,octet(a+15),i(a+16));
                    out.append(' ').append(prefixes.getOrDefault(i(a),"")).append(pool.get(i(a+4))).append("=\"").append(escape(v)).append('"');
                    if(out.length()>TEXT)return out.append(MORE).toString();
                }
                out.append(">\n");
            }
            require(depth==0&&out.length()>0);return out.toString();
        }
        String resources()throws IOException{return resources(null);}
        String resources(ResourceStrings editor)throws IOException{
            int stop=end(0,b.limit());require(u(0)==2);
            Pool strings=null;StringBuilder out=new StringBuilder();
            for(int pkg=u(2),next;pkg<stop;pkg=next){
                next=end(pkg,stop);
                if(u(pkg)==1){
                    strings=new Pool(pkg,stop);
                    if(editor!=null)editor.pool(pkg,strings);
                    continue;
                }
                if(u(pkg)!=512)continue;
                require(strings!=null&&u(pkg+2)>=284);
                Pool types=new Pool(pkg+i(pkg+268),next),keys=new Pool(pkg+i(pkg+276),next);
                int prefix=i(pkg+8)<<24,typeOffset=u(pkg+2)>=288?i(pkg+284):0;
                for(int chunk=pkg+u(pkg+2),last;chunk<next;chunk=last){
                    alive();last=end(chunk,next);if(u(chunk)!=513)continue;
                    require(u(chunk+2)>=20);
                    int type=octet(chunk+8),flags=octet(chunk+9),count=i(chunk+12),data=chunk+i(chunk+16),index=chunk+u(chunk+2);
                    int step=(flags&2)!=0?2:4;
                    require((flags&3)!=3&&count>=0&&count<=65536&&data>=index&&data<=last&&count<=(data-index)/step);
                    String group=types.get(type-1);
                    for(int k=0;k<count;k++){
                        int slot=index+k*step,id=k,off;
                        if((flags&1)!=0){id=u(slot);off=u(slot+2)*4;}
                        else if(step==2){off=u(slot);if(off==65535)continue;off*=4;}
                        else{off=i(slot);if(off==-1)continue;}
                        require(off>=0&&off<=last-data-8);
                        int e=data+off,attr=u(e+2);
                        boolean compact=(attr&8)!=0;
                        String key=keys.get(compact?u(e):i(e+4));
                        if(editor!=null){
                            if("string".equals(group)&&(attr&1)==0){
                                if(!compact)require(u(e)>=8&&e+u(e)<=last-8);
                                int kind=compact?attr>>8:octet(e+u(e)+3);
                                int address=compact?e+4:e+u(e)+4;
                                if(kind==3)editor.add(key,chunk,address,i(address),prefix|((type+typeOffset)<<16)|id);
                            }
                            continue;
                        }
                        out.append(hex(prefix|((type+typeOffset)<<16)|id)).append("  ").append(group).append('/').append(key);
                        if(compact)out.append(" = ").append(value(strings,attr>>8,i(e+4)));
                        else if((attr&1)==0){
                            int pos=e+u(e);require(u(e)>=8&&pos<=last-8);
                            out.append(" = ").append(value(strings,octet(pos+3),i(pos+4)));
                        }else out.append("  [составное значение]");
                        out.append('\n');if(out.length()>TEXT)return out.append(MORE).toString();
                    }
                }
            }
            return out.toString();
        }
    }
}
