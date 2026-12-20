package ru.unity;

import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import static ru.unity.UnityFile.*;

/** Unity 2018.2+ StreamedResource. No paths supplied by the asset are opened directly. */
final class UnityAudio {
    final String name,resource;
    final int channels,rate,bits,index,compression;
    final long at,length;
    final float duration;
    UnityAudio(byte[] data)throws IOException {
        In r=Scene.input(data);
        try{
            name=r.string();r.skip(4);channels=r.i();rate=r.i();bits=r.i();
            duration=r.buf.getFloat();r.skip(4);index=r.i();r.skip(4);
            resource=r.string();long location=r.l();length=r.l();compression=r.i();
            at=resource.isEmpty()?r.pos():location;
            need(at>=0&&length>0&&length<=MAX_BLOCK,"Для аудио нужен блок данных до 32 МиБ");
            need(Float.isFinite(duration)&&duration>=0&&index>=0,"Неверные данные AudioClip");
            validate(rate,channels);
        }catch(BufferUnderflowException e){throw new IOException("Повреждён заголовок AudioClip",e);}
    }
    static void validate(int hz,int n)throws IOException{
        need(hz>=1000&&hz<=384000&&n>=1&&n<=8,"Недопустимая частота или число каналов");
    }
    interface Decode { void run(String[] args)throws IOException; }
    /** NativeLoader can wrap UnsatisfiedLinkError in a plain Error. Fail just this entry. */
    static void decodeChecked(Decode decode,String[] args)throws IOException{
        try{decode.run(args);}
        catch(Error failure){
            if(!(failure instanceof LinkageError) &&
                    !(failure.getClass()==Error.class && failure.getCause() instanceof LinkageError))
                throw failure;
            throw new IOException("Недоступен аудиодекодер FFmpeg для этой системы",failure);
        }
    }
    static final int MAX_WAVE=96*MB;
    static boolean starts(byte[] b,String magic){
        if(b.length<magic.length())return false;
        for(int i=0;i<magic.length();i++)if((b[i]&255)!=magic.charAt(i))return false;
        return true;
    }
    void export(byte[] data,File file,Open setups,Decode decode)throws IOException{
        need(data.length==length,"Обрыв звукового потока");
        if(starts(data,"FSB5")){
            Bank bank=new Bank(data,index);
            if(bank.mode>=1&&bank.mode<=5){
                int width=Math.min(4,bank.mode);
                long bytes=(long)bank.frames*width*bank.channels;
                need(bytes>0&&bytes<=bank.size,"Повреждён PCM в FSB5");
                pcm(data,bank.start,(int)bytes,bank.hz,bank.channels,width*8,bank.mode==5,file);
            }else if(bank.mode==15||bank.mode==11){
                convert(data,file,bank.mode==15?"ogg":"mp3",bank,setups,decode);
            }else throw new IOException("Не поддерживается кодек FSB5 № "+bank.mode);
            return;
        }
        String format=starts(data,"OggS")?"ogg":starts(data,"RIFF")?"wav":starts(data,"fLaC")?"flac":
            starts(data,"ID3")||compression==3&&data.length>2&&(data[0]&255)==255&&(data[1]&224)==224?"mp3":null;
        if(format!=null){convert(data,file,format,null,setups,decode);return;}
        need(compression==0&&index==0&&!starts(data,"FSB"),"Неизвестный контейнер или сжатый звук");
        pcm(data,0,data.length,rate,channels,bits,false,file);
    }
    static final class Bank {
        int hz,channels,frames,start,size,mode,crc;
        Bank(byte[] data,int selected)throws IOException{
            try{
                In r=Scene.input(data);r.skip(4);int version=r.size(1),count=r.size(8192);
                int headers=r.size(MAX_BLOCK),names=r.size(MAX_BLOCK),bytes=r.size(MAX_BLOCK);mode=r.i();
                int first=version==0?64:60,base=first+headers+names;
                range(base,bytes,data.length);
                need(selected<count&&headers>=count*8,"Нет звуковой дорожки FSB5");
                r.buf.position(first);r.buf.limit(first+headers);
                int previous=-1;
                for(int i=0;i<count;i++){
                    check();long flags=r.l();
                    int pos=(int)((flags>>>7)&0x7ffffff)*32;
                    need(pos>=previous&&pos<=bytes,"Ошибка смещения FSB5");previous=pos;
                    if(i==selected+1){size=base+pos-start;break;}
                    int frequency=(int)(flags>>>1)&15,layout=(int)(flags>>>5)&3;
                    int rate=new int[]{4000,8000,11000,11025,16000,22050,24000,32000,44100,48000,96000,0,0,0,0,0}[frequency];
                    int channel=new int[]{1,2,6,8}[layout],hash=0;
                    boolean more=(flags&1)!=0;
                    int chunks=0;
                    while(more){
                        need(++chunks<1024,"Слишком много полей FSB5");
                        int info=r.i(),len=(info>>>1)&0xffffff,type=info>>>25;
                        more=(info&1)!=0;int p=r.pos();r.skip(len);
                        if(type==1&&len>=1)channel=data[p]&255;
                        if(type==2&&len>=4)rate=r.buf.getInt(p);
                        if(type==11&&len>=4)hash=r.buf.getInt(p);
                    }
                    if(i==selected){
                        hz=rate;channels=channel;frames=(int)(flags>>>34);crc=hash;
                        start=base+pos;size=bytes-pos;
                    }
                }
                validate(hz,channels);
                need(frames>0&&size>0,"Пустой звук в FSB5");
            }catch(BufferUnderflowException e){throw new IOException("Неполный заголовок FSB5",e);}
        }
    }
    interface Open {InputStream load()throws IOException;}
    private void convert(byte[] data,File target,String fmt,Bank bank,Open setups,Decode decode)throws IOException{
        File dir=target.getParentFile();
        int hz=bank==null?rate:bank.hz,ch=bank==null?channels:bank.channels;
        long expected=bank==null?0:(long)bank.frames*ch*2;
        need(expected<=MAX_WAVE,"Распакованный звук превышает 96 МиБ");
        long cap=Math.min(MAX_WAVE,dir.getUsableSpace()/3-4L*MB);
        need(cap>0&&expected<=cap,"Недостаточно места для WAV");
        File input=File.createTempFile("atlas-track-","."+fmt,dir);
        try{
            try(OutputStream out=new BufferedOutputStream(new FileOutputStream(input))){
                if(bank==null)out.write(data);
                else if(bank.mode==15)VorbisStream.restore(data,bank,setups,out);
                else out.write(data,bank.start,bank.size);
            }
            File raw=File.createTempFile("atlas-wave-",".raw",dir);
            try{
                check();
                decodeChecked(decode,new String[]{"-nostdin","-y","-v","error","-xerror","-protocol_whitelist","file","-f",fmt,
                    "-i",input.getAbsolutePath(),"-map","0:a:0","-vn","-ac",""+ch,"-ar",""+hz,
                    "-f","s16le","-fs",""+cap,raw.getAbsolutePath()});
                check();
                long n=raw.length();
                need(n>0&&n<cap&&n%(ch*2)==0,"Пустой звук или превышен допустимый объём WAV");
                if(expected>0){
                    need(n>=expected,"Декодер вернул неполную запись");
                    n=expected;
                }
                try(DataInputStream in=new DataInputStream(new FileInputStream(raw));OutputStream out=new FileOutputStream(target)){
                    header(out,(int)n,hz,ch,16);
                    byte[] buf=new byte[65536];
                    while(n>0){check();int len=(int)Math.min(n,buf.length);in.readFully(buf,0,len);out.write(buf,0,len);n-=len;}
                }
            }finally{raw.delete();}
        }finally{input.delete();}
    }
    private static void header(OutputStream out,int bytes,int hz,int ch,int depth)throws IOException{
        int stride=ch*depth/8;
        ByteBuffer h=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        h.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36+bytes+(bytes&1));
        h.put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short)1).putShort((short)ch);
        h.putInt(hz).putInt(hz*stride).putShort((short)stride).putShort((short)depth);
        h.put("data".getBytes(StandardCharsets.US_ASCII)).putInt(bytes);out.write(h.array());
    }
    private static void pcm(byte[] data,int p,int n,int hz,int ch,int depth,boolean floats,File target)throws IOException{
        need((depth==8||depth==16||depth==24||depth==32)&&n>0&&n%(ch*depth/8)==0,"Неверное число отсчётов PCM");
        range(p,n,data.length);
        try(OutputStream out=new BufferedOutputStream(new FileOutputStream(target))){
            header(out,floats?n/2:n,hz,ch,floats?16:depth);
            if(floats){
                ByteBuffer b=ByteBuffer.wrap(data,p,n).order(ByteOrder.LITTLE_ENDIAN);
                while(b.hasRemaining()){
                    if((b.remaining()&65535)==0)check();
                    float x=b.getFloat();need(Float.isFinite(x),"Недопустимый отсчёт PCM");
                    int s=Math.max(-32768,Math.min(32767,Math.round(x*32768)));
                    out.write(s);out.write(s>>8);
                }
            }else{
                for(int i=0;i<n;i+=65536){check();out.write(data,p+i,Math.min(n-i,65536));}
                if((n&1)!=0)out.write(0);
            }
        }
    }
}
