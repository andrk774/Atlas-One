package ru.sstv;
import java.io.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/** Supply user-owned PCM WAV, reference image and explicit R36 or R72. */
public final class SstvCompare {
    public static void main(String[] args)throws Exception{
        if(args.length!=3)throw new IllegalArgumentException("R36|R72 input.wav reference.png");
        Robot36.Mode mode=Robot36.Mode.valueOf(args[0]);
        if(mode!=Robot36.Mode.R36&&mode!=Robot36.Mode.R72)throw new IllegalArgumentException();
        BufferedImage ref=ImageIO.read(new File(args[2]));
        if(ref==null||ref.getWidth()!=mode.w||ref.getHeight()!=mode.h)throw new IOException("Размер эталона не совпадает");
        try(InputStream input=new BufferedInputStream(new FileInputStream(args[1]))){
            Robot36 frame=Robot36.wav(input,(pixels,rows)->{},mode);
            if(frame.rows!=mode.h)throw new IOException("Неполный кадр • "+frame.rows+" / "+mode.h);
            long[] diff=new long[3];int worst=0;long worstScore=-1;
            for(int y=0;y<mode.h;y++){
                long score=0;
                for(int x=0;x<mode.w;x++){
                    int left=ref.getRGB(x,y),right=frame.pixels[y*mode.w+x];
                    for(int i=0;i<3;i++){
                        int shift=16-8*i;
                        int delta=Math.abs(((left>>shift)&255)-((right>>shift)&255));
                        score+=delta;diff[i]+=delta;
                    }
                }
                if(score>worstScore){worstScore=score;worst=y;}
            }
            System.out.println(mode+" • "+frame.rows+" строк • наибольшая ошибка в строке "+(worst+1));
            for(int i=0;i<3;i++)System.out.println("RGB".charAt(i)+" MAE "+diff[i]/(double)(mode.w*mode.h));
        }
    }
}
