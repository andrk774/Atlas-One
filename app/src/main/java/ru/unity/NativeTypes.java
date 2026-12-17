package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;
import static ru.unity.UnityFile.*;

/** Read type descriptors from an unstripped Unity development build. Only the
 * named registration and its data are interpreted. Never load the input ELF. */
final class NativeTypes {
    private final ByteBuffer b;
    private final int word,sh,ns,ss,machine;
    private final List<long[]> loads=new ArrayList<>();
    private final int table,count;
    private long[] relocations;
    private int used;
    private final Il2CppIndex metadata;
    private final Map<Integer,String> cache=new HashMap<>();

    private int u16(int at){return b.getShort(at)&65535;}
    private int u8(int at){return b.get(at)&255;}
    private long wide(int at){return word==8?b.getLong(at):b.getInt(at)&0xffffffffL;}
    private int offset(long p,long length)throws IOException{
        range(p,length,b.capacity());return (int)p;
    }
    private int data(long addr,long length)throws IOException{
        if(addr>0)for(long[] a:loads){
            long delta=addr-a[0];
            if(delta>=0&&delta<=a[2]&&length<=a[2]-delta)return offset(a[1]+delta,length);
        }
        throw new IOException("Нет данных типа в ELF");
    }
    private int section(int i)throws IOException{
        range(i,1,ns);return sh+i*ss;
    }
    private int length(int s)throws IOException{
        return offset(wide(s+8+3*word),0);
    }
    private int start(int s)throws IOException{
        return offset(wide(s+8+2*word),length(s));
    }
    // Only complete, named ARM64 leaf functions from development builds.
    // Only integer expressions are reported. Unrecognized shapes and overloads are skipped.
    private static final class Leaf {
        final long addr;
        final int size;
        Leaf(long a,int n){addr=a;size=n;}
    }
    private final Map<String,Leaf> leaves=new HashMap<>();
    private void store(String id,Leaf fn){
        Leaf old=leaves.get(id);
        if(old!=null&&(old.addr!=fn.addr||old.size!=fn.size))fn=new Leaf(-1,0);
        leaves.put(id,fn);
    }
    private boolean excessive;
    private void function(int p,int base,int limit,int k)throws IOException{
        if(excessive||machine!=183||k<=0||k>=limit||((b.get(p+4)&15)!=2))return;
        if(word!=8)return;
        int section=u16(p+6);
        if(section<=0||section>=ns||(wide(section(section)+8)&4)==0)return;
        int len=0;
        while(len<196&&k+len<limit&&b.get(base+k+len)!=0)len++;
        if(len<45||len>=196||k+len>=limit)return;
        int cut=len-42;
        if(b.get(base+k+cut)!='_'||b.get(base+k+cut+1)!='m')return;
        for(int i=cut+2;i<len;i++)if(Character.digit((char)u8(base+k+i),16)<0)return;
        if(leaves.size()>=32000){leaves.clear();excessive=true;return;}
        byte[] name=new byte[len];
        for(int i=0;i<len;i++)name[i]=b.get(base+k+i);
        String id=new String(name,java.nio.charset.StandardCharsets.US_ASCII);
        long addr=wide(p+8),size=wide(p+16);
        int sec=section(section);
        long offset=addr-wide(sec+16);
        Leaf fn=addr>0&&addr%4==0&&size>0&&size<=128&&size%4==0&&offset>=0&&offset<=length(sec)-size
            ?new Leaf(addr,(int)size):new Leaf(-1,0);
        store(id,fn);store(id.substring(0,cut),fn);
    }
    boolean hasLeaves(){return !leaves.isEmpty();}
    private final Map<Long,ArmFlow.Target> targets=new HashMap<>();
    void beginAssembly(){targets.clear();}
    void remember(String id,String method,int n){
        Leaf fn=leaves.get(id);
        if(fn!=null&&fn.addr>0){
            ArmFlow.Target t=targets.containsKey(fn.addr)?new ArmFlow.Target("",-1):new ArmFlow.Target(method,n);
            targets.put(fn.addr,t);
        }
    }
    String call(String id,String[] args,int[] code){return ArmFlow.call(code,leaves.get(id).addr,args,targets);}
    int[] instructions(String id)throws IOException{
        Leaf fn=leaves.get(id);
        if(fn==null||fn.addr<=0)return null;
        int p=data(fn.addr,fn.size);
        int[] code=new int[fn.size/4];
        for(int i=0;i<code.length;i++)code[i]=b.getInt(p+4*i);
        return code;
    }
    private long symbol()throws IOException{
        byte[] wanted="g_MetadataRegistration".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        long found=0;int remaining=3000000;
        for(int i=0;i<ns;i++){
            int s=section(i),type=b.getInt(s+4);
            if(type!=2&&type!=11)continue;
            int str=section(b.getInt(s+8+4*word)),base=start(str),limit=length(str);
            int n=length(s),at=start(s),size=word==8?24:16;
            need(n%size==0&&(remaining-=n/size)>=0,"Размер таблицы символов ELF");
            outer:for(int p=at;p<at+n;p+=size){
                if((p&8191)==0)check();
                int k=b.getInt(p);
                function(p,base,limit,k);
                if(k<0||k>=limit-wanted.length||b.get(base+k+wanted.length)!=0)continue;
                for(int j=0;j<wanted.length;j++)if(b.get(base+k+j)!=wanted[j])continue outer;
                long addr=wide(p+word);
                if(addr==0)continue;
                need(found==0||found==addr,"Неоднозначная регистрация типов");
                found=addr;
            }
        }
        need(found!=0,"Нет символа g_MetadataRegistration. Выберите отладочную библиотеку или DLL.");
        return found;
    }
    // REL entries hold the addend in the file. ELF64 RELA stores it separately.
    private void prepareAddends()throws IOException{
        if(word!=8)return;
        int relative=machine==183?1027:8;
        int total=0;
        for(int i=0;i<ns;i++){
            int s=section(i);
            if(b.getInt(s+4)==4&&(wide(s+8)&2)!=0){
                int n=length(s);need(n%24==0&&(total+=n/24)<=2000000,"Слишком много записей RELA");
            }
        }
        relocations=new long[total];
        for(int i=0;i<ns;i++){
            int s=section(i);
            if(b.getInt(s+4)!=4||(wide(s+8)&2)==0)continue;
            int at=start(s),end=at+length(s);
            for(int p=at;p<end;p+=24){
                if((p&8191)==0)check();
                long addr=wide(p);
                if(wide(p+8)==relative&&addr>0&&addr<Integer.MAX_VALUE)
                    relocations[used++]=(addr<<32)|p;
            }
        }
        Arrays.sort(relocations,0,used);
    }
    private long ptr(int pos)throws IOException{
        if(used>0)for(long[] a:loads){
            long delta=pos-a[1];
            if(delta<0||delta>=a[2])continue;
            long va=delta+a[0];
            int i=Arrays.binarySearch(relocations,0,used,va<<32);
            if(i<0)i=-i-1;
            if(i<used&&(relocations[i]>>>32)==va)return wide((int)relocations[i]+16);
            break;
        }
        return wide(pos);
    }
    NativeTypes(File file,Il2CppIndex owner,int typeCount)throws IOException{
        metadata=owner;
        try(FileInputStream in=new FileInputStream(file)){
            FileChannel channel=in.getChannel();
            long n=channel.size();
            need(n>=64&&n<=512L*MB,"Размер библиотеки IL2CPP вне диапазона");
            b=channel.map(FileChannel.MapMode.READ_ONLY,0,n).order(ByteOrder.LITTLE_ENDIAN);
        }
        need(b.getInt(0)==0x464c457f&&u8(5)==1&&u16(16)==3,"Требуется ELF Android");
        word=u8(4)==2?8:4;machine=u16(18);
        need(word==8?(machine==183||machine==62):(u8(4)==1&&(machine==40||machine==3)),"Архитектура ELF");
        int flags=24+word*3;
        int ps=u16(flags+6),np=u16(flags+8);
        ss=u16(flags+10);ns=u16(flags+12);
        need(np>0&&np<=128&&ns>0&&ns<=4096&&ps==(word==8?56:32)&&ss==(word==8?64:40),"Разметка ELF");
        int ph=offset(wide(24+word),np*ps);sh=offset(wide(24+2*word),ns*ss);
        for(int i=0;i<np;i++){
            int p=ph+i*ps;
            if(b.getInt(p)!=1)continue;
            long start=wide(p+word),base=wide(p+2*word),size=wide(p+4*word);
            offset(start,size);need(base>=0&&base<=0xffffffffL,"Адрес секции ELF");
            loads.add(new long[]{base,start,size});
        }
        int r=data(symbol(),14*word);
        need(b.getInt(r+12*word)==typeCount,"Число типов ELF и метаданных различается");
        count=b.getInt(r+6*word);
        need(count>0&&count<=4000000,"Размер таблицы типов ELF");
        prepareAddends();
        table=data(ptr(r+7*word),(long)word*count);
    }
    String get(int key)throws IOException{
        if(key<0||key>=count)return null;
        if(cache.containsKey(key))return cache.get(key);
        String name=null;
        try{name=describe(ptr(table+key*word),0,new int[]{100});}
        catch(InterruptedIOException e){throw e;}
        catch(IOException ignored){}
        if(cache.size()<32000)cache.put(key,name);
        return name;
    }
    private static final String[] BUILTIN={"","Void","Boolean","Char","SByte","Byte","Int16","UInt16","Int32","UInt32","Int64","UInt64","Single","Double","String"};
    private String describe(long address,int depth,int[] budget)throws IOException{
        need(depth<16&&--budget[0]>=0,"Сложный тип IL2CPP");
        int p=data(address,word+4),bits=b.getInt(p+word),kind=(bits>>>16)&255;
        String text;
        if(kind>0&&kind<BUILTIN.length)text="System."+BUILTIN[kind];
        else switch(kind){
            case 0x11:case 0x12:text=metadata.definition(b.getInt(p));break;
            case 0x13:case 0x1e:text=metadata.genericName(b.getInt(p));break;
            case 0x16:text="System.TypedReference";break;
            case 0x18:text="System.IntPtr";break;
            case 0x19:text="System.UIntPtr";break;
            case 0x1c:text="System.Object";break;
            case 0xf:case 0x10:case 0x1d:
                text=describe(ptr(p),depth+1,budget)+(kind==15?"*":kind==16?"&":"[]");break;
            case 0x14:{
                int a=data(ptr(p),word+1),rank=u8(a+word);
                need(rank>0&&rank<=32,"Размерность массива");
                text=describe(ptr(a),depth+1,budget)+"["+new String(new char[rank-1]).replace((char)0,(char)44)+"]";
                break;
            }
            case 0x15:{
                int g=data(ptr(p),word*2);
                String base=describe(ptr(g),depth+1,budget).replaceFirst("`[0-9]+$","");
                int inst=data(ptr(g+word),2*word),argc=b.getInt(inst);
                need(argc>0&&argc<=64,"Число аргументов типа");
                int args=data(ptr(inst+word),argc*word);
                StringBuilder out=new StringBuilder(base).append('<');
                for(int i=0;i<argc;i++){
                    if(i>0)out.append(", ");
                    out.append(describe(ptr(args+i*word),depth+1,budget));
                    need(out.length()<4096,"Длинный тип");
                }
                text=out.append('>').toString();break;
            }
            default:throw new IOException("Неизвестный дескриптор IL2CPP");
        }
        return (bits&0x20000000)!=0&&!text.endsWith("&")?text+"&":text;
    }
}
