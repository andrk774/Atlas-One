package ru.unity;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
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
public class ExportTest {
    org.robolectric.android.controller.ActivityController<TextureActivity> owner;
    TextureActivity a;
    File zip;
    View root;

    @Before public void setup()throws Exception{
        RuntimeEnvironment.setQualifiers("w392dp-h800dp-port-mdpi");
        owner=Robolectric.buildActivity(TextureActivity.class).setup();
        a=owner.get();root=a.findViewById(android.R.id.content);
        // Exercise the offline fallback. Robolectric otherwise connects a dummy
        // binder without an IMessenger. OnDevice tests the real ILSpy service.
        Shadows.shadowOf(a.getApplication()).declareComponentUnbindable(
            new ComponentName(a,ManagedService.class));
        zip=new File(a.getCacheDir(),"test.zip");
        try(InputStream in=getClass().getResourceAsStream("/Export-Demo.zip")){Files.copy(in,zip.toPath());}
    }
    @After public void leave(){owner.close();}
    private TextView button(String title){
        ArrayList<View> matches=new ArrayList<>();root.findViewsWithText(matches,title,View.FIND_VIEWS_WITH_TEXT);
        for(View v:matches)if(v instanceof TextView&&v.isShown()&&v.isClickable()&&title.contentEquals(((TextView)v).getText()))return (TextView)v;
        return null;
    }
    private void idle(){Shadows.shadowOf(Looper.getMainLooper()).idleFor(150,TimeUnit.MILLISECONDS);}
    private void waitUntil(BooleanSupplier ready)throws Exception{
        for(int i=0;i<200&&!ready.getAsBoolean();i++){Thread.sleep(15);idle();}
        assertTrue(ready.getAsBoolean());
    }
    private void open()throws Exception{
        a.load(zip,null,false);waitUntil(()->button("3D и типы")!=null);
        button("3D и типы").performClick();idle();
    }
    private AlertDialog dialog(){return (AlertDialog)ShadowDialog.getLatestDialog();}
    private void choose(int n)throws Exception{
        AlertDialog current=dialog();ListView lv=current.getListView();
        lv.performItemClick(lv.getAdapter().getView(n,null,lv),n,n);
        waitUntil(()->dialog()!=current||a.mesh!=null);
        idle();
    }
    private void shot(String name)throws Exception{
        View content=dialog().getWindow().getDecorView();
        content.measure(View.MeasureSpec.makeMeasureSpec(354,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(770,View.MeasureSpec.AT_MOST));
        content.layout(0,0,354,content.getMeasuredHeight());
        if(System.getenv("SCREENSHOTS")==null)return;
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(354,content.getMeasuredHeight(),android.graphics.Bitmap.Config.ARGB_8888);
        content.draw(new android.graphics.Canvas(b));
        try(OutputStream out=new FileOutputStream(new File(System.getenv("SCREENSHOTS"),name+".png"))){
            assertTrue(b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));
        }finally{b.recycle();}
    }
    private byte[] save(String ext,boolean cancel)throws Exception{
        dialog().getButton(-1).performClick();idle();
        waitUntil(()->Shadows.shadowOf(a).peekNextStartedActivity()!=null);
        Intent picker=Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_CREATE_DOCUMENT,picker.getAction());
        assertTrue(picker.getStringExtra(Intent.EXTRA_TITLE).endsWith(ext));
        Uri uri=Uri.parse("content://qa/save/demo"+ext);
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        Shadows.shadowOf(a.getContentResolver()).registerOutputStream(uri,bytes);
        a.onActivityResult(TextureActivity.EXPORT,cancel?Activity.RESULT_CANCELED:Activity.RESULT_OK,new Intent().setData(uri));
        waitUntil(()->button("3D и типы")!=null);
        assertEquals(0,a.getCacheDir().list((d,n)->n.startsWith("atlas-unity-")).length);
        return bytes.toByteArray();
    }
    @Test public void decoderFailureIsLocal()throws Exception{
        String[] args=new String[0];
        for(Error error:Arrays.asList(new Error("native",new UnsatisfiedLinkError()),new NoClassDefFoundError())){
            IOException failure=assertThrows(IOException.class,()->UnityAudio.decodeChecked(a->{throw error;},args));
            assertSame(error,failure.getCause());
        }
        assertThrows(AssertionError.class,()->UnityAudio.decodeChecked(a->{throw new AssertionError();},args));
    }
    @Test public void batchFoldersViaPicker()throws Exception{
        open();choose(8);shot("unity-batch");clickAndWait(-1);
        String listing=null;
        Set<String> paths=new HashSet<>();
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(save(".zip",false)))){
            ZipEntry entry;while((entry=z.getNextEntry())!=null){
                paths.add(entry.getName());
                if(entry.getName().equals("ASSETS.tsv"))listing=new String(z.readAllBytes(),StandardCharsets.UTF_8);
                if(entry.getName().endsWith(".wav"))assertEquals("RIFF",new String(z.readNBytes(4),StandardCharsets.US_ASCII));
            }
        }
        assertTrue(paths.toString(),paths.contains("ASSETS.tsv"));
        // Robolectric has no Android native decoder. PCM and other exports must still work.
        assertNotNull(listing);
        assertTrue(listing,listing.contains("Недоступен аудиодекодер FFmpeg"));
        assertTrue(paths.stream().anyMatch(s->s.startsWith("Converted/")&&s.endsWith(".wav")));
        assertTrue(paths.stream().anyMatch(s->s.startsWith("Converted/")&&s.endsWith(".obj")));
    }
    @Test public void materialOpensLinkedTexture()throws Exception{
        File f=new File(a.getCacheDir(),"rig-preview.assets");
        try(InputStream in=a.getAssets().open("lab/Rig.assets")){Files.copy(in,f.toPath());}
        a.load(f,null,false);waitUntil(()->button("3D и типы")!=null);
        button("3D и типы").performClick();idle();choose(6);choose(0);
        shot("unity-material");
        ArrayList<View> views=new ArrayList<>();
        dialog().getWindow().getDecorView().findViewsWithText(views,"Aqua",View.FIND_VIEWS_WITH_TEXT);
        View action=views.stream().filter(View::isClickable).findFirst().get();
        action.performClick();waitUntil(()->button("RGBA")!=null);
        button("RGBA").performClick();idle();AlertDialog channels=dialog();ListView list=channels.getListView();
        list.performItemClick(list.getAdapter().getView(4,null,list),4,4);
        waitUntil(()->button("A")!=null);
        assertNotNull(button("Сохранить PNG"));
    }
    @Test public void objViaPicker()throws Exception{
        open();shot("formats");choose(1);choose(0);
        ru.lab.LabTest.frame(root,"mesh-export");
        button("OBJ").performClick();idle();
        String obj=new String(save(".obj",false),StandardCharsets.UTF_8);
        assertTrue(obj.contains("\nf 1 4 3\n"));assertEquals(40,obj.split("\nf ").length-1);
    }
    @Test public void soundViaPicker()throws Exception{
        open();choose(3);choose(0);shot("audio-export");
        byte[] wav=save(".wav",false);
        assertEquals(88244,wav.length);assertEquals("RIFF",new String(wav,0,4,"ASCII"));
    }
    @Test public void cancelSavesNothing()throws Exception{
        open();choose(3);choose(0);assertEquals(0,save(".wav",true).length);
    }
    @Test public void codeViaPicker()throws Exception{
        open();choose(4);choose(0);shot("managed");
        String source=new String(save(".decompiled.cs",false),StandardCharsets.UTF_8);
        assertTrue(source.contains("return ((x + 2) * y);"));
        assertTrue(source.contains("return \"Атлас\";"));
        assertTrue(source.contains("if (!(value >= 0)) return -1;"));
    }
    @Test public void exactCsViaPicker()throws Exception{
        open();choose(4);choose(1);
        try(ZipFile z=new ZipFile(zip);InputStream src=z.getInputStream(z.getEntry("Original/Beacon.cs"))){
            byte[] result=save(".cs",false);
            for(byte value:result)assertEquals(src.read(),value&255);
            assertEquals(-1,src.read());
        }
    }
    private byte[] fixture(String file)throws Exception{
        try(InputStream in=getClass().getResourceAsStream("/"+file);ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);return out.toByteArray();
        }
    }
    private void original(String name)throws Exception{
        File test=new File(a.getCacheDir(),name);
        Files.write(test.toPath(),fixture(name));a.load(test,null,false);
        waitUntil(()->button("3D и типы")!=null);button("3D и типы").performClick();idle();
        choose(4);choose(0);choose(0);shot("source");
        try(ZipFile z=new ZipFile(zip);InputStream src=z.getInputStream(z.getEntry("Original/Beacon.cs"))){
            for(byte value:save(".cs",false))assertEquals(src.read(),value&255);
            assertEquals(-1,src.read());
        }
    }
    @Test public void standalonePdb()throws Exception{original("Beacon.pdb");}
    @Test public void embeddedPdb()throws Exception{original("Embedded.dll");}
    @Test public void alteredChecksum()throws Exception{
        byte[] bytes=fixture("Beacon.pdb");
        PortableSources pdb=new PortableSources(bytes);
        byte[] source=pdb.extract(0);
        int found=0;
        for(String alg:new String[]{"SHA-1","SHA-256"}){
            byte[] digest=java.security.MessageDigest.getInstance(alg).digest(source);
            for(int p=0;p+digest.length<=bytes.length;p++)if(Arrays.equals(Arrays.copyOfRange(bytes,p,p+digest.length),digest)){
                bytes[p]^=1;found++;
            }
        }
        assertEquals(1,found);
        IOException error=assertThrows(IOException.class,()->new PortableSources(bytes).extract(0));
        assertTrue(error.getMessage().contains("сумма"));
    }
    private void selectScript(String filename)throws Exception{
        File f=new File(a.getCacheDir(),new File(filename).getName());
        Files.write(f.toPath(),fixture(filename));
        a.load(f,null,false);waitUntil(()->button("3D и типы")!=null);
        button("3D и типы").performClick();idle();choose(4);choose(0);
    }
    @Test public void reportViaPicker()throws Exception{
        selectScript("29/global-metadata.dat");choose(0);
        shot("il2cpp");
        String saved=new String(save(".il2cpp.txt",false),StandardCharsets.UTF_8);
        assertTrue(saved.contains("Atlas.Demo.Beacon"));
        assertTrue(saved.contains("Level(x, y)"));
        assertFalse(saved.contains("return"));
    }
    @Test public void checkedMetadataTables()throws Exception{
        for(String version:new String[]{"29","31"}){
            byte[] raw=fixture(version+"/global-metadata.dat");
            Il2CppIndex idx=new Il2CppIndex(raw);
            Il2CppIndex.Report report=idx.report(idx.assemblies.get(0));
            assertEquals(3,report.methods);assertEquals(1,report.fields);
            assertTrue(report.text.toString().contains("Sign(value)"));
            assertThrows(IOException.class,()->new Il2CppIndex(Arrays.copyOf(raw,176)));
            byte[] damaged=raw.clone();
            Arrays.fill(damaged,8+8*5,12+8*5,(byte)255);
            assertThrows(IOException.class,()->new Il2CppIndex(damaged));
            raw[4]=19;
            assertThrows(IOException.class,()->new Il2CppIndex(raw));
        }
    }
    @Test public void localPdbExactFile()throws Exception{
        selectScript("RangeRoslyn.pdb");choose(0);shot("pdb-reference");
        dialog().getButton(-1).performClick();idle();
        assertEquals(Intent.ACTION_OPEN_DOCUMENT,Shadows.shadowOf(a).getNextStartedActivity().getAction());
        byte[] bytes=fixture("RangeMath.cs");
        Uri uri=Uri.parse("content://qa/original.cs");
        Shadows.shadowOf(a.getContentResolver()).registerInputStream(uri,new ByteArrayInputStream(bytes));
        AlertDialog old=dialog();a.onActivityResult(TextureActivity.SOURCE,Activity.RESULT_OK,new Intent().setData(uri));
        waitUntil(()->dialog()!=old);idle();assertArrayEquals(bytes,save(".cs",false));
    }
    @Test public void sourceHashAndMismatch()throws Exception{
        PortableSources sources=new PortableSources(fixture("RangeRoslyn.pdb"));
        assertFalse(sources.embedded(0));
        byte[] bytes=fixture("RangeMath.cs");
        assertArrayEquals(bytes,sources.reference(0).verify(bytes));
        bytes[0]^=1;
        assertThrows(IOException.class,()->sources.reference(0).verify(bytes));
        assertThrows(IOException.class,()->sources.extract(0));
    }
    @Test public void autoMatchSource()throws Exception{
        selectScript("Source-Match.zip");choose(0);
        assertArrayEquals(fixture("RangeMath.cs"),save(".cs",false));
    }
    @Test public void flowBothCompilers()throws Exception{
        for(String f:new String[]{"RangeMath.dll","RangeRoslyn.dll"}){
            Managed managed=new Managed(fixture(f));
            assertEquals(8,managed.translated);assertEquals(0,managed.skipped);
            String code=new String(managed.result(),StandardCharsets.UTF_8);
            assertTrue(code.contains("switch (k)"));
            assertTrue(code.contains("System.Math.Abs(n)"));
            assertTrue(code.contains("catch (System.DivideByZeroException)"));
            byte[] changed=fixture(f);
            for(int i=0;i+3<changed.length;i++){
                if(changed[i]==0x1f&&changed[i+1]==100&&changed[i+2]==2&&changed[i+3]==0x5b){
                    changed[i]=0x27;break; // unsupported instruction
                }
            }
            Managed partial=new Managed(changed);
            assertEquals(7,partial.translated);assertEquals(1,partial.skipped);
            assertTrue(new String(partial.result(),StandardCharsets.UTF_8).contains("Tricky — тело не восстановлено"));
        }
    }
    @Test public void invalidData()throws Exception{
        assertThrows(IOException.class,()->new Managed(new byte[500]));
        assertThrows(IOException.class,()->new UnityAudio(new byte[9]));
        assertThrows(IOException.class,()->new UnityAudio.Bank(new byte[70],0));
        assertThrows(IOException.class,()->new UnityExport(a.getCacheDir(),"../../a",".cs","text/plain",f->{throw new IOException();}));
        assertEquals(0,a.getCacheDir().list((d,n)->n.startsWith("atlas-unity-")).length);
        assertFalse(UnityExport.safe("abc\nf 0 1 2/..").contains("\n"));
        try(Catalog c=new Catalog(a.getCacheDir())){
            c.local(zip);c.scan((i,j,k)->{});
            Catalog.Asset s=c.objects.get(0);UnityAudio clip=new UnityAudio(c.bytes(s));
            assertThrows(IOException.class,()->c.audioData(s,"missing.resource",0,8));
            assertThrows(IOException.class,()->c.audioData(s,clip.resource,Long.MAX_VALUE,8));
            assertThrows(IOException.class,()->c.audioData(s,clip.resource,0,33L*UnityFile.MB));
            c.add(new Catalog.Source("sounds.resource",null,()->null),false);
            assertThrows(IOException.class,()->c.audioData(s,clip.resource,0,8));
        }
    }
    private void clickAndWait(int id)throws Exception{
        AlertDialog previous=dialog();
        previous.getButton(id).performClick();idle();
        waitUntil(()->dialog()!=previous);idle();
    }
    private void archiveMenu()throws Exception{
        File f=new File(a.getCacheDir(),"Recovery.zip");
        Files.write(f.toPath(),fixture("Recovery.zip"));
        a.load(f,null,false);
        waitUntil(()->button("3D и типы")!=null);button("3D и типы").performClick();idle();choose(4);
        shot("code-list");
        clickAndWait(-1);
        assertEquals("Сохранить ZIP",dialog().getButton(-1).getText().toString());
    }
    @Test public void apkWithDebugFolder()throws Exception{
        File apk=new File(a.getCacheDir(),"own-build.apk");
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(apk))){
            for(String name:new String[]{"RangeRoslyn.dll","RangeRoslyn.pdb","RangeMath.cs"}){
                z.putNextEntry(new ZipEntry("assets/debug/"+name));z.write(fixture(name));z.closeEntry();
            }
            z.putNextEntry(new ZipEntry("assets/bin/Data/Managed/Metadata/global-metadata.dat"));
            z.write(fixture("31/global-metadata.dat"));z.closeEntry();
        }
        try(Catalog c=new Catalog(a.getCacheDir())){
            c.local(apk);c.scan((i,j,k)->{});
            assertEquals(4,c.scripts.size());
            CSharpArchive bag=new CSharpArchive();
            bag.write(new File(a.getCacheDir(),"apk-result.zip"),c.scripts);
            assertEquals(1,bag.files);assertEquals(1,bag.matched);
            assertEquals(8,bag.translated);assertEquals(2,bag.reports);
        }
    }
    @Test public void saveCSharpZip()throws Exception{
        archiveMenu();shot("recovery");
        byte[] zipBytes=save(".zip",false);int count=0;
        try(ZipInputStream in=new ZipInputStream(new ByteArrayInputStream(zipBytes))){
            ZipEntry entry;while((entry=in.getNextEntry())!=null){
                String path=entry.getName();
                assertFalse(path.contains(".."));assertFalse(path.startsWith("/"));
                if(path.startsWith("embedded/"))assertArrayEquals(new PortableSources(fixture("Beacon.pdb")).extract(0),in.readAllBytes());
                if(path.equals("README.txt"))assertTrue(new String(in.readAllBytes(),StandardCharsets.UTF_8).contains("Совпадений по хешу 1"));
                count++;
            }
        }
        assertEquals(10,count);
    }
    @Test public void dismissArchiveSummary()throws Exception{
        archiveMenu();dialog().dismiss();idle();
        assertEquals(0,a.getCacheDir().list((d,n)->n.startsWith("atlas-unity-")).length);
        assertNull(Shadows.shadowOf(a).peekNextStartedActivity());
    }
    @Test public void cancelArchivePicker()throws Exception{
        archiveMenu();assertEquals(0,save(".zip",true).length);
    }
    @Test public void declarationsViaPicker()throws Exception{
        selectScript("31/global-metadata.dat");choose(0);clickAndWait(-3);shot("declarations");
        String doc=new String(save(".structure.cs.txt",false),StandardCharsets.UTF_8);
        assertTrue(doc.contains("System.Int32 Offset;"));
        assertTrue(doc.contains("public static System.Int32 Level(System.Int32 x, System.Int32 y);"));
        assertTrue(doc.contains("public static System.String Title();"));
        assertFalse(doc.contains("return "));
    }
    @Test public void typeIndicesAreNotRowNumbers()throws Exception{
        for(String version:new String[]{"29","31"}){
            byte[] raw=fixture(version+"/global-metadata.dat");
            java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            int types=b.getInt(8+19*8);
            b.putInt(types+88+8,24);
            Il2CppIndex index=new Il2CppIndex(raw);
            String text=index.declarations(index.assemblies.get(0)).text.toString();
            assertTrue(text.contains("Type#81 Offset;"));
            assertTrue(text.contains("Type#24 Title();"));
        }
    }
    @Test public void reportOnlyAndBadAssembly()throws Exception{
        File file=new File(a.getCacheDir(),"summary.zip");
        CSharpArchive bag=new CSharpArchive();
        bag.write(file,Arrays.asList(
            new Catalog.Source("broken.dll",null,()->new ByteArrayInputStream(new byte[64])),
            new Catalog.Source("global-metadata.dat",null,()->getClass().getResourceAsStream("/29/global-metadata.dat")),
            new Catalog.Source("missing.pdb",null,()->getClass().getResourceAsStream("/RangeRoslyn.pdb"))));
        assertEquals(0,bag.assemblies+bag.translated+bag.embedded+bag.files);
        assertEquals(2,bag.reports);assertEquals(1,bag.errors);assertEquals(1,bag.missing);
        try(ZipFile z=new ZipFile(file)){
            assertEquals(3,z.size());
            assertTrue(z.stream().noneMatch(e->e.getName().endsWith(".cs")));
        }
    }
    @Test public void duplicateNamesAndHashMatching()throws Exception{
        File file=new File(a.getCacheDir(),"collisions.zip");
        CSharpArchive bag=new CSharpArchive();
        bag.write(file,Arrays.asList(
            new Catalog.Source("a.pdb",null,()->getClass().getResourceAsStream("/RangeRoslyn.pdb")),
            new Catalog.Source("../a/r.cs",null,()->new ByteArrayInputStream(new byte[]{7})),
            new Catalog.Source("elsewhere/r.cs",null,()->getClass().getResourceAsStream("/RangeMath.cs"))));
        assertEquals(2,bag.files);assertEquals(1,bag.matched);
        try(ZipFile z=new ZipFile(file)){
            assertEquals(3,z.size());
            assertTrue(z.stream().noneMatch(e->e.getName().contains("..")));
            assertEquals(1,z.getEntry("files/1/r.cs").getSize());
            assertTrue(z.getEntry("files/2/r.cs").getSize()>100);
        }
    }
    @Test public void writeFailureAborts()throws Exception{
        assertThrows(InterruptedIOException.class,()->new UnityExport(a.getCacheDir(),"Atlas",".zip","application/zip",
            f->new CSharpArchive().write(f,Collections.singletonList(
                new Catalog.Source("stop.cs",null,()->{throw new InterruptedIOException();})))));
        assertEquals(0,a.getCacheDir().list((d,n)->n.startsWith("atlas-unity-")).length);
    }
    @Test public void companionSignaturesAndMissingData()throws Exception{
        SignatureMap map=new SignatureMap("Complex.dll",fixture("Complex.tsv"));
        for(int version:new int[]{29,31}){
            Il2CppIndex ii=new Il2CppIndex(fixture("complex"+version+"/global-metadata.dat"));
            Il2CppIndex.Assembly image=ii.assemblies.get(0);
            assertEquals(10,ii.declarations(image).unknown);
            Il2CppIndex.Report r=ii.declarations(image,map);
            assertEquals(0,r.unknown);
            assertEquals(10,r.supplemented);
            String txt=r.text.toString();
            for(String s:new String[]{"System.Int32[,] Grid;", "System.Collections.Generic.List<T[]>", "System.Int32& value, System.Int32[] points, T item","U Echo(U item)", "Task<System.Int32> Later(System.Int32 input)"})assertTrue(txt,txt.contains(s));
            for(String[] change:new String[][]{{"Atlas.Demo","x","10"},{"Grid","Grid2","1"},{"value","amount","4"},{"100663300","100663330","2"}}){
                String edited=new String(fixture("Complex.tsv"),StandardCharsets.UTF_8).replace(change[0],change[1]);
                SignatureMap changed=new SignatureMap("Complex.dll",edited.getBytes(StandardCharsets.UTF_8));
                assertEquals(Integer.parseInt(change[2]),ii.declarations(image,changed).unknown);
            }
        }
    }
    @Test public void refuseAmbiguousOrMalformedCompanions()throws Exception{
        Catalog.Source src=new Catalog.Source("path/Complex.dll",null,()->new ByteArrayInputStream(new byte[0]));
        try{SignatureMap.find(Arrays.asList(src,src),"Complex.dll",(bytes,op)->{throw new AssertionError();});fail();}
        catch(IOException expected){assertTrue(expected.getMessage().contains("несколько"));}
        try{new SignatureMap("Different.dll",fixture("Complex.tsv"));fail();}catch(IOException expected){}
        try{new SignatureMap("Complex.dll","A\tComplex\nF\tbad\tGrid\tx".getBytes(StandardCharsets.UTF_8));fail();}catch(IOException expected){}
    }
    @Test public void ilspyResultDialog()throws Exception{
        a.load(zip,null,false);waitUntil(()->button("3D и типы")!=null);
        byte[] text=fixture("Complex.ilspy.cs");
        java.lang.reflect.Method show=TextureActivity.class.getDeclaredMethod("showCode",String.class,boolean.class,byte[].class,String.class);
        show.setAccessible(true);show.invoke(a,"Complex.dll",false,text,"ILSpy");
        idle();shot("ilspy");assertArrayEquals(text,save(".ilspy.cs",false));
    }
    @Test public void elfSymbolsAreOptionalAndAmbiguityIsRejected()throws Exception{
        for(String abi:new String[]{"arm64-v8a","armeabi-v7a","x86","x86_64"}){
            File f=new File(a.getCacheDir(),"example.zip");
            Files.write(f.toPath(),fixture("Types-"+abi+".zip"));
            try(Catalog c=new Catalog(a.getCacheDir())){
                c.local(f);c.scan((i,j,k)->{});
                byte[] raw=Managed.read(c.scripts.get(0),UnityFile.MB);
                Il2CppIndex ii=new Il2CppIndex(raw);ii.attach(c);
                assertNull(ii.note);
                assertEquals(10,ii.declarations(ii.assemblies.get(0)).fromElf);
                c.add(new Catalog.Source("second/libil2cpp.so",null,()->null),false);
                Il2CppIndex ambiguous=new Il2CppIndex(raw);
                ambiguous.attach(c);
                assertNotNull(ambiguous.note);assertEquals(10,ambiguous.declarations(ambiguous.assemblies.get(0)).unknown);
            }
        }
    }
    @Test public void truncatedElfDoesNotReplaceMetadata()throws Exception{
        for(int n:new int[]{0,64,200}){
            try(Catalog c=new Catalog(a.getCacheDir())){
                c.add(new Catalog.Source("libil2cpp.so",null,()->new ByteArrayInputStream(new byte[n])),false);
                Il2CppIndex ii=new Il2CppIndex(fixture("31/global-metadata.dat"));
                ii.attach(c);assertNotNull(ii.note);
                Il2CppIndex.Report r=ii.declarations(ii.assemblies.get(0));
                assertEquals(0,r.unknown);assertEquals(0,r.fromElf);assertEquals(7,r.resolved);
            }
        }
    }
    private void projectMenu()throws Exception{
        File file=new File(a.getCacheDir(),"Studio.zip");
        Files.write(file.toPath(),fixture("Project31.zip"));
        a.load(file,null,false);
        waitUntil(()->button("3D и типы")!=null);
        button("3D и типы").performClick();idle();
        choose(4);shot("project-entry");clickAndWait(-3);shot("project");
    }
    @Test public void treeNavigationAndSave()throws Exception{
        projectMenu();clickAndWait(-3);choose(0);choose(0);choose(0);
        shot("project-tree");choose(2);shot("project-type");
        clickAndWait(-2);choose(3);shot("project-enum");
        String text=new String(save(".cs.txt",false),StandardCharsets.UTF_8);
        assertTrue(text.contains("enum Level"));assertTrue(text.contains("Max = 120,"));
    }
    @Test public void exportProjectAndHashLinks()throws Exception{
        projectMenu();clickAndWait(-1);shot("project-result");
        byte[] result=save(".zip",false);
        Map<String,byte[]> data=new HashMap<>();
        try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(result))){
            ZipEntry e;while((e=z.getNextEntry())!=null)data.put(e.getName(),z.readAllBytes());
        }
        assertArrayEquals(fixture("RangeMath.cs"),data.get("Sources/Local/Assets/Scripts/RangeMath.cs"));
        assertTrue(data.containsKey("Sources/Embedded/Beacon.cs"));
        assertTrue(new String(data.get("INDEX.tsv"),StandardCharsets.UTF_8).contains("Совпадение по хешу PDB"));
        assertEquals(7,data.keySet().stream().filter(s->s.contains("/Types/")).count());
    }
    @Test public void nativeExpressionsAndPropertyTables()throws Exception{
        for(String v:new String[]{"29","31"}){
            File f=new File(a.getCacheDir(),"demo.zip");
            Files.write(f.toPath(),fixture("Project"+v+".zip"));
            try(Catalog c=new Catalog(a.getCacheDir())){
                c.local(f);c.scan((i,j,k)->{});
                byte[] raw=Managed.read(c.scripts.get(0),UnityFile.MB);
                Il2CppIndex ii=new Il2CppIndex(raw);ii.attach(c);
                Il2CppIndex.Report r=ii.declarations(ii.assemblies.get(0));
                assertEquals(11,r.hints);assertEquals(4,r.parts.size());assertEquals(3,r.values);
                String text=r.text.toString();
                assertTrue(text.contains("class Counter : Atlas.Sample.BaseCounter, Atlas.Sample.IReadable"));
                assertTrue(text.contains("System.Int32 Value { get; set; }"));
                assertTrue(text.contains("Below = -1,"));
                assertTrue(text.contains("return 42;"));assertTrue(text.contains("return y + x;"));
                java.nio.ByteBuffer b=java.nio.ByteBuffer.wrap(raw).order(java.nio.ByteOrder.LITTLE_ENDIAN);
                int prop=b.getInt(8+4*8);
                b.putInt(prop+4,-1);b.putInt(prop+8,1);
                assertTrue(ii.declarations(ii.assemblies.get(0)).text.toString().contains("Value { set; }"));
                b.putInt(prop+4,0);b.putInt(prop+8,-1);
                assertTrue(ii.declarations(ii.assemblies.get(0)).text.toString().contains("Value { get; }"));
                b.putInt(prop+4,14);
                assertThrows(IOException.class,()->ii.declarations(ii.assemblies.get(0)));
                b.putInt(prop+4,0);b.putInt(b.getInt(8+16*8),101);
                int defs=b.getInt(8+19*8);b.putInt(defs+2*88+52,1);
                assertThrows(IOException.class,()->ii.declarations(ii.assemblies.get(0)));
            }
        }
    }
    @Test public void projectKeepsCopiesAndMissingSourcesSeparate()throws Exception{
        File f=new File(a.getCacheDir(),"project.zip");
        CSharpArchive bag=new CSharpArchive();
        bag.project(f,Arrays.asList(
            new Catalog.Source("Assets/Scripts/Test.cs",null,()->new ByteArrayInputStream(new byte[]{1})),
            new Catalog.Source("Assets/Scripts/test.cs",null,()->new ByteArrayInputStream(new byte[]{2})),
            new Catalog.Source("../aux.cs",null,()->new ByteArrayInputStream(new byte[]{3})),
            new Catalog.Source("=sheet.cs",null,()->new ByteArrayInputStream(new byte[]{4})),
            new Catalog.Source("Other.pdb",null,()->getClass().getResourceAsStream("/RangeRoslyn.pdb"))));
        assertEquals(1,bag.missing);assertEquals(4,bag.files);
        try(ZipFile zip=new ZipFile(f)){
            assertEquals(13,zip.size());assertEquals(1,bag.workspace.conflicts);
            assertEquals(13,zip.stream().map(e->e.getName().toLowerCase(Locale.ROOT)).distinct().count());
            assertTrue(zip.stream().noneMatch(e->e.getName().contains("..")||e.getName().startsWith("/")));
            String t=new String(zip.getInputStream(zip.getEntry("INDEX.tsv")).readAllBytes(),StandardCharsets.UTF_8);
            assertTrue(t.contains("Нет исходника"));assertTrue(t.contains("'=sheet.cs"));
        }
    }
    @Test public void armForwardBranchAndInvalidPaths(){
        int ret=0xd65f03c0;
        String[] args={"x","y"};
        assertEquals("(x == 0) ? 42 : (x + 1)",ArmExpression.read(
            new int[]{0x34000060,0x11000400,ret,0x52800540,ret},args));
        assertEquals("(x > y) ? x : y",ArmExpression.read(
            new int[]{0x6b01001f,0x5400004c,0x2a0103e0,ret},args));
        assertNull(ArmExpression.read(new int[]{0x14000000,ret},args)); // cycle
        assertNull(ArmExpression.read(new int[]{0x34000060,0x11000400,ret,0x94000001,ret},args)); // call
        assertNull(ArmExpression.read(new int[]{0x5400004c,0x2a0103e0,ret},args)); // flags
        assertNull(ArmExpression.read(new int[]{0x2a0503e0,ret},args)); // missing register
        assertNull(ArmExpression.read(new int[]{ret,0x52800540,ret},args)); // unreachable
        assertNull(ArmExpression.read(new int[]{0x11000400},args)); // truncated
        assertNull(ArmExpression.read(new int[]{0x34000080,ret},args)); // jump outside
    }
    @Test public void overloadsWithoutCppAreUnresolved()throws Exception{
        File file=new File(a.getCacheDir(),"Original.zip");
        Files.write(file.toPath(),fixture("Project31.zip"));
        try(Catalog c=new Catalog(a.getCacheDir())){
            c.local(file);c.cpp.clear();
            Il2CppIndex index=new Il2CppIndex(Managed.read(c.scripts.get(0),UnityFile.MB));index.attach(c);
            Il2CppIndex.Report r=index.declarations(index.assemblies.get(0));
            assertEquals(9,r.hints);assertTrue(r.coverage.toString().contains("Неоднозначная перегрузка"));
            assertFalse(r.code.toString().contains("Mixed"));
        }
    }
    @Test public void conflictingPrototypesAreRejected()throws Exception{
        UnitySignatures map=new UnitySignatures();
        String s="IL2CPP_METHOD_ATTR int32_t T_F_m0000000000000000000000000000000000000000 (int32_t x, const RuntimeMethod* method);\n";
        byte[] raw=(s+s.replace('0','1')).getBytes(StandardCharsets.UTF_8);
        map.load(Collections.singletonList(new Catalog.Source("A.cpp",null,()->new ByteArrayInputStream(raw))));
        assertEquals("",map.find("T_F",1));
    }
    @Test public void restoreRenamedBackupByPdbAndPreserveComments()throws Exception{
        byte[] data=fixture("RangeMath.cs"),pdb=fixture("RangeRoslyn.pdb");
        ByteArrayOutputStream source=new ByteArrayOutputStream();
        source.write("// комментарий из копии\r\n".getBytes(StandardCharsets.UTF_8));source.write(data);
        byte[] saved=source.toByteArray();
        PortableSources.Reference ref=new PortableSources(pdb).reference(0);
        java.security.MessageDigest digest=java.security.MessageDigest.getInstance(ref.digest);
        byte[] old=digest.digest(data),now=digest.digest(saved);
        int at=-1;for(int i=0;i<=pdb.length-old.length;i++)if(Arrays.equals(Arrays.copyOfRange(pdb,i,i+old.length),old)){at=i;break;}
        assertTrue(at>=0);System.arraycopy(now,0,pdb,at,now.length);
        try(Catalog c=new Catalog(a.getCacheDir())){
            c.add(new Catalog.Source("Test.pdb",null,()->new ByteArrayInputStream(pdb)),false);
            Catalog first=new Catalog(a.getCacheDir());
            first.add(new Catalog.Source("file.cs.bak",null,()->new ByteArrayInputStream(data)),false);
            c.backup(first);
            File out=new File(a.getCacheDir(),"old.zip");
            CSharpArchive miss=new CSharpArchive(null,c);miss.project(out,c.scripts);
            assertEquals(1,miss.missing);assertEquals(0,miss.workspace.files);
            Catalog extra=new Catalog(a.getCacheDir());
            extra.add(new Catalog.Source("different.cs.old",null,()->new ByteArrayInputStream(saved)),false);
            c.backup(extra);assertEquals(1,c.backups.size());
            CSharpArchive hit=new CSharpArchive(null,c);hit.project(out,c.scripts);
            assertEquals(1,hit.matched);assertEquals(1,hit.workspace.recovered);
            try(ZipFile z=new ZipFile(out)){
                ZipEntry original=z.stream().filter(e->e.getName().startsWith("UnityProject/")&&e.getName().endsWith("/RangeMath.cs")).findFirst().get();
                assertArrayEquals(saved,z.getInputStream(original).readAllBytes());
            }
        }
    }
    @Test public void standaloneProjectAndMissingGuids()throws Exception{
        assertNull(UnityWorkspace.relative("Assets/../Escape.cs"));
        assertNull(UnityWorkspace.relative("Backup/Assets/CON.txt"));
        assertNull(UnityWorkspace.relative("Assets/Folder/.hidden/Bad.cs"));
        assertFalse(UnityWorkspace.accepts("Library/Packages/name/x.asset"));
        assertFalse(UnityWorkspace.accepts("Assets/binary.exe"));
        String aGuid="1234567890abcdef1234567890abcdef",bGuid="11111111111111111111111111111111";
        try(Catalog c=new Catalog(a.getCacheDir())){
            c.add(new Catalog.Source("Assets/A.unity",null,()->new ByteArrayInputStream(
                ("a: {guid: "+aGuid+"}\nb: {guid: "+bGuid+"}\n").getBytes(StandardCharsets.UTF_8))),false);
            for(String path:new String[]{"Assets/B.mat.meta","Assets/C.mat.meta"})
                c.add(new Catalog.Source(path,null,()->new ByteArrayInputStream(("guid: "+aGuid+"\n").getBytes(StandardCharsets.UTF_8))),false);
            c.scan((x,y,z)->{});
            CSharpArchive out=new CSharpArchive(null,c);out.project(new File(a.getCacheDir(),"yaml.zip"),c.scripts);
            assertEquals(1,out.workspace.issues);assertEquals(2,out.workspace.missing);
            assertEquals(1,out.workspace.scenes);assertEquals(0,out.workspace.links);
        }
    }
    @Test public void solutionSeparatesUnknownSourceAndEstimates()throws Exception{
        assertTrue(ReviewSolution.PROJECT.contains("<EnableDefaultItems>false"));
        assertTrue(ReviewSolution.PROJECT.contains("<None Include=\"../UnityProject/"));
        assertFalse(ReviewSolution.PROJECT.contains("<Compile Include=\"../UnityProject/"));
        assertTrue(ReviewSolution.SLN.contains("Atlas.Review.csproj"));
        assertTrue(ReviewSolution.RUN.contains("count==0?2:errors==0?0:1"));
    }
    @Test public void aiRequiresAReviewBeforeSending()throws Exception{
        projectMenu();clickAndWait(-3);choose(0);choose(0);choose(0);choose(2);
        clickAndWait(-3);choose(0);
        assertFalse(dialog().getButton(-1).isEnabled());
        shot("ai-review");
        String notes=TextureActivity.aiComments("first\r\nsecond\u2028third");
        for(String s:notes.trim().split("\n"))assertTrue(s.startsWith("//"));
    }
    @Test public void generatedLoopAndCallRequireCompleteInput(){
        String[] a={"count","factor"};
        int[] loop={0x7100041f,0x52800028,0x5400010b,0x11000409,0x52800020,0x1b012000,
            0x51000529,0x7100053f,0x54ffffa8,0xd65f03c0,0x52800020,0xd65f03c0};
        assertTrue(ArmFlow.loop(loop,a).contains("remaining"));
        loop[8]=0x54ffffa1;assertNull(ArmFlow.loop(loop,a));
        int[] caller={0xa9bf7bfd,0x910003fd,0x97fffffa,0x11001c00,0xa8c17bfd,0xd65f03c0};
        Map<Long,ArmFlow.Target> targets=new HashMap<>();
        assertNull(ArmFlow.call(caller,64,a,targets));
        targets.put(48L,new ArmFlow.Target("Add",1));
        assertEquals("Add(count) + 7",ArmFlow.call(caller,64,a,targets));
        caller[4]=0;assertNull(ArmFlow.call(caller,64,a,targets));
    }
    @Test public void fallbackNamesPreserveNonemptyAndResolveCollisions(){
        assertArrayEquals(new String[]{"count","factor"},ArmFlow.names(new String[]{"arg0","arg1"},"Repeat",true));
        assertArrayEquals(new String[]{"value","minimum","maximum"},ArmFlow.names(new String[]{"","v1","param2"},"Clamp",false));
        assertArrayEquals(new String[]{"right","right2"},ArmFlow.names(new String[]{"right",""},"Sum",false));
    }
    @Test public void nestedSourceAndDebugZip()throws Exception{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(buf)){
            z.putNextEntry(new ZipEntry("Build/RangeRoslyn.pdb"));z.write(fixture("RangeRoslyn.pdb"));z.closeEntry();
            z.putNextEntry(new ZipEntry("Copy/Different.cs~"));z.write(fixture("RangeMath.cs"));z.closeEntry();
            z.putNextEntry(new ZipEntry("../Escape.cs"));z.write(new byte[]{0});z.closeEntry();
        }
        try(Catalog c=new Catalog(a.getCacheDir())){
            c.add(new Catalog.Source("Backup-sources.zip",null,()->new ByteArrayInputStream(buf.toByteArray())),false);
            assertEquals(2,c.backups.size());
            CSharpArchive out=new CSharpArchive(null,c);
            out.project(new File(a.getCacheDir(),"nested.zip"),c.scripts);
            assertEquals(1,out.matched);assertEquals(1,out.workspace.recovered);
        }
    }
    @Test public void managedTypeTree()throws Exception{
        Il2CppIndex.Report t=new SignatureMap("Complex.dll",fixture("Complex.tsv")).tree();
        assertEquals(2,t.parts.size());assertEquals("Atlas.Demo",t.parts.get(0).namespace);
        assertTrue(t.text.substring(t.parts.get(0).start,t.parts.get(0).end).contains("Total(System.Int32& value"));
    }
}
