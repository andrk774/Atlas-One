package ru.unity;

import android.app.AlertDialog;
import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowDialog;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UnityStudioTest {
    private Application app;
    private File dir;
    @Before public void setup(){
        app=RuntimeEnvironment.getApplication();dir=app.getCacheDir();
    }
    private Catalog rig()throws Exception{
        Catalog catalog=new Catalog(dir);
        catalog.add(new Catalog.Source("Demo/Robots/Rig.assets",null,()->app.getAssets().open("lab/Rig.assets")),true);
        catalog.scan((i,n,k)->{});
        return catalog;
    }
    private static Catalog.Source src(String path,String text){
        return new Catalog.Source(path,null,()->new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
    }
    private static String read(ZipFile zip,String path)throws Exception{
        ZipEntry entry=zip.getEntry(path);assertNotNull(path,entry);
        try(InputStream in=zip.getInputStream(entry)){return new String(in.readAllBytes(),StandardCharsets.UTF_8);}
    }
    @Test public void linkedMapsResolveOnlyInSameFile()throws Exception{
        try(Catalog c=rig()){
            Catalog.Asset mint=c.objects.stream().filter(a->a.type==21).findFirst().get();
            MaterialInfo.Sheet preview=MaterialInfo.preview(c,mint);
            assertEquals("Mint",preview.name);assertEquals("_MainTex",preview.base);
            assertEquals(MaterialInfo.SIDE*MaterialInfo.SIDE,preview.globe.length);
            assertEquals(0,preview.globe[0]);assertTrue(preview.details.contains("UV × 1.0"));
            assertEquals("Aqua",preview.slots.get(0).texture.tex.name);
            c.entries.get(0).tex.node="Different.assets";
            MaterialInfo.Sheet broken=MaterialInfo.preview(c,mint);
            assertTrue(broken.slots.isEmpty());assertNull(broken.globe);
        }
    }
    @Test public void channelsPreserveTransparentColors()throws Exception{
        UnityFile.Texture t=new UnityFile.Texture();t.width=2;t.height=1;
        Exporter.Picture img=new Exporter.Picture(new int[]{0x00112233,0x80445566},t);
        assertEquals(0xff111111,Preview.plane(img,16).getPixel(0,0));
        assertEquals(0xff808080,Preview.plane(img,24).getPixel(1,0));
        assertEquals(0x00112233,img.pixels[0]);
    }
    private static <V extends View> V find(View root,Class<V> type,String text){
        if(type.isInstance(root)&&(text==null||text.contentEquals(((TextView)root).getText())))return type.cast(root);
        if(root instanceof ViewGroup){
            ViewGroup box=(ViewGroup)root;
            for(int i=0;i<box.getChildCount();i++){
                V v=find(box.getChildAt(i),type,text);if(v!=null)return v;
            }
        }
        return null;
    }
    @Test public void skeletonPlaybackSeekSpeedAndPause()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        try(org.robolectric.android.controller.ActivityController<TextureActivity> owner=Robolectric.buildActivity(TextureActivity.class).setup()){
            owner.get().bones(Scene.Clip.demo());
            AlertDialog dialog=(AlertDialog)ShadowDialog.getLatestDialog();
            View root=dialog.getWindow().getDecorView();
            ru.lab.LabTest.frame(root,"unity-skeleton");
            BoneView view=find(root,BoneView.class,null);
            assertNotNull(view);assertEquals(4,view.bones.size());
            BoneView.Bone tip=view.bones.get(3);
            assertSame(view.bones.get(2),tip.parent);
            float x=view.x(tip);
            view.seek(2);
            view.draw(new Canvas(Bitmap.createBitmap(320,240,Bitmap.Config.ARGB_8888)));
            assertNotEquals(x,view.x(tip),.01);
            find(root,TextView.class,"Пуск").performClick();
            find(root,TextView.class,"1×").performClick();
            view.advance(.5f);assertEquals(3,view.time,.001);
            view.advance(1);assertEquals(1,view.time,.001);
            view.loop=false;view.advance(2);assertEquals(4,view.time,.001);assertFalse(view.playing);
            view.play(true);assertEquals(0,view.time,.001);view.play(false);
            view.advance(1);assertEquals(0,view.time,.001);dialog.dismiss();
        }
    }
    @Test public void selectingTheAssetsDirectoryKeepsItsName()throws Exception{
        File root=new File(dir,"Example/Assets"),textures=new File(root,"Art");
        assertTrue(textures.mkdirs());
        java.nio.file.Files.write(new File(textures,"my.png").toPath(),new byte[]{1,2,3});
        try(Catalog c=new Catalog(dir)){
            c.local(root);c.scan((i,n,k)->{});
            assertEquals("Assets/Art/my.png",c.projectFiles.get(0).path);
        }
    }
    @Test public void batchRetainsFoldersAndReportsDuplicates()throws Exception{
        try(Catalog c=rig()){
            c.add(src("Demo/Assets/Images/Name.txt","исходник"),false);
            c.add(src("Demo/Assets/Images/NAME.txt","копия"),false);
            c.add(src("Demo/Assets/UI/Name.txt","вторая папка"),false);
            c.projectFiles.add(src("../bad.txt","вне каталога"));
            File dst=new File(dir,"assets.zip");
            AssetBatch pack=new AssetBatch(c,null);
            pack.write(dst,EnumSet.allOf(AssetBatch.Kind.class),(n,total)->{});
            assertEquals(5,pack.saved);assertEquals(2,pack.skipped);
            try(ZipFile zip=new ZipFile(dst)){
                assertEquals("исходник",read(zip,"Original/Demo/Assets/Images/Name.txt"));
                assertEquals("вторая папка",read(zip,"Original/Demo/Assets/UI/Name.txt"));
                String index=read(zip,"ASSETS.tsv");
                assertTrue(index,index.contains("Converted/Demo/Robots/Rig.assets/5_Aqua.png"));
                assertTrue(index.contains(".obj"));assertTrue(index.contains(".mat.txt"));assertTrue(index.contains("Совпадение"));
                assertFalse(zip.stream().anyMatch(e->e.getName().contains("..")));
            }
            File cancelled=new File(dir,"cancelled.zip");
            c.projectFiles.add(new Catalog.Source("Assets/stop.txt",null,()->{throw new InterruptedIOException();}));
            assertThrows(InterruptedIOException.class,()->new AssetBatch(c,null).write(
                cancelled,EnumSet.of(AssetBatch.Kind.ORIGINAL),(n,total)->{}));
            assertEquals(0,dir.list((d,n)->n.startsWith("atlas-item-")).length);
        }
    }
    @Test public void projectGraphHandlesNamesGuidsAndRelativePaths()throws Exception{
        String guid="1234567890abcdef1234567890abcdef";
        try(Catalog c=new Catalog(dir)){
            c.add(src("Tools.sln","Project(\"{A}\") = \"Tools\", \"Tools\\Tools.csproj\", \"{B}\""),false);
            c.add(src("Tools/Tools.csproj","<Project><ItemGroup><Compile Include=\"Sources/X.cs\"/>"+
                "<ProjectReference Include=\"../Core/Core.csproj\"/><Compile Include=\"**/*.cs\"/></ItemGroup></Project>"),false);
            c.add(src("Tools/Sources/X.cs","class X{}"),false);c.add(src("Core/Core.csproj","<Project/>"),false);
            c.add(src("Assets/Core/Core.asmdef","{\"name\":\"Demo.Core\"}"),false);
            c.add(src("Assets/Core/Core.asmdef.meta","guid: "+guid),false);
            c.add(src("Assets/Tests/Tests.asmdef","{\"name\":\"Tests\",\"references\":[\"Demo.Core\",\"Absent\"]}"),false);
            c.add(src("Assets/Tests/Nested/Ui.asmref","{\"reference\":\"GUID:"+guid+"\"}"),false);
            c.add(src("Assets/Tests/Nested/UI.cs","class UI{}"),false);
            c.add(src("Assets/Tests/Run.cs","class Run{}"),false);
            c.scan((i,n,k)->{});
            CSharpArchive bag=new CSharpArchive(null,c);File result=new File(dir,"structure.zip");
            bag.project(result,c.scripts);
            try(ZipFile zip=new ZipFile(result)){
                String report=read(zip,"STRUCTURE.tsv");
                assertTrue(report,report.contains("Sources/Local/Tools/Sources/X.cs"));
                assertTrue(report,report.contains("Sources/Local/Core/Core.csproj.txt"));
                assertTrue(report,report.contains("Проект решения"));
                assertTrue(report,report.contains("UI.cs\tСборка Unity\tGUID:"+guid+"\tUnityProject/Assets/Core/Core.asmdef"));
                assertTrue(report,report.contains("Run.cs\tСборка Unity\tTests\tUnityProject/Assets/Tests/Tests.asmdef"));
                assertTrue(report,report.contains("Absent\t\tНет однозначной цели"));
                assertEquals(report,2,bag.workspace.structure.unresolved);
                assertFalse(zip.stream().anyMatch(e->e.getName().endsWith("Tools.csproj")));
            }
        }
        assertNull(CSharpStructure.target("Tools/Project.csproj","../../external.cs"));
        assertNull(CSharpStructure.target("Tools/Project.csproj","C:\\other.cs"));
    }
}
