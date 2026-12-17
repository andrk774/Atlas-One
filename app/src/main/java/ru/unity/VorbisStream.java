package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

/** Rebuild Ogg pages from the length-prefixed Vorbis packets of one FSB5 subsound. */
final class VorbisStream {
    private final OutputStream out;
    private int sequence;
    private static final int[] POLY=new int[256];
    static{
        for(int i=0;i<256;i++){
            int x=i<<24;
            for(int bit=0;bit<8;bit++)x=(x<<1)^(x<0?0x04c11db7:0);
            POLY[i]=x;
        }
    }
    private VorbisStream(OutputStream out){this.out=out;}
    private static int crc(int c,byte[] data,int start,int len){
        for(int i=start;i<start+len;i++)c=(c<<8)^POLY[((c>>>24)^data[i])&255];
        return c;
    }
    private void page(byte[] data,int p,int length,long position,int flags)throws IOException{
        int segments=1+length/255;
        need(segments<=255,"Слишком длинный пакет Vorbis");
        ByteBuffer b=ByteBuffer.allocate(27+segments).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(0x5367674f).put((byte)0).put((byte)flags).putLong(position);
        b.putInt(0x41544c53).putInt(sequence++).putInt(0).put((byte)segments);
        for(int i=0;i<segments;i++)b.put((byte)Math.min(255,length-255*i));
        b.putInt(22,crc(crc(0,b.array(),0,b.capacity()),data,p,length));
        out.write(b.array());out.write(data,p,length);
    }
    static void restore(byte[] raw,UnityAudio.Bank bank,UnityAudio.Open source,OutputStream out)throws IOException{
        byte[] setup=null;int block=0;
        try(DataInputStream in=new DataInputStream(new GZIPInputStream(source.load()))){
            while(true){
                check();int first=in.read();if(first<0)break;
                int key=(first<<24)|(in.readUnsignedByte()<<16)|in.readUnsignedShort();
                block=in.readUnsignedByte();int len=in.readUnsignedShort();
                if(key==bank.crc){setup=new byte[len];in.readFully(setup);break;}
                in.readFully(new byte[len]);
            }
        }
        need(setup!=null,"Нет профиля Vorbis для этой записи FSB5");
        CRC32 hash=new CRC32();hash.update(setup);
        need((int)hash.getValue()==bank.crc,"Ошибка профиля Vorbis");
        VorbisStream stream=new VorbisStream(out);
        ByteBuffer id=ByteBuffer.allocate(30).order(ByteOrder.LITTLE_ENDIAN);
        id.put("\001vorbis".getBytes(StandardCharsets.US_ASCII)).putInt(0).put((byte)bank.channels).putInt(bank.hz);
        id.position(28);id.put((byte)block).put((byte)1);
        stream.page(id.array(),0,30,0,2);
        byte[] comment="\003vorbis\000\000\000\000\000\000\000\000\001".getBytes(StandardCharsets.US_ASCII);
        stream.page(comment,0,comment.length,0,0);
        stream.page(setup,0,setup.length,0,0);
        int prev=0,end=bank.start+bank.size,pos=bank.start,count=0;
        long samples=0;
        while(pos+2<=end){
            check();
            int length=u16(raw,pos);pos+=2;
            need(length>0&&length!=65535&&++count<=250000,"Ошибка длины пакета Vorbis");
            range(pos,length,end);
            need((raw[pos]&1)==0,"Неверный пакет данных Vorbis");
            // libvorbis uses a short mode and, for variable block sizes, a long mode.
            int cur=1<<((raw[pos]&2)==0?(block&15):(block>>>4));
            if(prev>0)samples+=(prev+cur)/4;
            prev=cur;
            int next=pos+length;
            boolean last=next+2>end||u16(raw,next)==0||u16(raw,next)==65535;
            stream.page(raw,pos,length,last?bank.frames:Math.min(samples,bank.frames),last?4:0);
            if(last)return;
            pos=next;
        }
        throw new IOException("В FSB5 нет пакетов Vorbis");
    }
    private static int u16(byte[] b,int p){return (b[p]&255)|((b[p+1]&255)<<8);}
}
