package ru.fraza.translate;

import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.os.*;
import com.googlecode.tesseract.android.TessBaseAPI;
import java.io.*;
import java.util.*;

final class OcrPage46 {
    static final int MAX_PAGES=12,MAX_TEXT=16000;
    final int number;
    final String kind;
    String source,target="";
    OcrPage46(int page,String kind,String text){number=page;this.kind=kind;source=text;}

    static List<Integer> parse(String input,int count)throws IOException{
        if(input.length()>256)throw new IOException("Слишком длинный список страниц");
        LinkedHashSet<Integer> pages=new LinkedHashSet<>();
        for(String group:input.trim().split(",",-1)){
            if(!group.trim().matches("[0-9]{1,6}(\\s*[-–]\\s*[0-9]{1,6})?"))
                throw new IOException("Пример выбора страниц • 1, 3–5, 8");
            String[] range=group.trim().split("\\s*[-–]\\s*");
            int a=Integer.parseInt(range[0]),b=Integer.parseInt(range[range.length-1]);
            if(a<1||a>b||b>count)throw new IOException("Выберите страницы от 1 до "+count);
            for(int n=a;n<=b;n++){
                pages.add(n);
                if(pages.size()>MAX_PAGES)throw new IOException("Не больше "+MAX_PAGES+" страниц за раз");
            }
        }
        return new ArrayList<>(pages);
    }

