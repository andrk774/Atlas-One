package ru.atlas.one.net;

import java.net.InetAddress;
import static ru.atlas.one.net.Packet.*;

/** Build IP datagrams for the local VPN interface. */
final class Frames {
    static byte[] reply(Packet p,long seq,long ack,int flags,byte[] data){
        return make(p.dst,p.src,p.dport,p.sport,p.protocol,seq,ack,flags,data);
    }
    static byte[] make(InetAddress src,InetAddress dst,int sp,int dp,int proto,long seq,long ack,int flags,byte[] data){
        boolean v4=src.getAddress().length==4;
        int ip=v4?20:40,th=proto==17?8:(flags&2)!=0?24:20;
        int length=th+data.length;
        byte[] b=new byte[ip+length];
        if(v4){
            b[0]=0x45;put(b,2,b.length);b[6]=64;b[8]=64;b[9]=(byte)proto;
        }else{
            b[0]=0x60;put(b,4,length);b[6]=(byte)proto;b[7]=64;
        }
        int base=v4?12:8;
        System.arraycopy(src.getAddress(),0,b,base,v4?4:16);
        System.arraycopy(dst.getAddress(),0,b,v4?16:24,v4?4:16);
        if(v4)put(b,10,checksum(b,0,ip,0));
        put(b,ip,sp);put(b,ip+2,dp);
        if(proto==17)put(b,ip+4,length);
        else{
            put32(b,ip+4,seq);put32(b,ip+8,ack);
            b[ip+12]=(byte)(th*4);b[ip+13]=(byte)flags;put(b,ip+14,16384);
            if(th==24){b[ip+20]=2;b[ip+21]=4;put(b,ip+22,1320);}
        }
        System.arraycopy(data,0,b,ip+th,data.length);
        int sum=checksum(b,base,b.length,proto+length);
        put(b,ip+(proto==17?6:16),proto==17&&sum==0?65535:sum);
        return b;
    }
    static int checksum(byte[] b,int from,int end,long sum){
        for(int i=from;i<end;i+=2)sum+=((b[i]&255)<<8)+(i+1<end?b[i+1]&255:0);
        while((sum>>>16)!=0)sum=(sum&65535)+(sum>>>16);
        return (int)~sum&65535;
    }
}
