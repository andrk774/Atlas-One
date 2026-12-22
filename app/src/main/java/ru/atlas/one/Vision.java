package ru.atlas.one;
import android.graphics.*;
import android.net.Uri;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import org.tensorflow.lite.Interpreter;
import ru.tools.*;

final class Vision {
    final Bitmap result;
    final String description;
    Vision(Bitmap b,String t){result=b;description=t;}
    static Bitmap photo(android.content.Context h,Uri source)throws Exception{
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(InputStream in=h.getContentResolver().openInputStream(source)){BitmapFactory.decodeStream(in,null,o);}
        if(o.outWidth<1||o.outHeight<1)throw new IOException();
        o.inJustDecodeBounds=false;o.inSampleSize=1;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>1280)o.inSampleSize*=2;
        try(InputStream in=h.getContentResolver().openInputStream(source)){return BitmapFactory.decodeStream(in,null,o);}
    }
    static Vision analyze(android.content.Context h,Bitmap b,Uri uri)throws Exception{
        if(b==null&&uri!=null)b=photo(h,uri);
        if(b==null)throw new Hub.UserError("Нужен снимок камеры или изображение");
        List<String> labels=new ArrayList<>();
        try(BufferedReader lines=new BufferedReader(new InputStreamReader(h.getAssets().open("vision/labelmap.txt")))){
            String name;while((name=lines.readLine())!=null)labels.add(name);
        }
        ByteBuffer model=ByteBuffer.allocateDirect(4183312).order(ByteOrder.nativeOrder());
        try(InputStream s=h.getAssets().open("vision/detect.tflite")){
            byte[] buf=new byte[65536];int n;while((n=s.read(buf))>0)model.put(buf,0,n);
        }
        model.rewind();
        int[] pixels=new int[90000];Bitmap.createScaledBitmap(b,300,300,true).getPixels(pixels,0,300,0,0,300,300);
        ByteBuffer input=ByteBuffer.allocateDirect(270000).order(ByteOrder.nativeOrder());
        for(int v:pixels)input.put((byte)(v>>16)).put((byte)(v>>8)).put((byte)v);
        input.rewind();
        float[][][] boxes=new float[1][10][4];float[][] ids=new float[1][10],scores=new float[1][10];float[] count=new float[1];
        Map<Integer,Object> outputs=new HashMap<>();outputs.put(0,boxes);outputs.put(1,ids);outputs.put(2,scores);outputs.put(3,count);
        try(Interpreter t=new Interpreter(model,new Interpreter.Options().setNumThreads(2).setUseXNNPACK(false))){t.runForMultipleInputsOutputs(new Object[]{input},outputs);}
        Bitmap overlay=b.copy(Bitmap.Config.ARGB_8888,true);Canvas c=new Canvas(overlay);Paint pen=new Paint(1);
        pen.setColor(0xff17f8c3);pen.setStrokeWidth(Math.max(2,b.getWidth()/190));pen.setStyle(Paint.Style.STROKE);
        StringBuilder lines=new StringBuilder();
        for(int i=0;i<10&&i<count[0];i++){
            if(scores[0][i]<.5f)continue;
            float[] rect=boxes[0][i];int label=(int)ids[0][i]+1;
            if(label<1||label>=labels.size())continue;
            lines.append(labels.get(label)).append(" • ").append(Math.round(100*scores[0][i])).append("%\n");
            c.drawRect(rect[1]*b.getWidth(),rect[0]*b.getHeight(),rect[3]*b.getWidth(),rect[2]*b.getHeight(),pen);
        }
        return new Vision(overlay,lines.length()>0?lines.toString():"Нет объектов с оценкой модели от 50%");
    }
    static void show(Hub h,Vision v){
        LinearLayout l=Fields.body(h);ImageView i=new ImageView(h);i.setImageBitmap(v.result);i.setAdjustViewBounds(true);l.addView(i);
        l.addView(Fields.note(h,v.description));
        new FieldDialog(h).setTitle("На устройстве • COCO").setView(l).setPositiveButton("Закрыть",null).show();
    }
}
