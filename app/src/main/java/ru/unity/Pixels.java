package ru.unity;

import java.io.IOException;

/** Mip level zero. Unity stores these textures bottom-up. */
final class Pixels {
    private static final int[] ASTC={4,5,6,8,10,12};
    private static final boolean NATIVE;
    static {
        boolean loaded;
        try{System.loadLibrary("unitypixels");loaded=true;}
        catch(LinkageError e){loaded=false;}
        NATIVE=loaded;
    }
    private static native boolean unpack(byte[] data,int[] result,int w,int h,int format);
    static String label(int fmt){
        if(fmt>=48&&fmt<=59){int side=ASTC[(fmt-48)%6];return "ASTC "+side+"×"+side;}
        switch(fmt){
            case 1:return "Alpha8"; case 2:return "ARGB4444"; case 3:return "RGB24";
            case 4:return "RGBA32";case 5:return "ARGB32";case 7:return "RGB565";
            case 9:return "R16";case 10:return "DXT1";case 12:return "DXT5";
            case 13:return "RGBA4444";case 14:return "BGRA32";
            case 25:return "BC7";case 26:return "BC4";case 27:return "BC5";
            case 28:return "DXT1 Crunch";case 29:return "DXT5 Crunch";case 34:return "ETC1";
            case 41:return "EAC R";case 42:return "EAC R signed";case 43:return "EAC RG";case 44:return "EAC RG signed";
            case 45:return "ETC2 RGB";case 46:return "ETC2 RGBA1";case 47:return "ETC2 RGBA8";
            case 62:return "RG16";case 63:return "R8";case 64:return "ETC Crunch";case 65:return "ETC2 Crunch";
            default:return "Формат "+fmt;
        }
    }
    private static int stride(int fmt){
        switch(fmt){
            case 1:case 63:return 1;
            case 2:case 7:case 9:case 13:case 62:return 2;
            case 3:return 3;
            case 4:case 5:case 14:return 4;
            default:return 0;
        }
    }
    static long length(UnityFile.Texture t){
        long w=t.width,h=t.height;int f=t.format;
        int stride=stride(f);if(stride>0)return w*h*stride;
        int block=4,size=16;
        if(f>=48&&f<=59)block=ASTC[(f-48)%6];
        else switch(f){
            case 10:case 26:case 34:case 41:case 42:case 45:case 46:size=8;break;
            case 12:case 25:case 27:case 43:case 44:case 47:break;
            default:return -1;
        }
        return ((w+block-1)/block)*((h+block-1)/block)*size;
    }
    static int[] decode(UnityFile.Texture t,byte[] data)throws IOException{
        int w=t.width,h=t.height,f=t.format,step=stride(f);
        UnityFile.need(w>0&&h>0&&(long)w*h<=16777216&&length(t)==data.length,"Неверный размер текстуры");
        int[] out=new int[w*h];
        if(step==0){
            UnityFile.need(NATIVE,"Кодек недоступен для этого процессора");
            UnityFile.need(unpack(data,out,w,h,f),"Не удалось декодировать "+label(f));
            return out;
        }
        for(int y=h-1,i=0;y>=0;y--){
            UnityFile.check();
            for(int x=0;x<w;x++,i+=step){
                int a=255,r=data[i]&255,g=step>=2?data[i+1]&255:0,b=step>=3?data[i+2]&255:0,q=step==4?data[i+3]&255:0;
                int u=r|(g<<8);
                switch(f){
                    case 1:a=r;r=g=b=255;break;
                    case 2:a=(u>>>12)*17;r=((u>>8)&15)*17;g=((u>>4)&15)*17;b=(u&15)*17;break;
                    case 3:case 62:case 63:break;
                    case 4:a=q;break;
                    case 5:a=r;r=g;g=b;b=q;break;
                    case 7:r=(u>>11)*255/31;g=((u>>5)&63)*255/63;b=(u&31)*255/31;break;
                    case 9:r=g;g=0;break;
                    case 13:r=(u>>>12)*17;g=((u>>8)&15)*17;b=((u>>4)&15)*17;a=(u&15)*17;break;
                    case 14:a=q;int blue=r;r=b;b=blue;break;
                    default:throw new IOException("Формат не поддерживается");
                }
                out[y*w+x]=(a<<24)|(r<<16)|(g<<8)|b;
            }
        }
        return out;
    }
}
