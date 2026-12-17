package ru.atlas;
import org.junit.*;
import static org.junit.Assert.*;
import android.app.*;
import android.appwidget.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import android.content.*;
import android.net.Uri;
import android.database.MatrixCursor;
import android.provider.DocumentsContract;
import org.robolectric.*;
import org.robolectric.shadows.*;
import org.robolectric.annotation.*;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.util.function.*;
import java.net.*;
import org.apache.commons.net.ftp.*;
import com.google.zxing.*;
import com.google.zxing.common.*;
import com.google.zxing.qrcode.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class AtlasChecks {
 public static class Host extends FilesActivity {
  String answer,msg; ArrayDeque<Integer> choices=new ArrayDeque<>();
  void choose(String t,String[] n,IntConsumer a){if(!choices.isEmpty())a.accept(choices.remove());}
  void confirm(String t,String m,String ok,Runnable r){r.run();}
  void ask(String t,String s,Consumer<String> a){a.accept(answer);}
  void toast(String s){msg=s;}
  void go(File d){dir=d;}
  void progress(String n){}
  <T> void task(String title,Task<T> work,Consumer<T> done){try{done.accept(work.go());}catch(Exception ex){throw new AssertionError(ex);}}
 }
 Host h; File src; Tools t;
 org.robolectric.android.controller.ActivityController<Host> c;
 @Before public void setup()throws Exception{
  c=Robolectric.buildActivity(Host.class).setup();h=c.get();t=h.tools;
  h.dir=src=Files.createTempDirectory(h.getFilesDir().toPath(),"samples").toFile();h.settings.edit().clear().commit();
 }
 @After public void close(){if(c!=null)c.close();}
 File write(String f,String data)throws Exception{return Files.writeString(new File(src,f).toPath(),data).toFile();}
 static String text(View v){String s=v instanceof TextView?((TextView)v).getText().toString():"";if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)s+=text(g.getChildAt(i));return s;}
 String shown(){Shadows.shadowOf(Looper.getMainLooper()).idle();return text(ShadowAlertDialog.getLatestAlertDialog().getWindow().getDecorView());}
 @Test public void tabs(){h.choices.add(0);t.tabs();assertEquals(Set.of(src.getPath()),t.p.getStringSet("tabs",null));h.choices.addAll(List.of(1,1));t.tabs();assertTrue(t.p.getStringSet("tabs",null).isEmpty());}
 @Test public void sync()throws Exception{
  write("keep","a");File add=write("add","new");Sync s=new Sync();s.collect(src,0);assertEquals(2,s.total);s.tree=DocumentsContract.buildTreeDocumentUri("qa.files","home");s.cr=h.getContentResolver();
  ByteArrayOutputStream out=new ByteArrayOutputStream();Uri u=DocumentsContract.buildDocumentUriUsingTree(s.tree,"new");
  Shadows.shadowOf(s.cr).registerOutputStream(u,out);
  ShadowContentResolver.registerProviderInternal("qa.files", new ContentProvider(){
   public boolean onCreate(){return true;}
   public android.database.Cursor query(Uri u,String[] p,String a,String[] b,String o){MatrixCursor m=new MatrixCursor(p);m.addRow(new Object[]{"keep","old","text/plain"});return m;}
   public Bundle call(String method,String arg,Bundle data){assertEquals("android:createDocument",method);assertEquals("add",data.getString("_display_name")); Bundle res=new Bundle();res.putParcelable("uri",u);return res;}
   public Uri insert(Uri u,ContentValues v){throw new AssertionError();}
   public int delete(Uri u,String a,String[] b){throw new AssertionError();}
   public int update(Uri u,ContentValues v,String a,String[] b){throw new AssertionError();}
   public String getType(Uri u){return "text/plain";}
  });
  s.push(src,"home");assertEquals(1,s.count);assertArrayEquals(Files.readAllBytes(add.toPath()),out.toByteArray());
 }
 @Test public void cloud(){t.cloud();Intent i=Shadows.shadowOf(h).getNextStartedActivityForResult().intent;assertEquals(Intent.ACTION_OPEN_DOCUMENT,i.getAction());assertTrue(i.hasCategory(Intent.CATEGORY_OPENABLE));}
 @Test public void ftp()throws Exception{transfer(true);}
 @Test public void qr()throws Exception{transfer(false);}
 void transfer(boolean ftp)throws Exception{
  Lan server=new Lan();server.src=write("transfer","Hello • Тест".repeat(5000));server.ip=InetAddress.getByName("127.0.0.1");server.control=new ServerSocket(0,2,server.ip);int port=server.control.getLocalPort();
  Thread thread=new Thread(()->server.loop(ftp));thread.start();byte[] data=Files.readAllBytes(server.src.toPath());
  try{
   if(ftp){
    FTPClient client=new FTPClient();client.setDefaultTimeout(4500);client.connect(server.ip,port);
    try{assertTrue(client.login("atlas",server.token));client.enterLocalPassiveMode();assertTrue(client.setFileType(FTP.BINARY_FILE_TYPE));ByteArrayOutputStream out=new ByteArrayOutputStream();assertTrue(client.retrieveFile("download.bin",out));assertArrayEquals(data,out.toByteArray());assertTrue(client.logout());}finally{client.disconnect();}
   }else{
    String url="http://127.0.0.1:"+port+"/"+server.token;
    BitMatrix qr=new QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,512,512);
    int[] pixels=new int[512*512];for(int i=0;i<pixels.length;i++)pixels[i]=qr.get(i%512,i/512)?0xff000000:0xffffffff;
    String decoded=new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(512,512,pixels)))).getText();assertEquals(url,decoded);
    URLConnection request=URI.create(decoded).toURL().openConnection(Proxy.NO_PROXY);request.setReadTimeout(4500);
    try(InputStream in=request.getInputStream()){assertArrayEquals(data,in.readAllBytes());}
   }
  }finally{server.stop();thread.join(3000);}assertFalse(thread.isAlive());
 }
 @Test public void backup()throws Exception{
  write("a.txt","zip");File dest=Files.createTempDirectory("target").toFile();t.p.edit().putString("target",dest.getPath()).commit();h.choices.add(2);t.schedule(false);
  assertEquals(1,dest.list().length);try(ZipFile z=new ZipFile(dest.listFiles()[0])){ZipEntry e=z.stream().filter(v->v.getName().endsWith("a.txt")).findFirst().get();assertEquals("zip",new String(z.getInputStream(e).readAllBytes()));}
  h.choices.add(0);t.schedule(false);android.app.job.JobScheduler j=h.getSystemService(android.app.job.JobScheduler.class);assertNotNull(j.getPendingJob(101));h.choices.add(1);t.schedule(false);assertNull(j.getPendingJob(101));
 }
 @Test public void recover()throws Exception{
  File zip=new File(src,"input.zip");try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){for(String n:List.of("one","two")){out.putNextEntry(new ZipEntry(n));out.write(n.getBytes());out.closeEntry();}}
  t.recover(zip);assertEquals("Извлечено 2, ошибок 0",h.msg);try(var stream=Files.walk(src.toPath())){assertEquals(2,stream.filter(p->Files.isRegularFile(p)&&!p.equals(zip.toPath())).count());}
 }
 @Test public void brokenZip()throws Exception{
  File f=new File(src,"partial.zip");
  try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
   for(String name:List.of("a.txt","b.txt","c.txt")){
    byte[] data=("unique-"+name).getBytes();CRC32 crc=new CRC32();crc.update(data);
    ZipEntry e=new ZipEntry(name);e.setMethod(ZipEntry.STORED);e.setSize(data.length);e.setCompressedSize(data.length);e.setCrc(crc.getValue());
    z.putNextEntry(e);z.write(data);z.closeEntry();
   }
  }
  byte[] archive=Files.readAllBytes(f.toPath());int where=new String(archive,java.nio.charset.StandardCharsets.ISO_8859_1).indexOf("unique-b.txt");assertTrue(where>0);
  archive[where]^=1;Files.write(f.toPath(),archive);t.recover(f);
  assertEquals("Извлечено 2, ошибок 1",h.msg);assertArrayEquals(archive,Files.readAllBytes(f.toPath()));
  List<String> result=new ArrayList<>();try(var stream=Files.walk(src.toPath())){for(Path out:stream.filter(q->Files.isRegularFile(q)&&!q.equals(f.toPath())).toList())result.add(Files.readString(out));}
  Collections.sort(result);assertEquals(List.of("unique-a.txt","unique-c.txt"),result);
 }
 @Test public void hex()throws Exception{
  h.answer="FF 0a";File f=write("file.txt","original");t.hex(f);assertEquals("original",Files.readString(f.toPath()));assertArrayEquals(new byte[]{-1,10},Files.readAllBytes(src.toPath().resolve("hex-file.txt")));
  h.answer="FFF";File bad=write("invalid","");try{t.hex(bad);fail();}catch(AssertionError e){assertTrue(e.getCause() instanceof IOException);}assertFalse(new File(src,"hex-invalid").exists());
 }
 @Test public void changes(){t.p.edit().putStringSet("journalDirs",Collections.singleton(src.getAbsolutePath())).commit();t.watch();t.observers.get(0).onEvent(FileObserver.CREATE,"alpha");t.observers.get(0).onEvent(FileObserver.DELETE,"beta");String s=Journal.report(t.p);assertTrue(s,s.contains("Удалён")&&s.contains("Создан")&&s.indexOf("beta")<s.indexOf("alpha"));}
 @Test public void label(){h.choices.add(1);t.label();assertEquals("★",t.p.getString("icon"+src,""));h.choices.add(0);t.label();assertEquals("",t.p.getString("icon"+src,"-"));}
 @Test public void preview()throws Exception{t.preview(write("test.md","Абзац Ω"),0);assertTrue(shown().contains("Абзац Ω"));}
 @Test public void search()throws Exception{
  h.files.clear();h.files.add(write("book.txt","фрагмент"));h.files.add(write("skip.bin","скрыто"));h.answer="книга";t.search();
  AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
  String[] providers={"OpenRouter","OpenAI","immers.cloud","Gemini","Claude"};
  assertEquals(providers.length,d.getListView().getCount());
  for(int i=0;i<providers.length;i++)assertEquals(providers[i],d.getListView().getItemAtPosition(i).toString());
  d.getListView().performItemClick(null,0,0);String s=shown();assertTrue(s,s.contains("фрагмент")&&s.contains("книга")&&!s.contains("скрыто"));
 }
 @Test public void sort()throws Exception{
  write("a.txt","A");write("b.txt","B");write("ignore.zzz","C");new File(src,"Документы").mkdir();write("Документы/b.txt","old");
  h.choices.add(2);t.schedule(true);assertEquals("A",Files.readString(src.toPath().resolve("Документы/a.txt")));assertEquals("old",Files.readString(src.toPath().resolve("Документы/b.txt")));assertTrue(new File(src,"b.txt").exists());assertTrue(new File(src,"ignore.zzz").exists());
 }
 @Test public void widget(){t.p.edit().putString("widget",src.getPath()).commit();AppWidgetManager m=AppWidgetManager.getInstance(h);ShadowAppWidgetManager sh=Shadows.shadowOf(m);int id=sh.createWidget(FolderWidget.class,android.R.layout.simple_list_item_1);new FolderWidget().onUpdate(h,m,new int[]{id});assertTrue(text(sh.getViewFor(id)).contains(src.getName()));}
 @Test public void compare()throws Exception{write("different.txt","A");write("onlyA","x");write("same","y");h.choices.add(0);Plus.compare(h);src=h.dir=Files.createTempDirectory("second").toFile();write("different.txt","B");write("onlyB","z");write("same","y");h.choices.add(1);Plus.compare(h);String s=shown();assertTrue(s,s.contains("Изменён")&&s.contains("Только A")&&s.contains("Только Б")&&!s.contains("same"));}
 @Test public void collection()throws Exception{File f=write("file","text");h.answer="заметка";Plus.add(h,f);assertEquals("заметка",h.settings.getString("memo"+f,""));h.choices.addAll(List.of(2,2));Plus.collection(h);assertTrue(f.exists());assertTrue(h.settings.getStringSet("shelf",null).isEmpty());assertFalse(h.settings.contains("memo"+f));}
 @Test public void share()throws Exception{
  for(boolean install:new boolean[]{true,false}){File f=write("one.apks","source");Plus.send(h,List.of(f),install);Intent i=Shadows.shadowOf(h).getNextStartedActivity();assertEquals(install?"ru.paket.INSTALL_SET":"ru.most.SEND",i.getAction());assertEquals(1,i.getClipData().getItemCount());assertEquals(1,i.getFlags()&1);assertEquals("content",i.getData().getScheme());}
 }
}
