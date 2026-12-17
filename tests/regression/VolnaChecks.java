package ru.volna;
import android.app.*;
import android.content.*;
import android.os.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.database.MatrixCursor;
import android.view.*;
import android.widget.*;
import android.speech.tts.TextToSpeech;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.concurrent.*;
import org.videolan.libvlc.MediaPlayer;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.LEGACY)
public class VolnaChecks {
 public static class Host extends Home{
  String info,link;
  void hint(String s){info=s;}void refresh(){}
  void choose(String t,String[] choices,IntConsumer fn){fn.accept(0);}
  void launch(Playlist.Item x,List<Playlist.Item> list,boolean live){link=x.url;}
 }
 public static class ScreenPlayer extends Player {
  int restarts;long step;boolean enabled;String info;
  Queue<Integer> picks=new ArrayDeque<>();
  void choose(String t,String[] choices,IntConsumer fn){fn.accept(picks.remove());}
  void hint(String s){info=s;}void controls(boolean flag){enabled=flag;}
  void restart(){restarts++;}void jump(long d){step=d;}
 }
 Host h;ScreenPlayer p;Broadcast b;
 @Before public void setUp(){
  h=Robolectric.buildActivity(Host.class).get();p=Robolectric.buildActivity(ScreenPlayer.class).get();h.prefs().edit().clear().commit();Dvr.active.clear();
  b=new Broadcast(h);p.player=new MediaPlayer();p.uri=Uri.parse("https://video.example/test");p.lyric=new TextView(p);p.status=new TextView(p);p.panel=new Controls(p);p.voice=new Voice(p);
 }
 @After public void clear(){Dvr.active.clear();}
 static void until(BooleanSupplier check)throws Exception{for(int i=0;i<240;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(check.getAsBoolean())return;Thread.sleep(15);}fail("Timed out");}
 @Test public void repeat(){p.extra.a=200;p.extra.b=500;p.extra.tick(499);assertEquals(0,p.player.time);p.extra.tick(500);assertEquals(200,p.player.time);p.player.time=0;p.player.seek=false;p.extra.tick(700);assertEquals(0,p.player.time);}
 @Test public void delay(){p.prefs().edit().putInt("delayA",40).putInt("delayB",-210).commit();p.extra.route="A";p.extra.apply();assertEquals(40000,p.player.delay);p.extra.route="B";p.extra.apply();assertEquals(-210000,p.player.delay);assertNotNull(p.extra.output());}
 @Test public void dual(){p.player.playing=false;p.panel.captions.lines.put(10L,"перевод");p.extra.original.lines.put(10L,"original");p.picks.add(3);p.extra.menu();p.panel.tick(11,500);assertEquals("original\nперевод",p.lyric.getText());p.extra.original.lines.put(10L,"перевод");p.panel.tick(12,500);assertEquals("перевод",p.lyric.getText());}
 @Test public void weak(){p.picks.addAll(List.of(5,1,5,0));p.extra.menu();assertTrue(p.flag("slow"));p.extra.menu();assertFalse(p.flag("slow"));assertEquals(2,p.restarts);}
 @Test public void sports(){Guide.Show show=new Guide.Show(500,8500,"Winner");assertTrue(Extras.line(h,show).contains("Winner"));h.prefs().edit().putBoolean("sports",true).commit();assertFalse(Extras.line(h,show).contains("Winner"));}
 @Test public void fallback()throws Exception{
  p.live=true;p.prefs().edit().putString("alt:"+p.uri,"https://alt.example/live").commit();
  var listener=Arrays.stream(Player.class.getDeclaredMethods()).filter(m->m.getName().contains("lambda$onCreate")&&Arrays.equals(m.getParameterTypes(),new Class[]{MediaPlayer.Event.class})).findFirst().get();
  listener.setAccessible(true);listener.invoke(p,new MediaPlayer.Event(266));assertEquals("https://alt.example/live",p.getIntent().getStringExtra("url"));assertTrue(p.getIntent().getBooleanExtra("backup",false));
  listener.invoke(p,new MediaPlayer.Event(266));assertEquals(1,p.restarts);assertTrue(p.ended);
 }
 @Test public void remote(){p.toggle=new TextView(p);p.top=new LinearLayout(p);p.top.setVisibility(View.GONE);int[] clicks={0};p.toggle.setOnClickListener(v->clicks[0]++);
  for(int k:new int[]{KeyEvent.KEYCODE_MEDIA_PLAY,KeyEvent.KEYCODE_MEDIA_PAUSE,KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,KeyEvent.KEYCODE_DPAD_CENTER})assertTrue(p.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,k)));
  assertEquals(2,clicks[0]);assertEquals(10000,p.step);assertTrue(p.enabled);
 }
 @Test public void sound(){p.prefs().edit().putString("sound","space").putString("eq","[-99,4,100]").commit();List<String> opt=new ArrayList<>();Audio a=new Audio(p,opt);assertTrue(opt.contains("--audio-filter=spatializer"));a.load();assertArrayEquals(new float[]{-20,4,20},a.eq.amp,0);}
 @Test public void speech(){
  TextToSpeech t=new TextToSpeech(p,code->{});p.voice.speaker=t;p.voice.ready=true;p.voice.tick(10,"Привет");assertEquals("Привет",Shadows.shadowOf(t).getLastSpokenText());p.player.playing=false;p.voice.tick(15,"Пауза");assertEquals("Привет",p.voice.last);p.voice.closeTts();assertNull(p.voice.speaker);
 }
 @Test public void subtitles()throws Exception{
  p.getIntent().putExtra("title","Film.mp4");Uri tree=DocumentsContract.buildTreeDocumentUri("subs","folder");
  ShadowContentResolver.registerProviderInternal("subs",new ContentProvider(){
   public boolean onCreate(){return true;}
   public android.database.Cursor query(Uri u,String[] projection,String a,String[] b,String c){MatrixCursor m=new MatrixCursor(projection);m.addRow(new Object[]{"ignore","Film2.srt"});m.addRow(new Object[]{"yes","film.RU.srt"});return m;}
   public String getType(Uri u){return null;}
   public Uri insert(Uri u,ContentValues v){return null;}public int delete(Uri u,String a,String[] b){return 0;}public int update(Uri u,ContentValues v,String a,String[] b){return 0;}
  });
  Shadows.shadowOf(p.getContentResolver()).registerInputStream(DocumentsContract.buildDocumentUriUsingTree(tree,"yes"),new ByteArrayInputStream("1\n00:00:01,000 --> 00:00:02,000\nСцена\n".getBytes()));
  p.panel.read(tree,true);until(()->p.info!=null);assertEquals(p.info,"Сцена",p.panel.captions.current(1100));
 }
 @Test public void positions()throws Exception{
  String key="position:https://example.org/clip";h.prefs().edit().putLong(key,9912).putString("other","skip").commit();
  File f=new File(h.getCacheDir(),"positions.json");Intent data=new Intent().setData(Uri.fromFile(f));assertTrue(b.result(727,-1,data));until(()->h.info!=null);
  String s=Files.readString(f.toPath());assertFalse(s.contains("example.org"));assertFalse(s.contains("other"));h.info=null;h.prefs().edit().clear().commit();
  assertTrue(b.result(728,-1,data));until(()->h.info!=null);assertEquals(9912,h.prefs().getLong("import:"+Broadcast.hash(key),-1));
 }
 static class Catalog extends Broadcast{
  Catalog(Home h){super(h);}
  byte[] get(String url)throws Exception{
   if(url.contains("itunes.apple"))return "{'results':[{'trackName':'QA','longDescription':'Описание','artworkUrl100':'https://example.org/100x100'}]}".getBytes();
   if(url.endsWith("/400x400"))return Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=");
   if(url.contains("radio-browser"))return "[{'name':'Test','url_resolved':'https://example.org/stream'}]".getBytes();
   throw new IOException();
  }
 }
 @Test public void movie()throws Exception{new Catalog(h).movie("QA");until(()->ShadowAlertDialog.getLatestAlertDialog()!=null);AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertEquals("Описание",Shadows.shadowOf(d).getMessage());assertNotNull(((ImageView)Shadows.shadowOf(d).getView()).getDrawable());d.dismiss();}
 @Test public void radio()throws Exception{new Catalog(h).radio("test");until(()->h.link!=null);assertEquals("https://example.org/stream",h.link);}
 static class Source implements AutoCloseable{
  final ServerSocket sock;final Thread thread;String url;
  Source(byte[] data)throws Exception{
   sock=new ServerSocket(0,3,InetAddress.getByName("127.0.0.1"));url="http://127.0.0.1:"+sock.getLocalPort()+"/test.ts";
   thread=new Thread(()->{try(Socket s=sock.accept()){
    s.setSoTimeout(3500);BufferedReader r=new BufferedReader(new InputStreamReader(s.getInputStream()));while(!r.readLine().isEmpty()){}
    OutputStream out=s.getOutputStream();out.write(("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Length: "+data.length+"\r\n\r\n").getBytes());out.write(data);
   }catch(IOException ignored){}});thread.setDaemon(true);thread.start();
  }
  public void close()throws Exception{sock.close();thread.join(4000);}
 }
 @Test public void channel()throws Exception{
  for(int n:new int[]{1,0})try(Source src=new Source(new byte[n])){b.check(new Playlist.Item("Demo",src.url,"News"));until(()->h.prefs().contains("health:"+src.url));assertEquals(n==1?"Есть данные":"Нет ответа",h.info);}
 }
 @Test public void buffer()throws Exception{
  Dvr d=Robolectric.buildService(Dvr.class).create().get();
  for(boolean valid:new boolean[]{true,false}){byte[] data=new byte[188*3];if(valid)data[0]=data[188]=data[376]=71;
   try(Source src=new Source(data)){File f=new File(d.getCacheDir(),"data"+valid);Dvr.active.put(src.url,f);d.buffer(src.url,f);assertEquals(valid,f.exists());if(valid)assertArrayEquals(data,Files.readAllBytes(f.toPath()));Shadows.shadowOf(Looper.getMainLooper()).idle();assertTrue(Dvr.active.isEmpty());}
  }
 }
 @Test public void dvr()throws Exception{
  var ctrl=Robolectric.buildService(Dvr.class).create();Dvr d=ctrl.get();
  try(Source src=new Source(new byte[564])){
   for(String name:List.of("a","b"))Dvr.active.put(name,d.getCacheDir());
   Intent i=new Intent().putExtra("url",src.url).putExtra("dir",d.getCacheDir().getPath()).putExtra("shift",true);d.onStartCommand(i,0,1);
   assertEquals(3,Dvr.active.size());assertTrue(d.wake.isHeld());assertEquals(93,Shadows.shadowOf(d).getLastForegroundNotificationId());
   d.onStartCommand(new Intent(i).putExtra("url",src.url+"2"),0,2);assertEquals(3,Dvr.active.size());d.onStartCommand(i,0,3);assertEquals(2,Dvr.active.size());
  }finally{ctrl.destroy();}assertFalse(d.wake.isHeld());assertTrue(Dvr.active.isEmpty());
 }
}
