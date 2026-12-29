package ru.atlas.one.net;

import java.io.*;
import java.nio.*;
import java.util.*;

/** Streaming PCAP/PCAPNG reader. Never retain comments, name tables or secrets blocks. */
final class Pcap {
    static final int SHB=0x0a0d0d0a, BOM=0x1a2b3c4d, RAW=101;
    static final ByteOrder LE=ByteOrder.LITTLE_ENDIAN,BE=ByteOrder.BIG_ENDIAN;
    static ByteBuffer buffer(int n){return ByteBuffer.allocate(n).order(LE);}
    static void write(OutputStream out,List<Trace.Entry> records,boolean ng)throws IOException{
        if(records.isEmpty())throw new IOException("Нет пакетов для экспорта");
        if(ng){
            out.write(buffer(28).putInt(SHB).putInt(28).putInt(BOM).putShort((short)1).putShort((short)0).putLong(-1).putInt(28).array());
            out.write(buffer(20).putInt(1).putInt(20).putShort((short)RAW).putShort((short)0).putInt(65575).putInt(20).array());
        }else out.write(buffer(24).putInt(0xa1b2c3d4).putShort((short)2).putShort((short)4).putLong(0).putInt(65575).putInt(RAW).array());
        for(Trace.Entry r:records){
            int n=r.ip.length;
            if(ng){
                int size=32+align(n)+12;
                ByteBuffer b=buffer(size);
                b.putInt(6).putInt(size).putInt(0).putInt((int)(r.us>>>32)).putInt((int)r.us).putInt(n).putInt(r.original).put(r.ip);
                b.position(28+align(n));
                b.putShort((short)2).putShort((short)4).putInt(r.direction).putInt(0).putInt(size);
                out.write(b.array());
            }else{
                check(r.us/1000000<=0xffffffffL);
                out.write(buffer(16).putInt((int)(r.us/1000000)).putInt((int)(r.us%1000000)).putInt(n).putInt(r.original).array());
                out.write(r.ip);
            }
        }
        out.flush();
    }
    private final DataInputStream in;
    private int remaining=32*1024*1024,blocks;
    private final Trace result=new Trace("Файл",false,"Импорт");
    private Pcap(InputStream in){this.in=new DataInputStream(new BufferedInputStream(in));}
    static Trace read(InputStream in)throws IOException{
        Pcap r=new Pcap(in);
        int magic=r.in.readInt();
        if(magic==SHB)r.ng();else r.classic(magic);
        if(r.result.total==0)throw new IOException("Нет поддерживаемых IP-пакетов");
        return r.result;
    }
    private static void check(boolean ok)throws IOException{if(!ok)throw new IOException("Повреждённый или неподдерживаемый файл");}
    private static int align(int n){return (n+3)&~3;}
    private ByteBuffer take(int n,ByteOrder endian)throws IOException{
        if(n<0||n>1048576||(remaining-=n)<0||Thread.currentThread().isInterrupted())throw new IOException("Лимит импорта 32 МиБ, блок до 1 МиБ");
        byte[] buf=new byte[n];in.readFully(buf);return ByteBuffer.wrap(buf).order(endian);
    }
    private Integer next()throws IOException{
        int first=in.read();if(first<0)return null;
        if(++blocks>100000)throw new IOException("Слишком много записей");
        remaining-=4;
        return first<<24|in.readUnsignedByte()<<16|in.readUnsignedShort();
    }
    private static int order(int n,ByteOrder bo){return bo==LE?Integer.reverseBytes(n):n;}
    private void classic(int magic)throws IOException{
        boolean nano=magic==0x4d3cb2a1||magic==0xa1b23c4d;
        check(nano||magic==0xd4c3b2a1||magic==0xa1b2c3d4);
        ByteOrder o=magic==0xd4c3b2a1||magic==0x4d3cb2a1?LE:BE;
        ByteBuffer h=take(20,o);check(h.getShort(0)==2);
        int link=h.getInt(16)&65535;
        Integer first;
        while((first=next())!=null){
            ByteBuffer b=take(12,o);
            int frac=b.getInt(),n=b.getInt(),size=b.getInt();
            check(frac>=0&&frac<(nano?1000000000:1000000)&&n>=0&&size>=n);
            long us=(order(first,o)&0xffffffffL)*1000000+frac/(nano?1000:1);
            add(take(n,o).array(),0,n,size,link,us,0);
        }
    }
    private static final class Iface {
        int link,snap;
        double scale=1;
        long offset;
    }
    private int options(ByteBuffer b,int pos,int end,Iface i)throws IOException{
        int dir=0;
        while(pos<end){
            check(pos+4<=end);
            int id=b.getShort(pos)&65535,n=b.getShort(pos+2)&65535;pos+=4;
            check(pos+align(n)<=end);
            if(id==0){check(n==0);break;}
            if(i!=null&&id==9&&n==1){
                int resolution=b.get(pos)&255;
                i.scale=1000000d/Math.pow(resolution<128?10:2,resolution&127);
            }
            if(i!=null&&id==14&&n==8)i.offset=b.getLong(pos);
            if(i==null&&id==2&&n==4)dir=b.getInt(pos)&3;
            pos+=align(n);
        }
        return dir==3?0:dir;
    }
    private void ng()throws IOException{
        List<Iface> interfaces=new ArrayList<>();
        ByteOrder o=BE;
        Integer code=SHB;
        do{
            int length=in.readInt();remaining-=4;
            if(code==SHB){
                int bom=in.readInt();remaining-=4;
                check(bom==BOM||Integer.reverseBytes(bom)==BOM);
                o=bom==BOM?BE:LE;length=order(length,o);interfaces.clear();
                check(length>=28&&length%4==0);
                ByteBuffer b=take(length-12,o);check(b.getShort(0)==1&&b.getInt(length-16)==length);
                continue;
            }
            length=order(length,o);int type=order(code,o);
            check(length>=12&&length%4==0);
            ByteBuffer b=take(length-8,o);int end=length-12;
            check(b.getInt(end)==length);
            if(type==1){
                check(end>=8&&interfaces.size()<256);
                Iface i=new Iface();i.link=b.getShort(0)&65535;i.snap=b.getInt(4);
                options(b,8,end,i);interfaces.add(i);
            }else if(type==6||type==2){
                check(end>=20);
                int id=type==6?b.getInt(0):b.getShort(0)&65535;
                check(id>=0&&id<interfaces.size());
                Iface i=interfaces.get(id);
                double stamp=(b.getInt(4)&0xffffffffL)*4294967296d+(b.getInt(8)&0xffffffffL);
                double us=stamp*i.scale+i.offset*1000000d;
                check(us>=0&&us<Long.MAX_VALUE);
                int n=b.getInt(12),size=b.getInt(16);
                check(n>=0&&n<=end-20&&size>=n);
                int dir=options(b,20+align(n),end,null);
                add(b.array(),20,n,size,i.link,Math.round(us),dir);
            }else if(type==3){
                check(end>=4&&!interfaces.isEmpty());
                Iface i=interfaces.get(0);
                int size=b.getInt(0),n=i.snap>0?Math.min(i.snap,size):size;
                check(n>=0&&n<=end-4&&align(n)==end-4);
                add(b.array(),4,n,size,i.link,0,0);
            }
        }while((code=next())!=null);
    }
    private void add(byte[] bytes,int off,int n,int size,int link,long us,int dir)throws IOException{
        int start=0;
        if(link==1||link==113||link==276){
            start=link==1?14:link==113?16:20;
            if(n<start){result.skipped();return;}
            int type=Packet.u16(bytes,off+(link==276?0:start-2));
            while((type==0x8100||type==0x88a8)&&start+4<=n){start+=4;type=Packet.u16(bytes,off+start-2);}
            if(type!=0x800&&type!=0x86dd){result.skipped();return;}
        }else if(link!=RAW&&link!=12&&link!=228&&link!=229){result.skipped();return;}
        byte[] ip=Arrays.copyOfRange(bytes,off+start,off+n);
        Packet p=Packet.parse(ip);
        if(p==null){result.skipped();return;}
        int actual=(ip[0]&0xf0)==0x40?Packet.u16(ip,2):40+Packet.u16(ip,4);
        check(size-start>=actual);
        result.add(p,ip,us,dir,actual,"");
    }
}
