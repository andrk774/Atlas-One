package ru.atlas.one;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.webkit.WebView;
import androidx.core.content.FileProvider;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35})
public class Math35Test {
    private final Context ctx=RuntimeEnvironment.getApplication();

    @Test public void discoverable(){
        assertTrue(QuickAction.MATH.matches("математика график"));
        assertTrue(QuickAction.MATH.matches("калькулятор"));
        assertTrue(QuickAction.MATH.matches("по фото"));
        Hub hub=Robolectric.buildActivity(Hub.class,new Intent(ctx,Hub.class).putExtra("action","MATH")).setup().get();
        Intent next=Shadows.shadowOf(hub).getNextStartedActivity();
        assertEquals(new ComponentName(ctx,MathActivity.class),next.getComponent());
    }

    @Test public void privateEntry()throws Exception{
        PackageManager pm=ctx.getPackageManager();
        assertFalse(pm.getActivityInfo(new ComponentName(ctx,MathActivity.class),0).exported);
        ProviderInfo provider=pm.resolveContentProvider(MathActivity.PROVIDER,PackageManager.GET_META_DATA);
        assertFalse(provider.exported);
        assertTrue(provider.grantUriPermissions);

    }

    @Test public void localAssetsOnly(){
        for(String name:MathActivity.ASSETS)assertEquals(name,MathActivity.local(Uri.parse(MathActivity.ORIGIN+name)));
        assertEquals("index.html",MathActivity.local(Uri.parse(MathActivity.ORIGIN+"index.html#day")));
        for(String uri:new String[]{"file:///etc/passwd","content://test/test.jpg","https://math.atlas.invalid/../index.html",
           "https://math.atlas.invalid.evil/engine.js","https://math.atlas.invalid/engine.js?x=y","https://math.atlas.invalid/%2E%2E/engine.js"})
            assertNull(MathActivity.local(Uri.parse(uri)));
    }

    @Test public void oversizedPhotos(){
        assertEquals(0,MathActivity.sample(65535,48));assertEquals(0,MathActivity.sample(-1,0));
        assertEquals(0,MathActivity.sample(14000,14000));assertEquals(1,MathActivity.sample(1920,1080));
        assertEquals(4,MathActivity.sample(4032,3024));
    }

    @Test public void offlinePage()throws Exception{
        MathActivity a=Robolectric.buildActivity(MathActivity.class).setup().get();
        WebView w=a.web;
        assertTrue(w.getSettings().getBlockNetworkLoads());
        assertFalse(w.getSettings().getAllowFileAccess());
        assertFalse(w.getSettings().getAllowContentAccess());
        assertTrue(w.getUrl().startsWith(MathActivity.ORIGIN));
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=a.asset("index.html")){
            byte[] buf=new byte[8192];int count;
            while((count=in.read(buf))>=0)out.write(buf,0,count);
        }
        String doc=out.toString("UTF-8");
        assertTrue(doc.contains("function symbolic("));
        assertFalse(doc.contains("/*WORKER*/"));
        assertTrue(doc.contains("Математика"));
        assertTrue(doc.contains("var nerdamer="));
    }

    @Test public void chosenPhotoOnly(){
        MathActivity a=Robolectric.buildActivity(MathActivity.class).setup().get();
        a.choose();
        Intent i=Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,i.getAction());assertEquals("image/*",i.getType());
        a.camera();
        org.robolectric.shadows.ShadowActivity shadow=Shadows.shadowOf(a);
        assertNotNull(shadow.getLastRequestedPermission());
    }

    @SuppressWarnings("deprecation")
    @Test public void cameraAfterPermissionAndCancel(){
        MathActivity a=Robolectric.buildActivity(MathActivity.class).setup().get();
        Shadows.shadowOf(a.getApplication()).grantPermissions(android.Manifest.permission.CAMERA);
        a.camera();
        Intent request=Shadows.shadowOf(a).getNextStartedActivity();
        assertNotNull("Camera did not launch",request);
        assertEquals(android.provider.MediaStore.ACTION_IMAGE_CAPTURE,request.getAction());
        // FileProvider caches the process-wide root. Keep path checks and
        // capture in the same Robolectric application with the same cacheDir.
        assertEquals("content",FileProvider.getUriForFile(ctx,MathActivity.PROVIDER,new File(ctx.getCacheDir(),"math-camera/eq1.jpg")).getScheme());
        try{FileProvider.getUriForFile(ctx,MathActivity.PROVIDER,new File(ctx.getCacheDir(),"other.jpg"));fail();}
        catch(IllegalArgumentException expected){}
        try{FileProvider.getUriForFile(ctx,MathActivity.PROVIDER,new File(a.imports(),"eq-test.img"));fail();}
        catch(IllegalArgumentException expected){}
        File file=a.target;
        assertTrue(file.isFile());
        Uri out=request.getClipData().getItemAt(0).getUri();
        assertEquals(MathActivity.PROVIDER,out.getAuthority());
        assertEquals(out,request.getExtras().get(android.provider.MediaStore.EXTRA_OUTPUT));
        assertTrue((request.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION)!=0);
        a.onActivityResult(MathActivity.CAMERA,android.app.Activity.RESULT_CANCELED,null);
        assertNull(a.target);
        assertFalse(file.exists());
    }

    @Test public void snapshotLimits()throws Exception{
        byte[] bytes={1,2,3,4};
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        MathActivity.copyImage(new ByteArrayInputStream(bytes),out,4);
        assertArrayEquals(bytes,out.toByteArray());
        for(byte[] bad:new byte[][]{new byte[0], bytes}){
            out.reset();
            try{MathActivity.copyImage(new ByteArrayInputStream(bad),out,3);fail();}
            catch(IOException expected){assertTrue(out.size()<=3);}
        }
        assertEquals(4,MathActivity.sample(3841,1780));
    }

    @Test public void importCleanup()throws Exception{
        MathActivity a=Robolectric.buildActivity(MathActivity.class).setup().get();
        for(String u:new String[]{"file:///test.png","content://"+MathActivity.PROVIDER+"/self.jpg"}){
            try{a.decode(Uri.parse(u),null);fail();}
            catch(IOException expected){assertEquals(0,a.imports().list().length);}
        }

    }
}
