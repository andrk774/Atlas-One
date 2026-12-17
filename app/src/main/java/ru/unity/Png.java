package ru.unity;

import java.io.*;
import java.util.zip.*;
import static ru.unity.UnityFile.*;

/** Stream straight RGBA. Going through a premultiplied Bitmap would discard
 * RGB in transparent texels and round values at low alpha. */
final class Png {
    private final DataOutputStream out;
    private final CRC32 crc=new CRC32();
    private final Deflater z=new Deflater(4);
    private final byte[] compressed=new byte[32768];
    private Png(OutputStream dest){out=new DataOutputStream(dest);}
    private void chunk(String type,byte[] data,int size)throws IOException{
        byte[] tag=type.getBytes("US-ASCII");
        crc.reset();crc.update(tag);crc.update(data,0,size);
        out.writeInt(size);out.write(tag);out.write(data,0,size);out.writeInt((int)crc.getValue());
    }
    private void drain()throws IOException{
        while(!z.needsInput()||(!z.finished()&&finishing)){
            int n=z.deflate(compressed);
            if(n>0)chunk("IDAT",compressed,n);
            else if(!z.finished()&&(!z.needsInput()||finishing))throw new IOException("Ошибка сжатия PNG");
        }
    }
    private boolean finishing;
    static void write(int[] pixels,int width,int height,OutputStream dest)throws IOException{
        need(width>0&&height>0&&width<=65536&&(long)width*height==pixels.length,"Ошибка размера PNG");
        Png png=new Png(dest);
        try{png.encode(pixels,width,height);}finally{png.z.end();}
    }
    private void encode(int[] pixels,int w,int h)throws IOException{
        out.writeLong(0x89504e470d0a1a0aL);
        byte[] header=java.nio.ByteBuffer.allocate(13).putInt(w).putInt(h).put((byte)8).put((byte)6).array();
        chunk("IHDR",header,13);
        byte[] row=new byte[1+4*w];
        // Sub filter, reset previous sample at each scanline.
        row[0]=1;
        for(int y=0;y<h;y++){
            check();int last=0;
            for(int x=0,i=1;x<w;x++){
                int p=pixels[y*w+x];
                row[i++]=(byte)((p>>>16)-(last>>>16));
                row[i++]=(byte)((p>>>8)-(last>>>8));
                row[i++]=(byte)(p-last);
                row[i++]=(byte)((p>>>24)-(last>>>24));
                last=p;
            }
            z.setInput(row);drain();
        }
        z.finish();finishing=true;drain();
        chunk("IEND",row,0);
    }
}