    // Keep a map of chunk counts so translated fragments never move to another page.
    static final class Batch {
        final ArrayList<String> rows=new ArrayList<>();
        final ArrayList<Integer> chunks=new ArrayList<>();
        private final ArrayList<OcrPage46> originals=new ArrayList<>();
        private final ArrayList<String> sources=new ArrayList<>();
        Batch(List<OcrPage46> pages)throws IOException{
            int total=0;
            for(OcrPage46 p:pages){
                String s=p.source.trim();
                if(s.isEmpty())throw new IOException("Страница "+p.number+" без текста");
                if(s.length()>MAX_TEXT-total)throw new IOException("Больше 16 000 знаков. Выберите меньше страниц или выделите фрагмент.");
                total+=s.length();
                originals.add(p);sources.add(p.source);
                int start=0,n=0;
                while(start<s.length()){
                    int end=Math.min(start+3400,s.length());
                    if(end<s.length()){
                        int split=s.lastIndexOf('\n',end-1);
                        if(split<start+1600)split=s.lastIndexOf(' ',end-1);
                        if(split>=start+1600)end=split+1;
                        else if(Character.isHighSurrogate(s.charAt(end-1)))end--;
                    }
                    String part=s.substring(start,end).trim();
                    if(!part.isEmpty()){rows.add(part);n++;}
                    start=end;
                }
                chunks.add(n);
            }
            if(rows.isEmpty())throw new IOException("Нет текста для перевода");
        }
        void apply(List<OcrPage46> pages,List<String> results)throws IOException{
            if(results==null||results.size()!=rows.size()||pages.size()!=chunks.size())throw new IOException("Неполный ответ переводчика");
            for(int i=0;i<pages.size();i++){
                if(pages.get(i)!=originals.get(i)||!sources.get(i).equals(pages.get(i).source))
                    throw new IOException("Страницы изменились. Повторите перевод.");
            }
            for(String value:results)if(value==null||value.trim().isEmpty())throw new IOException("Пустой фрагмент перевода");
            int at=0;
            for(int i=0;i<pages.size();i++){
                int end=at+chunks.get(i);
                pages.get(i).target=String.join("\n",results.subList(at,end));at=end;
            }
        }
    }
    static void copy(InputStream in,OutputStream out,int limit)throws IOException{
        byte[] buf=new byte[32768];
        int total=0,n;
        while((n=in.read(buf))!=-1){
            OcrModel46.check();
            if(n<=0||n>limit-total)throw new IOException("Превышен размер файла");
            out.write(buf,0,n);total+=n;
        }
        if(total<1)throw new IOException("Пустой файл");
    }
    static Bitmap photo(File f)throws IOException{
        int orientation=1;
        try{orientation=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}
        catch(IOException ignored){}
        BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(f.getPath(),opt);
        if(opt.outWidth<=0||opt.outHeight<=0||opt.outWidth>48000||opt.outHeight>48000)throw new IOException("Неверные размеры снимка");
        opt.inJustDecodeBounds=false;opt.inSampleSize=1;opt.inPreferredConfig=Bitmap.Config.ARGB_8888;
        while(Math.max(opt.outWidth,opt.outHeight)>opt.inSampleSize*3500||
                ((long)opt.outWidth*opt.outHeight)/(opt.inSampleSize*opt.inSampleSize)>5000000L)opt.inSampleSize*=2;
        Bitmap original=BitmapFactory.decodeFile(f.getPath(),opt);
        if(original==null)throw new IOException("Формат изображения недоступен");
        Matrix m=new Matrix();
        switch(orientation){
            case 2:m.setScale(-1,1);break;
            case 3:m.setRotate(180);break;
            case 4:m.setScale(1,-1);break;
            case 5:m.setValues(new float[]{0,1,0,1,0,0,0,0,1});break;
            case 6:m.setRotate(90);break;
            case 7:m.setValues(new float[]{0,-1,0,-1,0,0,0,0,1});break;
            case 8:m.setRotate(-90);break;
            default:return original;
        }
        Bitmap rotated=Bitmap.createBitmap(original,0,0,original.getWidth(),original.getHeight(),m,true);
        if(rotated!=original)original.recycle();
        return rotated;
    }
    static Bitmap render(PdfRenderer.Page page)throws IOException{
        int w=page.getWidth(),h=page.getHeight();
        if(w<=0||h<=0||w>100000||h>100000)throw new IOException("Размер страницы не поддерживается");
        float ratio=Math.min(1940f/w,2350f/h);
        Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)),Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.WHITE);
        page.render(b,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        return b;
    }
    static OcrPage46 extract(PdfRenderer.Page page,File root,String language)throws IOException{
        int number=page.getIndex()+1;
        String label="Распознавание изображения";
        if(Build.VERSION.SDK_INT>=35){
            String layer=null;
            try{layer=Api35.layer(page);}catch(RuntimeException|LinkageError ignored){}
            if(layer!=null){
                if(!layer.trim().isEmpty())return new OcrPage46(number,"Текстовый слой",layer.trim());
                label="Без текстового слоя · OCR";
            }
        }
        OcrModel46 model=OcrModel46.INDEX.get(language);
        if(model==null||!model.ready(root))return new OcrPage46(number,label+" · нужна модель","");
        Bitmap b=render(page);
        try{return new OcrPage46(number,label,recognize(b,new Rect(0,0,b.getWidth(),b.getHeight()),root,model));}
        finally{b.recycle();}
    }
    @android.annotation.TargetApi(35)
    private static final class Api35 {
        static String layer(PdfRenderer.Page page)throws IOException{
            StringBuilder out=new StringBuilder();
            for(android.graphics.pdf.content.PdfPageTextContent row:page.getTextContents()){
                String text=row.getText();
                if(text!=null&&!text.trim().isEmpty()){
                    if(out.length()+text.length()>65536)throw new IOException("Много текста. Откройте отдельную область.");
                    out.append(text).append('\n');
                }
            }
            return out.toString();
        }
    }
    static String recognize(Bitmap frame,Rect area,File root,OcrModel46 model)throws IOException{
        OcrModel46.check();
        if(!model.ready(root))throw new IOException("Загрузите модель для исходного языка");
        if(area.width()<8||area.height()<8||!new Rect(0,0,frame.getWidth(),frame.getHeight()).contains(area))throw new IOException("Слишком маленькая область");
        float scale=Math.min(2f,Math.min(3000f/Math.max(area.width(),area.height()),(float)Math.sqrt(4400000d/((double)area.width()*area.height()))));
        int width=Math.max(1,Math.round(area.width()*scale)),height=Math.max(1,Math.round(area.height()*scale));
        Bitmap crop=Bitmap.createBitmap(width+24,height+24,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(crop);canvas.drawColor(Color.WHITE);
        canvas.drawBitmap(frame,area,new Rect(12,12,width+12,height+12),new Paint(Paint.FILTER_BITMAP_FLAG));
        TessBaseAPI api=new TessBaseAPI();
        try{
            if(!api.init(root.getAbsolutePath()+File.separator,model.code,TessBaseAPI.OEM_LSTM_ONLY))
                throw new IOException("Не удалось открыть модель");
            boolean full=area.width()==frame.getWidth()&&area.height()==frame.getHeight();
            int mode=model.code.endsWith("_vert")?TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK_VERT_TEXT:
                full?TessBaseAPI.PageSegMode.PSM_AUTO:TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK;
            api.setPageSegMode(mode);
            api.setImage(crop);
            String text=api.getUTF8Text();
            OcrModel46.check();
            if(text==null||text.trim().isEmpty()){
                api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);text=api.getUTF8Text();
            }
            if(text!=null&&text.length()>65536)throw new IOException("Много текста. Выделите фрагмент.");
            return text==null?"":text.trim();
        }finally{api.recycle();crop.recycle();}
    }
}
