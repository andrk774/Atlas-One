package ru.unity;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.database.MatrixCursor;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import java.nio.file.Files;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UnityTest {
    File dir,archive;
    public static class FixtureProvider extends ContentProvider {
        final Map<Uri,Object[][]> results=new HashMap<>();
        @Override public boolean onCreate(){return true;}
        @Override public String getType(Uri uri){return null;}
        @Override public Uri insert(Uri uri,ContentValues data){throw new UnsupportedOperationException();}
        @Override public int delete(Uri uri,String q,String[] a){throw new UnsupportedOperationException();}
        @Override public int update(Uri uri,ContentValues data,String q,String[] a){throw new UnsupportedOperationException();}
        @Override public MatrixCursor query(Uri uri,String[] projection,String q,String[] a,String order){
            Object[][] rows=results.get(uri);
            if(rows==null)return null;
            MatrixCursor cursor=new MatrixCursor(projection);
            for(Object[] row:rows)cursor.addRow(row);
            return cursor;
        }
    }
    final FixtureProvider provider=new FixtureProvider();
    private void documents(){
        android.content.pm.ProviderInfo info=new android.content.pm.ProviderInfo();
        info.authority="qa";info.exported=false;
        provider.attachInfo(RuntimeEnvironment.getApplication(),info);
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("qa",provider);
    }
    @Before public void setup()throws Exception{
        dir=RuntimeEnvironment.getApplication().getCacheDir();
        archive=new File(dir,"sample.zip");
        try(InputStream in=getClass().getResourceAsStream("/Atlas-UnityCache.zip");FileOutputStream os=new FileOutputStream(archive)){
            assertNotNull(in);byte[] buffer=new byte[8192];int n;
            while((n=in.read(buffer))>0)os.write(buffer,0,n);
        }
    }
    private File packageSample(String name,String... paths)throws IOException{
        File f=new File(dir,name);
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
            for(String path:paths){
                z.putNextEntry(new ZipEntry(path));
                if(path.endsWith(".assets")){
                    try(InputStream in=RuntimeEnvironment.getApplication().getAssets().open("lab/Prism.assets")){
                        byte[] buf=new byte[4096];int n;
                        while((n=in.read(buf))!=-1)z.write(buf,0,n);
                    }
                }else z.write(0);
                z.closeEntry();
            }
        }
        return f;
    }
    @Test public void unityPackageFromDocument()throws Exception{
        File file=packageSample("game.APK","AndroidManifest.xml","lib/arm64-v8a/libil2cpp.so",
            "assets/bin/Data/Managed/Metadata/global-metadata.dat","assets/bin/Data/sharedassets0.assets");
        ContentResolver cr=RuntimeEnvironment.getApplication().getContentResolver();
        Uri uri=Uri.parse("content://qa/document/game");
        documents();provider.results.put(uri,new Object[][]{{file.getName()}});
        Shadows.shadowOf(cr).registerInputStream(uri,new FileInputStream(file));
        try(Catalog c=new Catalog(dir)){
            new Documents(cr,c).single(uri);c.scan((i,n,k)->{});
            assertEquals(2,c.objectCount);assertEquals(1,(int)c.counts.get("Mesh"));
            assertEquals(1,(int)c.counts.get("AnimationClip"));assertEquals("IL2CPP",c.backend());
            assertTrue(c.metadata);assertTrue(c.abis.contains("arm64-v8a"));
            assertFalse(c.versions.isEmpty());assertEquals(0,c.failed);
        }
    }
    @Test public void partialAndManagedPackages()throws Exception{
        try(Catalog c=new Catalog(dir)){
            c.local(packageSample("base.apk","assets/bin/Data/Managed/Assembly-CSharp.dll",
                "lib/x86/libmonobdwgc-2.0.so","../lib/arm64-v8a/libil2cpp.so"));
            c.scan((i,n,k)->{});assertEquals("Mono",c.backend());assertTrue(c.assembly);
            assertEquals(0,c.objectCount);assertFalse(c.il2cpp);
        }
        try(Catalog c=new Catalog(dir)){
            c.local(packageSample("split.apk","lib/arm64-v8a/libunity.so","assets/bin/Data/Managed/Metadata/global-metadata.dat"));
            c.scan((i,n,k)->{});assertTrue(c.metadata);assertEquals("Не определён",c.backend());
        }
        try(Catalog c=new Catalog(dir)){
            c.local(packageSample("plain.apk","AndroidManifest.xml","assets/Assembly-CSharp.dll","classes.dex"));
            try{c.scan((i,n,k)->{});fail("No Unity files");}catch(IOException expected){assertTrue(expected.getMessage().contains("Unity"));}
        }
    }
    @Test public void localReport() throws Exception {
        RuntimeEnvironment.setQualifiers("w392dp-h850dp-port-mdpi");
        File file=packageSample("cards.apk","AndroidManifest.xml","lib/arm64-v8a/libil2cpp.so",
            "assets/bin/Data/Managed/Metadata/global-metadata.dat","assets/bin/Data/sharedassets0.assets");
        try(org.robolectric.android.controller.ActivityController<TextureActivity> c=Robolectric.buildActivity(TextureActivity.class).setup()){
            TextureActivity a=c.get();
            View root=a.findViewById(android.R.id.content);
            ArrayList<View> reports=new ArrayList<>();
            root.findViewsWithText(reports,"Отчёт",View.FIND_VIEWS_WITH_TEXT);
            a.load(file,null,false);
            for(int i=0;i<200;i++){
                Thread.sleep(18);Shadows.shadowOf(Looper.getMainLooper()).idle();
                reports.clear();root.findViewsWithText(reports,"Отчёт",View.FIND_VIEWS_WITH_TEXT);
                reports.removeIf(v->!(v instanceof TextView)||!"Отчёт".contentEquals(((TextView)v).getText())||!v.isShown()||!v.isClickable());
                if(!reports.isEmpty()&&reports.get(0).isShown())break;
            }
            assertFalse(reports.isEmpty());reports.get(0).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(380,TimeUnit.MILLISECONDS);
            AlertDialog d=(AlertDialog)org.robolectric.shadows.ShadowDialog.getLatestDialog();assertNotNull(d);
            View v=d.getWindow().getDecorView();
            v.measure(View.MeasureSpec.makeMeasureSpec(354,View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(795,View.MeasureSpec.AT_MOST));
            v.layout(0,0,354,v.getMeasuredHeight());
            for(String key:new String[]{"IL2CPP","global-metadata.dat","Mesh","AnimationClip","arm64-v8a"}){
                ArrayList<View> found=new ArrayList<>();v.findViewsWithText(found,key,View.FIND_VIEWS_WITH_TEXT);
                assertFalse(key,found.isEmpty());
            }
            if(System.getenv("SCREENSHOTS")!=null){
                Bitmap image=Bitmap.createBitmap(v.getWidth(),v.getHeight(),Bitmap.Config.ARGB_8888);
                v.draw(new Canvas(image));
                try(FileOutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),"unity-report.png"))){
                    assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,out));
                }finally{image.recycle();}
            }
            d.dismiss();
        }
    }
    @Test public void catalogAndPngExport()throws Exception{
        try(Catalog c=new Catalog(dir)){
            c.local(archive);c.scan((i,n,k)->{});
            assertEquals(28,c.entries.size());assertEquals(0,c.unsupported);assertTrue(c.problems.toString(),c.problems.isEmpty());
            File zip=new File(dir,"results.zip");
            List<Catalog.Entry> rows=new ArrayList<>();
            for(Catalog.Entry e:c.entries)if(e.tex.format==4||e.tex.format==3||System.getenv("SCREENSHOTS")!=null)rows.add(e);
            assertEquals(rows.size(),Exporter.archive(c,rows,zip,(i,n)->{}));
            try(ZipFile z=new ZipFile(zip)){
                assertEquals(rows.size()+1,z.size());
                assertNotNull(z.getEntry("textures.json"));
                for(int i=0;i<rows.size();i++){
                    ZipEntry member=z.getEntry(rows.get(i).exportName(i+1));assertNotNull(member);
                    try(InputStream in=z.getInputStream(member)){
                        Bitmap b=BitmapFactory.decodeStream(in);assertNotNull(b);assertEquals(64,b.getWidth());assertEquals(64,b.getHeight());
                        if(rows.get(i).tex.format==4)assertEquals(0xff00fc32,b.getPixel(0,0));
                        b.recycle();
                    }
                }
            }
            if(System.getenv("SCREENSHOTS")!=null)
                Files.copy(zip.toPath(),new File(System.getenv("SCREENSHOTS"),"PNG-example.zip").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
    @Test public void documentsPickerReadsZipAndReleasesTemp()throws Exception{
        ContentResolver resolver=RuntimeEnvironment.getApplication().getContentResolver();
        Uri zip=Uri.parse("content://qa/document/testzip");
        documents();provider.results.put(zip,new Object[][]{{"Textures.ZIP"}});
        Shadows.shadowOf(resolver).registerInputStream(zip,new FileInputStream(archive));
        File temporary=new File(dir,"zips");assertTrue(temporary.mkdirs());
        try(Catalog c=new Catalog(temporary)){
            new Documents(resolver,c).single(zip);c.scan((i,n,k)->{});
            assertEquals(28,c.entries.size());assertEquals(4096,c.decode(c.entries.get(0)).length);
        }
        assertEquals(0,temporary.list().length);
    }
    @Test public void folderPickerFindsNestedUnityData()throws Exception{
        ContentResolver resolver=RuntimeEnvironment.getApplication().getContentResolver();
        Uri root=Uri.parse("content://qa/tree/root");
        documents();
        provider.results.put(DocumentsContract.buildChildDocumentsUriUsingTree(root,"root"),
           new Object[][]{{"pkg","UnityCache",DocumentsContract.Document.MIME_TYPE_DIR}});
        provider.results.put(DocumentsContract.buildChildDocumentsUriUsingTree(root,"pkg"),
           new Object[][]{{"1","__data","application/octet-stream"},{"2","__info","text/plain"}});
        try(ZipFile z=new ZipFile(archive);Catalog c=new Catalog(dir)){
            Shadows.shadowOf(resolver).registerInputStreamSupplier(DocumentsContract.buildDocumentUriUsingTree(root,"1"),()->{
                try{return z.getInputStream(z.entries().nextElement());}catch(IOException ex){throw new RuntimeException(ex);}
            });
            new Documents(resolver,c).tree(root);c.scan((i,n,k)->{});
            assertEquals(7,c.entries.size());assertEquals(1,c.checked);
            assertEquals("UnityCache/__data",c.entries.get(0).src.path);
            assertEquals(4096,c.decode(c.entries.get(0)).length);
        }
    }
    @Test public void boundsAndFormats()throws Exception{
        assertThrows(IOException.class,()->UnityFile.inflate(new byte[]{0,0,0},20,2));
        assertThrows(IOException.class,()->UnityFile.inflate(new byte[]{0},20,63));
        assertThrows(IOException.class,()->UnityFile.range(Long.MAX_VALUE,10,100));
        UnityFile.Texture t=new UnityFile.Texture();t.width=1;t.height=1;t.format=4;
        assertThrows(IOException.class,()->Pixels.decode(t,new byte[3]));
        assertArrayEquals(new int[]{0x44112233},Pixels.decode(t,new byte[]{17,34,51,68}));
        t.format=9999;assertEquals(-1,Pixels.length(t));
        t.name="../../test";Catalog.Entry e=new Catalog.Entry(null,t,null);
        assertFalse(e.exportName(1).contains("/"));assertNotEquals(e.exportName(1),e.exportName(2));
    }
    @Test public void badMemberAndMissingResource()throws Exception{
        File bundle=new File(dir,"damaged.bundle");
        try(ZipFile z=new ZipFile(archive);InputStream in=z.getInputStream(z.entries().nextElement());FileOutputStream out=new FileOutputStream(bundle)){
            byte[] b=new byte[18];new DataInputStream(in).readFully(b);out.write(b);
        }
        try(Catalog c=new Catalog(dir)){
            c.local(bundle);c.local(archive);c.scan((i,n,k)->{});
            assertEquals(1,c.failed);assertEquals(28,c.entries.size());
        }
        try(Catalog c=new Catalog(dir)){
            File lone=new File(dir,"alone.assets");
            try(InputStream in=getClass().getResourceAsStream("/split.assets")){Files.copy(in,lone.toPath());}
            c.local(lone);c.scan((i,n,k)->{});
            assertEquals(7,c.entries.size());assertEquals(4,c.unsupported);
            assertTrue(c.entries.get(0).tex.issue.contains(".resS"));
            assertEquals(4096,c.decode(c.entries.get(1)).length);
            assertThrows(IOException.class,()->c.decode(c.entries.get(0)));
        }
    }
    @Test public void transparentPixels()throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        Png.write(new int[]{0x00112233,0x01445678,0x8091abcd,0xfffe0abc},2,2,bytes);
        Bitmap b=BitmapFactory.decodeByteArray(bytes.toByteArray(),0,bytes.size());
        assertNotNull(b);assertEquals(2,b.getWidth());assertEquals(0xfffe0abc,b.getPixel(1,1));b.recycle();
        if(System.getenv("SCREENSHOTS")!=null)
            Files.write(new File(System.getenv("SCREENSHOTS"),"alpha.png").toPath(),bytes.toByteArray());
    }
    @Test public void singlePngViaPicker()throws Exception{
        try(org.robolectric.android.controller.ActivityController<TextureActivity> owner=Robolectric.buildActivity(TextureActivity.class).setup();
            Catalog c=new Catalog(dir)){
            c.local(archive);c.scan((i,n,k)->{});
            Catalog.Entry e=c.entries.get(0);TextureActivity a=owner.get();
            a.view(e,Exporter.picture(c,e));
            Uri uri=Uri.parse("content://sample/picture.png");
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            Shadows.shadowOf(a.getContentResolver()).registerOutputStream(uri,bytes);
            a.onActivityResult(TextureActivity.PNG,Activity.RESULT_OK,new Intent().setData(uri));
            for(int i=0;i<120&&bytes.size()==0;i++){Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();}
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(bytes.size()>40);
            Bitmap b=BitmapFactory.decodeByteArray(bytes.toByteArray(),0,bytes.size());
            assertNotNull(b);assertEquals(0xff00fc32,b.getPixel(0,0));b.recycle();
        }
    }
    private static <T extends View>T item(View v,Class<T> type){
        if(type.isInstance(v))return type.cast(v);
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){T child=item(g.getChildAt(i),type);if(child!=null)return child;}
        }
        return null;
    }
    private static void frame(View root,int w,int h,String name)throws Exception{
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(200,TimeUnit.MILLISECONDS);
        root.measure(View.MeasureSpec.makeMeasureSpec(w,1073741824),View.MeasureSpec.makeMeasureSpec(h,1073741824));
        root.layout(0,0,w,h);
        if(System.getenv("SCREENSHOTS")==null||name==null)return;
        Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(OutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,out));}
        b.recycle();
    }
    @Test public void browseAndPreview()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h780dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<TextureActivity> owner=Robolectric.buildActivity(TextureActivity.class).setup()){
            TextureActivity a=owner.get();
            View root=a.findViewById(android.R.id.content);
            frame(root,392,780,"texture-start");
            a.load(archive,null,false);
            ListView list=item(root,ListView.class);assertNotNull(list);
            for(int i=0;i<200&&list.getCount()==0;i++){Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();}
            assertEquals(28,list.getCount());frame(root,392,780,"texture-list");
            EditText search=item(root,EditText.class);search.setText("grid");assertEquals(4,list.getCount());
            frame(root,392,780,null);
            list.performItemClick(list.getChildAt(0),0,0);
            for(int i=0;i<200&&item(root,Preview.class)==null;i++){Thread.sleep(15);Shadows.shadowOf(Looper.getMainLooper()).idle();}
            assertNotNull(item(root,Preview.class));frame(root,392,780,"texture-preview");
            Preview preview=item(root,Preview.class);
            long now=SystemClock.uptimeMillis();
            for(int offset:new int[]{0,130})for(int action:new int[]{0,1}){
                MotionEvent event=MotionEvent.obtain(now+offset,now+offset+action*22,action,120,130,0);
                preview.onTouchEvent(event);event.recycle();
            }
            assertEquals(3f,preview.zoom,0.001f);
            a.onBackPressed();frame(root,740,360,"texture-wide");assertTrue(list.getHeight()>135);assertEquals(4,list.getCount());
            search.setText("NotPresent");assertEquals(0,list.getCount());
        }
    }
}
