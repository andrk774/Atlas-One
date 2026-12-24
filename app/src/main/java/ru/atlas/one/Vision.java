package ru.atlas.one;
import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.util.*;
import org.tensorflow.lite.Interpreter;
import ru.tools.FieldDialog;
import ru.tools.Fields;

final class Vision {
    final Bitmap source;
    final int width,height;
    final String warning;
    final List<String> labels=new ArrayList<>();
    Vision(Context context,Bitmap bitmap,int w,int h)throws IOException{
        source=bitmap;width=w;height=h;
        try(BufferedReader lines=new BufferedReader(new InputStreamReader(context.getAssets().open("vision/labelmap.txt"),"UTF-8"))){
            String name;while((name=lines.readLine())!=null)labels.add(name);
        }
        warning=quality(bitmap);
    }
    // ExifInterface describes a transform from sensor pixels to the displayed image.
    // Bitmap.createBitmap handles the offset of negative bounds after rotation.
    static Bitmap orient(Bitmap image,int orientation){
        if(orientation<2||orientation>8)return image;
        Matrix m=new Matrix();
        switch(orientation){
            case 2:m.setScale(-1,1);break;
            case 3:m.setRotate(180);break;
            case 4:m.setScale(1,-1);break;
            case 5:m.setValues(new float[]{0,1,0,1,0,0,0,0,1});break;
            case 6:m.setRotate(90);break;
            case 7:m.setValues(new float[]{0,-1,0,-1,0,0,0,0,1});break;
            case 8:m.setRotate(-90);break;
        }
        return Bitmap.createBitmap(image,0,0,image.getWidth(),image.getHeight(),m,false);
    }
    static Vision photo(Context context,Uri uri)throws IOException{
        int exif=1;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){
            if(in!=null)exif=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);
        }catch(IOException ignored){/* Some image formats have no EXIF reader. */}
        BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,options);}
        int w=options.outWidth,h=options.outHeight;
        if(w<1||h<1)throw new IOException("Не удалось прочитать размеры изображения");
        options.inJustDecodeBounds=false;options.inSampleSize=1;
        while(Math.max(w,h)/options.inSampleSize>1280)options.inSampleSize*=2;
        Bitmap raw;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){raw=BitmapFactory.decodeStream(in,null,options);}
        if(raw==null)throw new IOException("Повреждённый или неподдерживаемый снимок");
        Bitmap image=orient(raw,exif);if(raw!=image)raw.recycle();
        boolean swap=exif>=5&&exif<=8;
        return new Vision(context,image,swap?h:w,swap?w:h);
    }
    // Delay inference until the user chooses the whole frame or a region.
    static Vision analyze(Context context,Bitmap image,Uri uri)throws IOException{
        if(image!=null)return new Vision(context,image,image.getWidth(),image.getHeight());
        if(uri==null)throw new Hub.UserError("Нужен снимок камеры или изображение");
        return photo(context,uri);
    }
    static String quality(Bitmap source){
        int w=Math.min(source.getWidth(),160),h=Math.min(source.getHeight(),160);
        Bitmap scaled=Bitmap.createScaledBitmap(source,w,h,true);
        int[] grey=new int[w*h];scaled.getPixels(grey,0,w,0,0,w,h);if(scaled!=source)scaled.recycle();
        int sum=0;double energy=0;
        for(int i=0;i<grey.length;i++){
            int p=grey[i];sum+=grey[i]=(77*Color.red(p)+150*Color.green(p)+29*Color.blue(p))>>8;
        }
        if(sum<grey.length*40)return "Темно. Попробуйте добавить света или продолжите с этим фото.";
        for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
            int j=y*w+x;int d=4*grey[j]-grey[j-1]-grey[j+1]-grey[j-w]-grey[j+w];
            energy+=(double)d*d;
        }
        return w>=32&&h>=32&&energy/((w-2)*(h-2))<24?"Мало резких деталей. Проверьте фокус или продолжите с этим фото.":"";
    }
    Rect full(){return new Rect(0,0,source.getWidth(),source.getHeight());}
    static void contract(String type,int[] shape,int size,int index){
        int[][] expected={{1,300,300,3},{1,10,4},{1,10},{1,10},{1}};
        if(index<0||index>=expected.length||!Arrays.equals(shape,expected[index])||
                !(index==0?"UINT8":"FLOAT32").equals(type)||size!=new int[]{270000,160,40,40,4}[index])
            throw new IllegalArgumentException("Неподходящий тензор "+index+" • "+type+" "+Arrays.toString(shape)+" • "+size+" Б");
    }
    static void validate(Interpreter t){
        if(t.getInputTensorCount()!=1||t.getOutputTensorCount()!=4)throw new IllegalArgumentException("Ожидался один вход и четыре выхода");
        for(int i=0;i<=4;i++){
            org.tensorflow.lite.Tensor tensor=i==0?t.getInputTensor(0):t.getOutputTensor(i-1);
            contract(tensor.dataType().name(),tensor.shape(),tensor.numBytes(),i);
        }
    }
    static ByteBuffer model(Context context)throws IOException{
        ByteBuffer model=ByteBuffer.allocateDirect(4183312).order(ByteOrder.nativeOrder());
        try(InputStream s=context.getAssets().open("vision/detect.tflite")){
            byte[] buf=new byte[65536];int n;while((n=s.read(buf))>0){
                if(n>model.remaining())throw new IOException("Размер модели превышен");
                model.put(buf,0,n);
            }
            if(model.hasRemaining()||model.getInt(4)!=0x334c4654)throw new IOException("Файл модели неполный или повреждён");
        }
        model.rewind();return model;
    }
    ByteBuffer prepare(Rect region){
        Bitmap crop=Bitmap.createBitmap(source,region.left,region.top,region.width(),region.height());
        Bitmap scaled=Bitmap.createScaledBitmap(crop,300,300,true);
        int[] pixels=new int[90000];scaled.getPixels(pixels,0,300,0,0,300,300);
        if(scaled!=crop)scaled.recycle();if(crop!=source)crop.recycle();
        ByteBuffer input=ByteBuffer.allocateDirect(270000).order(ByteOrder.nativeOrder());
        for(int v:pixels)input.put((byte)(v>>16)).put((byte)(v>>8)).put((byte)v);
        input.rewind();return input;
    }
    VisionData infer(Context context,Rect region)throws Exception{
        try(Interpreter t=new Interpreter(model(context),new Interpreter.Options().setNumThreads(2).setUseXNNPACK(false))){
            validate(t);return run(t,prepare(region),region);
        }
    }
    VisionData run(Interpreter t,ByteBuffer input,Rect region){
        input.rewind();
        float[][][] boxes=new float[1][10][4];float[][] ids=new float[1][10],scores=new float[1][10];float[] count=new float[1];
        Map<Integer,Object> outputs=new HashMap<>();outputs.put(0,boxes);outputs.put(1,ids);outputs.put(2,scores);outputs.put(3,count);
        t.runForMultipleInputsOutputs(new Object[]{input},outputs);
        VisionData data=new VisionData();data.width=width;data.height=height;data.warning=warning;
        for(int i=0;i<10&&i<count[0];i++){
            int id=(int)ids[0][i]+1;
            VisionData.Hit hit=VisionData.project(id,VisionData.label(labels,id),scores[0][i],boxes[0][i],region.left,region.top,
                region.width(),region.height(),source.getWidth(),source.getHeight());
            if(hit.right>hit.left&&hit.bottom>hit.top&&Float.isFinite(hit.score))data.hits.add(hit);
        }
        return data;
    }
    @SuppressWarnings("deprecation")
    String benchmark(Context context,Rect region)throws IOException{
        StringBuilder report=new StringBuilder("Прогрев и медиана пяти запусков на одном фрагменте. NNAPI может использовать CPU.\n");
        ByteBuffer input=prepare(region),weights=model(context);
        String baseline=null;
        for(int mode:new int[]{1,2,0}){
            if(mode==2&&Runtime.getRuntime().availableProcessors()<2)continue;
            String title=mode==0?"NNAPI":"CPU • потоков "+mode;
            Interpreter.Options options=new Interpreter.Options().setUseXNNPACK(false).setNumThreads(Math.max(1,mode));
            if(mode==0)options.setUseNNAPI(true);
            weights.rewind();
            try(Interpreter t=new Interpreter(weights,options)){
                validate(t);
                run(t,input,region);
                long[] times=new long[5];VisionData last=null;
                for(int i=0;i<5;i++){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    long start=System.nanoTime();last=run(t,input,region);times[i]=System.nanoTime()-start;
                }
                Arrays.sort(times);
                String current=last.save();
                report.append(String.format(Locale.getDefault(),"\n%s • %.2f мс • объектов %d",title,times[2]/1e6,last.visible(50).size()));
                if(baseline==null)baseline=current;
                else report.append(current.equals(baseline)?" • совпадает":" • оценки или рамки различаются");
            }catch(InterruptedIOException stop){throw stop;}
            catch(Exception|LinkageError bad){report.append("\n").append(title).append(" • недоступно");}
        }
        return report.toString();
    }
    void about(Hub h){
        List<String> names=new ArrayList<>(labels);names.removeIf("???"::equals);
        h.report("SSD MobileNet v1 • COCO","Версия 1.0, квантованная модель 2018-06-29. Встроена в APK • 4 183 312 Б. Отдельной загрузки нет. Вход UINT8 RGB 300 × 300. Выходы FLOAT32, буферы ввода и вывода 270 244 Б без рабочих данных движка. Обычное распознавание работает на CPU. Не более 10 рамок. Оценка показывает уверенность модели, возможны ошибки. Маленькие объекты могут быть пропущены.\n\nКлассы • "+names.size()+"\n"+String.join(", ",names));
    }
    /** Draw annotations in the same rectangle used to draw the EXIF-corrected pixels. */
    static class Frame extends View {
        final Bitmap image;
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final RectF display=new RectF();
        final Rect region;
        int threshold=50;
        boolean boxes=true,editable;
        float anchorX,anchorY;
        VisionData data;
        Frame(Context context,Bitmap source,boolean editable){
            super(context);image=source;this.editable=editable;
            region=new Rect(0,0,image.getWidth(),image.getHeight());
            setContentDescription(editable?"Проведите по диагонали для выделения области":"Фотография с рамками");
        }
        @Override protected void onDraw(Canvas canvas){
            int w=image.getWidth(),h=image.getHeight();
            float scale=Math.min(getWidth()/(float)w,getHeight()/(float)h);
            float x=(getWidth()-w*scale)/2,y=(getHeight()-h*scale)/2;
            display.set(x,y,x+w*scale,y+h*scale);
            paint.setStyle(Paint.Style.FILL);canvas.drawBitmap(image,null,display,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(getResources().getDisplayMetrics().density*2);
            if(editable&&region.width()>0&&region.height()>0&&(region.width()!=w||region.height()!=h)){
                paint.setColor(0xffffce56);
                canvas.drawRect(x+region.left*scale,y+region.top*scale,x+region.right*scale,y+region.bottom*scale,paint);
            }
            if(boxes&&data!=null){
                paint.setColor(0xff17f8c3);
                int number=0;
                for(VisionData.Hit hit:data.hits){
                    if(hit.score<threshold/100f)continue;
                    number++;
                    if(hit.rejected)continue;
                    float left=x+hit.left*display.width(),top=y+hit.top*display.height();
                    canvas.drawRect(left,top,x+hit.right*display.width(),y+hit.bottom*display.height(),paint);
                    if(!editable){
                        float size=getResources().getDisplayMetrics().density*16;
                        float centerX=Math.min(display.right-size*.6f,left+size*.6f);
                        float centerY=Math.min(display.bottom-size*.6f,top+size*.6f);
                        paint.setStyle(Paint.Style.FILL);canvas.drawCircle(centerX,centerY,size*.6f,paint);
                        paint.setColor(0xff0a2326);paint.setTextSize(size*.78f);paint.setTextAlign(Paint.Align.CENTER);
                        canvas.drawText(Integer.toString(number),centerX,centerY+size*.29f,paint);
                        paint.setStyle(Paint.Style.STROKE);paint.setColor(0xff17f8c3);
                    }
                }
            }
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(!editable||display.isEmpty())return false;
            float x=VisionData.clamp((e.getX()-display.left)/display.width())*image.getWidth();
            float y=VisionData.clamp((e.getY()-display.top)/display.height())*image.getHeight();
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    if(!display.contains(e.getX(),e.getY()))return false;
                    getParent().requestDisallowInterceptTouchEvent(true);anchorX=x;anchorY=y;break;
                case MotionEvent.ACTION_MOVE:case MotionEvent.ACTION_UP:
                    region.set(Math.round(Math.min(anchorX,x)),Math.round(Math.min(anchorY,y)),Math.round(Math.max(anchorX,x)),Math.round(Math.max(anchorY,y)));
                    if(e.getActionMasked()==MotionEvent.ACTION_UP){
                        if(region.width()<2||region.height()<2)region.set(0,0,image.getWidth(),image.getHeight());
                        getParent().requestDisallowInterceptTouchEvent(false);performClick();
                    }
                    invalidate();break;
                case MotionEvent.ACTION_CANCEL:getParent().requestDisallowInterceptTouchEvent(false);break;
                default:break;
            }
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
    static TextView action(LinearLayout body,String label,Runnable run){
        TextView button=Fields.heading(body.getContext(),label);button.setTextColor(Fields.BLUE);
        button.setFocusable(true);button.setMinHeight((int)(48*body.getResources().getDisplayMetrics().density));
        button.setOnClickListener(v->run.run());body.addView(button,-1,-2);return button;
    }
    static void show(Hub h,Vision v){
        LinearLayout body=Fields.body(h);
        Frame frame=new Frame(h,v.source,true);
        body.addView(frame,-1,Math.round(238*h.getResources().getDisplayMetrics().density));
        if(!v.warning.isEmpty())body.addView(Fields.note(h,v.warning));
        TextView area=Fields.note(h,"Обведите область по диагонали или распознайте весь кадр.");body.addView(area);
        TextView count=Fields.heading(h,"Порог • 50 %");count.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        SeekBar threshold=new SeekBar(h);threshold.setMax(100);threshold.setProgress(50);
        threshold.setContentDescription("Порог уверенности, проценты");
        TextView text=Fields.note(h,"");text.setTextIsSelectable(true);
        Runnable refresh=()->{
            int percent=threshold.getProgress();frame.threshold=percent;
            if(frame.data!=null){
                count.setText("Порог "+percent+" % • объектов "+frame.data.visible(percent).size());
                text.setText(frame.data.description(percent,false));
            }else{count.setText("Порог • "+percent+" %");text.setText("");}
            frame.invalidate();
        };
        threshold.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int n,boolean user){refresh.run();}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });
        frame.setOnClickListener(view->{
            frame.data=null;refresh.run();
            area.setText(v.full().equals(frame.region)?"Весь кадр":"Выделен фрагмент. Коснитесь фото для сброса.");
        });
        TextView infer=action(body,"Распознать на устройстве",()->{
            Rect region=new Rect(frame.region);
            if(region.isEmpty())return;
            area.setText("Распознавание…");
            h.run(()->{
                try{return v.infer(h,region);}
                catch(Exception|LinkageError failure){return null;}
            },results->{
                if(results==null){area.setText("Не удалось запустить модель. Повторите попытку.");return;}
                if(frame.region.equals(region)){
                    frame.data=results;refresh.run();
                    area.setText(region.equals(v.full())?"Весь кадр":"Результат для выделенного фрагмента");
                }
            });
        });
        infer.setOnLongClickListener(view->{frame.region.set(v.full());frame.performClick();return true;});
        body.addView(count);body.addView(threshold,-1,-2);
        CheckBox toggle=new CheckBox(h);toggle.setText("Показывать рамки");toggle.setChecked(true);
        toggle.setOnCheckedChangeListener((view,on)->{frame.boxes=on;frame.invalidate();});
        body.addView(toggle);body.addView(text);
        action(body,"О модели и поддерживаемых классах",()->v.about(h));
        action(body,"Сравнить скорость • CPU и NNAPI",()->{
            Rect region=new Rect(frame.region);
            if(!region.isEmpty())h.run(()->v.benchmark(h,region),report->h.report("Время распознавания",report));
        });
        new FieldDialog(h).setTitle("Объекты на фото • COCO").setView(body).setPositiveButton("Закрыть",null).show();
    }
}
