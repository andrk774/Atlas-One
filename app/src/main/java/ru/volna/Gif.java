package ru.volna;

import java.io.*;

// Fixed 3:3:2 palette. Reset the LZW table before 9-bit codes overflow.
final class Gif {
    private final OutputStream out;
    private final int size;
    private final byte[] block=new byte[255];
    private int used;
    private void flushBlock()throws IOException{
        if(used==0)return;
        out.write(used);out.write(block,0,used);used=0;
    }
    private void emit(int value)throws IOException{
        block[used++]=(byte)value;if(used==block.length)flushBlock();
    }
    private void word(int n)throws IOException{out.write(n);out.write(n>>8);}
    Gif(OutputStream out,int w,int h)throws IOException{
        this.out=out;size=w*h;
        out.write("GIF89a".getBytes("US-ASCII"));word(w);word(h);out.write(247);word(0);
        for(int i=0;i<256;i++){out.write((i>>5)*255/7);out.write(((i>>2)&7)*255/7);out.write((i&3)*85);}
        out.write(new byte[]{33,(byte)255,11});out.write("NETSCAPE2.0".getBytes("US-ASCII"));out.write(new byte[]{3,1,0,0,0});
    }
    void frame(int[] pixels,int w,int h)throws IOException{
        if(pixels.length!=size||w*h!=size)throw new IOException();
        out.write(new byte[]{33,(byte)249,4,4,15,0,0,0,44,0,0,0,0});word(w);word(h);out.write(0);out.write(8);
        int bits=0,n=0;
        for(int i=0;i<=size;i++){
            if(i<size&&i%240==0){bits|=256<<n;n+=9;while(n>=8){emit(bits);bits>>>=8;n-=8;}}
            int color=i==size?0:pixels[i];
            int code=i==size?257:((color>>16)&224)|((color>>11)&28)|((color>>6)&3);
            bits|=code<<n;n+=9;
            while(n>=8){emit(bits);bits>>>=8;n-=8;}
        }
        if(n>0)emit(bits);
        flushBlock();out.write(0);
    }
    void end()throws IOException{out.write(59);}
}
