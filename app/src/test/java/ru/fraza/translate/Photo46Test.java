package ru.fraza.translate;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class Photo46Test {
    @Test public void stalePdfResultsDoNotOverwriteEditedOrReorderedPages()throws Exception{
        OcrPage46 first=new OcrPage46(1,"PDF","One"),second=new OcrPage46(2,"PDF","Two");
        List<OcrPage46> pages=Arrays.asList(first,second);
        first.target="Ранее";second.target="Сохранено";
        OcrPage46.Batch batch=new OcrPage46.Batch(pages);
        List<String> results=Arrays.asList("Один","Два");
        assertThrows(IOException.class,()->batch.apply(Arrays.asList(second,first),results));
        second.source="Edited";
        assertThrows(IOException.class,()->batch.apply(pages,results));
        assertEquals("Ранее",first.target);assertEquals("Сохранено",second.target);
    }
    @Test public void modelIndexAndPinnedPacks(){
        assertEquals(123,OcrModel46.INDEX.size());
        for(OcrModel46 m:OcrModel46.INDEX.values()){
            assertTrue(m.code.matches("[a-z_]+"));
            assertTrue(m.size>90000&&m.size<16777216);
            assertTrue(m.id.matches("[0-9a-f]{40}"));
            assertTrue(m.url().matches("https://raw\\.githubusercontent\\.com/tesseract-ocr/tessdata_fast/[a-f0-9]{40}/[a-z_]+\\.traineddata"));
        }
        assertEquals("Русский",OcrModel46.INDEX.get("rus").name);
        assertEquals(4113088,OcrModel46.INDEX.get("eng").size);
        assertNull(OcrModel46.INDEX.get("../test"));
    }
    @Test public void modelRejectsTruncatedOrWrongContent()throws Exception{
        File folder=new File(RuntimeEnvironment.getApplication().getCacheDir(),"test-ocr");
        OcrModel46 m=OcrModel46.INDEX.get("rus");
        assertThrows(IOException.class,()->m.install(folder,new ByteArrayInputStream(new byte[16]),x->{}));
        assertThrows(IOException.class,()->m.install(folder,new ByteArrayInputStream(new byte[m.size]),x->{}));
        assertFalse(m.ready(folder));
        assertEquals(0,Objects.requireNonNull(m.file(folder).getParentFile().list()).length);
    }
    @Test public void queueValidationAndOrder()throws Exception{
        assertEquals(Arrays.asList(1,4,5,6,3),OcrPage46.parse("1, 4 – 6, 3, 5",8));
        assertEquals(Arrays.asList(12),OcrPage46.parse("12",12));
        for(String s:new String[]{"","0","2-1","-1","1--2","0,3","1-13","21","1,"," ","1.5"})
            assertThrows(IOException.class,()->OcrPage46.parse(s,20));
    }
    @Test public void batchKeepsPageBoundariesAndRejectsPartialReply()throws Exception{
        List<OcrPage46> pages=Arrays.asList(
            new OcrPage46(4,"PDF",String.join("",Collections.nCopies(3399,"s"))+"😀end"),
            new OcrPage46(2,"OCR","café"));
        OcrPage46.Batch batch=new OcrPage46.Batch(pages);
        assertEquals(3,batch.rows.size());assertEquals("😀end",batch.rows.get(1));
        assertThrows(IOException.class,()->batch.apply(pages,Arrays.asList("partial")));
        assertEquals("",pages.get(0).target);
        batch.apply(pages,Arrays.asList("Начало","конец","кофе"));
        assertEquals("Начало\nконец",pages.get(0).target);assertEquals("кофе",pages.get(1).target);
        pages.get(0).source="  ";assertThrows(IOException.class,()->new OcrPage46.Batch(pages));
        pages.get(0).source=String.join("",Collections.nCopies(16000,"x"));
        assertThrows(IOException.class,()->new OcrPage46.Batch(pages));
    }
    @Test public void boundedLocalInputAndProviderRules()throws Exception{
        String own="ru.atlas.one";
        assertTrue(Photo46.validUri(Uri.parse("content://media/external/images/2"),own));
        for(String uri:new String[]{"file:///data/private","content://ru.atlas.one.math.camera/shot","https://example.org/a.png","content://0@ru.atlas.one.files/secret","content://ru.atlas.one/files/2"})
            assertFalse(Photo46.validUri(Uri.parse(uri),own));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        OcrPage46.copy(new ByteArrayInputStream(new byte[]{2,3,4}),out,3);assertEquals(3,out.size());
        assertThrows(IOException.class,()->OcrPage46.copy(new ByteArrayInputStream(new byte[4]),out,3));
        assertThrows(IOException.class,()->OcrPage46.copy(new ByteArrayInputStream(new byte[0]),out,3));
    }
    static void measure(View v,int w,int h){
        v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
        v.layout(0,0,w,h);
    }
    static Bitmap draw(View v){
        Bitmap result=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(result));return result;
    }
    static void touch(View v,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(0,10,action,x,y,0);v.onTouchEvent(e);e.recycle();
    }
    @Test public void cropIgnoresLetterboxAndOverlayStaysInside(){
        Bitmap b=Bitmap.createBitmap(400,200,Bitmap.Config.ARGB_8888);b.eraseColor(Color.BLUE);
        PhotoCanvas46 v=new PhotoCanvas46(RuntimeEnvironment.getApplication(),b,Color.GREEN,()->{});
        measure(v,400,400);
        touch(v,MotionEvent.ACTION_DOWN,300,250);touch(v,MotionEvent.ACTION_UP,100,150);
        assertEquals(new Rect(100,50,300,150),v.selected);
        v.put("Обед 125 ₽");Bitmap first=draw(v);
        assertEquals(Color.BLUE,first.getPixel(44,200));assertNotEquals(Color.BLUE,first.getPixel(150,182));
        v.original();Bitmap original=draw(v);
        assertEquals(Color.BLUE,original.getPixel(150,182));assertEquals(Color.BLUE,original.getPixel(44,200));
        assertEquals(Color.BLUE,b.getPixel(150,82));
        measure(v,200,100);v.show=true;
        Bitmap small=draw(v);assertNotEquals(Color.BLUE,small.getPixel(74,54));assertEquals(Color.BLUE,small.getPixel(22,50));
    }
    private static View find(View view,String value){
        if(view instanceof TextView&&((TextView)view).getText().toString().equals(value))return view;
        if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){
            View match=find(((ViewGroup)view).getChildAt(i),value);if(match!=null)return match;
        }
        return null;
    }
    @Test public void galleryRouteRequiresSelectionAndEditableReview()throws Exception{
        try(ActivityController<Photo46> ctl=Robolectric.buildActivity(Photo46.class).setup()){
            Photo46 a=ctl.get();View root=a.findViewById(android.R.id.content);
            assertNotNull(find(root,"Камера"));assertNotNull(find(root,"PDF"));assertTrue(find(root,"Снимок").performClick());
            assertEquals(Intent.ACTION_OPEN_DOCUMENT,Shadows.shadowOf(a).getNextStartedActivity().getAction());
            Bitmap image=Bitmap.createBitmap(660,330,Bitmap.Config.ARGB_8888);image.eraseColor(0xffe4efe6);
            Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);paint.setColor(0xff123848);paint.setTextSize(58);paint.setTypeface(Typeface.DEFAULT_BOLD);
            Canvas canvas=new Canvas(image);canvas.drawText("COFFEE  4.75",65,140,paint);canvas.drawText("TICKET  27",65,252,paint);
            ByteArrayOutputStream encoded=new ByteArrayOutputStream();image.compress(Bitmap.CompressFormat.PNG,100,encoded);
            Uri uri=Uri.parse("content://gallery/test.png");
            Shadows.shadowOf(a.getContentResolver()).registerInputStream(uri,new ByteArrayInputStream(encoded.toByteArray()));
            a.onActivityResult(4616,Photo46.RESULT_OK,new Intent().setData(uri));
            for(int i=0;i<100&&find(root,"Распознать")==null;i++){
                Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();
            }
            assertNotNull(find(root,"Распознать"));assertNotNull(find(root,"Перевести выбранную область"));
            measure(root,392,820);Shadows.shadowOf(Looper.getMainLooper()).idle();
            if(System.getenv("SCREENSHOTS")!=null)try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"translation-photo.png"))){
                assertTrue(draw(root).compress(Bitmap.CompressFormat.PNG,100,out));
            }
            assertNull(Shadows.shadowOf(a).getNextStartedActivity());
        }
    }
}
