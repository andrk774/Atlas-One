package ru.paket;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import android.os.storage.StorageManager;
import android.net.Uri;
import java.util.*;
import java.nio.file.*;
import java.io.*;
import java.util.zip.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadows.*;
import org.json.*;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class PaketChecks {
 public static class Screen extends Main{
  String message,last;
  @Override void menu(String title,String[] labels,java.util.function.IntConsumer action){if(title.equals("Состав APK"))action.accept(2);else super.menu(title,labels,action);}
  @Override <T> void job(Work<T> w,java.util.function.Consumer<T> f){try{f.accept(w.run());}catch(Exception e){throw new AssertionError(e);}}
  @Override void report(String title,String text){message=text;}
  @Override void toast(String m){last=m;}
 }
 Screen h; Workbench w; Installer i;
 org.robolectric.android.controller.ActivityController<Screen> c;
 File fixture(String n){return new File("QA102/fixtures/"+n+".apk").getAbsoluteFile();}
 File apk(String n){return new File("Android-Fixes/apk/"+n+".apk").getAbsoluteFile();}
 static final String id="ru.paket";
 @Before public void setup() throws Exception{
  c=Robolectric.buildActivity(Screen.class).setup(); h=c.get(); w=h.bench;i=new Installer(h);h.all.clear();w.hist.edit().clear().commit();
  // The Android 9 fixture was once the instrumented package. Now it is a separate app.
  PackageInfo installed=h.pm.getPackageInfo(h.getPackageName(),PackageManager.GET_PERMISSIONS);
  installed.packageName=id; installed.versionCode=6;installed.versionName="0.6";
  installed.applicationInfo=new ApplicationInfo(installed.applicationInfo);
  installed.applicationInfo.packageName=id;
  installed.applicationInfo.sourceDir=apk("Paket-0.6").getAbsolutePath();
  installed.applicationInfo.publicSourceDir=installed.applicationInfo.sourceDir;
  installed.requestedPermissions=new String[]{"android.permission.REQUEST_INSTALL_PACKAGES","android.permission.INTERNET"};
  installed.requestedPermissionsFlags=new int[2];
  com.android.apksig.ApkVerifier.Result check=new com.android.apksig.ApkVerifier.Builder(apk("Paket-0.6")).build().verify();
  assertTrue(check.isVerified());
  installed.signatures=new Signature[]{new Signature(check.getSignerCertificates().get(0).getEncoded())};
  installed.signingInfo=new SigningInfo();
  org.robolectric.shadows.ShadowSigningInfo info=org.robolectric.shadow.api.Shadow.extract(installed.signingInfo);
  info.setSignatures(installed.signatures);
  Shadows.shadowOf(h.pm).installPackage(installed);
  Main.App app=new Main.App();app.title="Тест";app.id=id;app.version="0.6";app.size=524288;h.all.add(app);
 }
 @After public void close(){if(i!=null)i.clear();if(c!=null)c.close();}
 Uri input(File f){return Uri.fromFile(f);}
 Uri output(ByteArrayOutputStream b){Uri u=Uri.parse("content://qa/result");Shadows.shadowOf(h.getContentResolver()).registerOutputStream(u,b);return u;}
 @Test public void historyAndPermissions()throws Exception{
  PackageInfo pkg=new PackageInfo();pkg.packageName="ru.abc";pkg.versionCode=5;
  pkg.requestedPermissions=new String[]{"a","z"};w.history(pkg);
  assertFalse(w.hist.contains("@log"));
  pkg.versionCode=6;pkg.requestedPermissions=new String[]{"z","b"};w.history(pkg);
  String log=w.hist.getString("@log","");assertTrue(log,log.contains("5 → 6")&&log.contains("Добавлены [b]")&&log.contains("Убраны [a]"));
  w.history(pkg);assertEquals(log,w.hist.getString("@log",""));
 }
 @Test public void manifest()throws Exception{
  String xml=Workbench.manifest(h.getResources());assertTrue(xml,xml.contains("<manifest")&&xml.contains("android.permission.REQUEST_INSTALL_PACKAGES")&&xml.contains("</manifest>"));
 }
 @Test public void resources()throws Exception{
  PackageInfo fixture=h.pm.getPackageInfo(id,PackageManager.GET_PERMISSIONS);
  fixture.applicationInfo.sourceDir=apk("Paket-0.6").getAbsolutePath();
  Shadows.shadowOf(h.pm).installPackage(fixture);
  Shadows.shadowOf(h.pm).setApplicationIcon(id,new android.graphics.drawable.ColorDrawable(0xff667788));
  w.resources(h.all.get(0));assertNull(h.last);
  AlertDialog next=ShadowAlertDialog.getLatestAlertDialog();
  String text=Shadows.shadowOf(next).getMessage().toString();
  assertTrue("paths="+text+" input="+h.pm.getApplicationInfo(id,0).sourceDir,text.contains("res/")&&text.contains("icon"));
 }
 @Test public void nativeBreakdown()throws Exception{
  String text=Workbench.breakdown(Arrays.asList(apk("Kadr-0.6")));
  assertTrue(text,text.contains(".so")&&text.contains("arm64-v8a")&&text.contains("x86")&&text.contains("Есть совпадение ABI"));
  String other=Workbench.breakdown(Arrays.asList(apk("Kadr-0.6-arm64")));
  assertTrue(other,other.contains("Нет совпадения ABI"));
  assertTrue(Workbench.breakdown(List.of(apk("Most-0.3"))).contains("Нативных библиотек нет"));
 }
 @Test public void compressedSizes()throws Exception{
  File f=File.createTempFile("test",".apk",h.getCacheDir());Random r=new Random(5);
  try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
   int n=1;for(String key:List.of("classes.dex","assets/x","resources.arsc","lib/x86/libm.so","stamp")){
    byte[] b=new byte[n++*1048576];r.nextBytes(b);z.putNextEntry(new ZipEntry(key));z.write(b);z.closeEntry();
   }
  }
  String text=Workbench.breakdown(List.of(f));int n=1;
  for(String k:List.of("DEX","Assets","Ресурсы","Библиотеки","Остальное"))
    assertTrue(text,text.contains(k+"   "+Main.mb(n++*1048576L)));
 }
 @Test public void permissions(){
  PermissionInfo permission=new PermissionInfo(); permission.name="android.permission.REQUEST_INSTALL_PACKAGES";permission.packageName="android";
  Shadows.shadowOf(h.pm).addPermissionInfo(permission);
  w.audit(0);assertTrue(h.message,h.message.contains("android.permission.REQUEST_INSTALL_PACKAGES"));
 }
 @Test public void usageGate(){
  Shadows.shadowOf(h.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),h.getPackageName(),AppOpsManager.MODE_IGNORED);
  for(int type:new int[]{1,2}){
   w.audit(type);AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
   assertTrue(d.isShowing());d.getButton(-1).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
   assertEquals(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS,Shadows.shadowOf(h).getNextStartedActivity().getAction());
  }
 }
 void grantStats(){
  Shadows.shadowOf(h.getSystemService(AppOpsManager.class)).setMode(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),h.getPackageName(),AppOpsManager.MODE_ALLOWED);
 }
 @Test public void storage()throws Exception{
  grantStats();StorageStats st=new StorageStats(); st.codeBytes=3L<<20;st.dataBytes=2L<<20;st.cacheBytes=1L<<20;
  ApplicationInfo ai=h.pm.getApplicationInfo(id,0);
  Shadows.shadowOf(h.getSystemService(StorageStatsManager.class)).addStorageStats(ai.storageUuid,id,android.os.Process.myUserHandle(),st);
  w.audit(1);for(int n=1;n<=3;n++)assertTrue(h.message,h.message.contains(Main.mb(n<<20)));
 }
 @Test public void rare(){
  grantStats();Main.App system=new Main.App();system.title="Система";system.id="android";system.system=true;h.all.add(system);
  w.audit(2);assertTrue(h.message,h.message.contains("Тест")&&!h.message.contains("Система"));
 }
 @Test public void exportList()throws Exception{
  ByteArrayOutputStream b=new ByteArrayOutputStream();w.result(34,new Intent().setData(output(b)));
  JSONArray list=new JSONArray(b.toString("UTF-8"));assertEquals(1,list.length());JSONObject a=list.getJSONObject(0);
  assertEquals(id,a.getString("package"));assertEquals(524288,a.getLong("bytes"));assertEquals("Тест",a.getString("name"));assertEquals(4,a.length());
 }
 @Test public void batchArchive()throws Exception{
  w.batch.add(id);ByteArrayOutputStream b=new ByteArrayOutputStream();w.result(33,new Intent().setData(output(b)));
  File f=Main.files(h.pm.getApplicationInfo(id,0)).get(0);
  try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(b.toByteArray()))){
    assertEquals(id+"/"+f.getName(),z.getNextEntry().getName());assertArrayEquals(Files.readAllBytes(f.toPath()),z.readAllBytes());assertNull(z.getNextEntry());
  }
 }
 @Test public void compare()throws Exception{
  // The valid comparison runs separately under Android PackageManager on Android 9.
  w.result(32,new Intent());assertEquals("Нужны два файла",h.last);
  ClipData clip=ClipData.newRawUri("1",input(apk("Most-0.3")));Intent intent=new Intent();intent.setClipData(clip);
  h.last=null;w.result(32,intent);assertEquals("Нужны два файла",h.last);
 }
 @Test public void individualAndGroups()throws Exception{
  i.stage(List.of(input(fixture("base-master")),input(fixture("base-mdpi")),input(fixture("base-x86")),input(apk("Most-0.3"))),false);
  assertEquals(2,i.queue.size());assertEquals(3,i.queue.get(0).size());assertEquals("ru.most",i.queue.get(1).get(0).pkg);
  assertTrue(i.report(i.queue.get(0)).contains("3 APK"));i.skip();assertEquals(1,i.queue.size());i.skip();assertTrue(i.queue.isEmpty());assertNull(i.temp);
 }
 @Test public void reportAndUpdate()throws Exception{
  i.stage(List.of(input(apk("Paket-0.6"))),false);
  String r=i.report(i.queue.get(0));assertTrue(r,r.contains("Установлено 6")&&r.contains("Объём")&&r.contains("Свободно")&&r.contains("запасом")&&r.contains("Добавлены"));
 }
 @Test public void apksAndApkm()throws Exception{
  for(String format:List.of(".apks",".apkm")){
   File x=File.createTempFile("set",format,h.getCacheDir());
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(x))){
    for(String name:List.of("base-master","base-mdpi","base-x86")){
     z.putNextEntry(new ZipEntry("splits/"+name+".apk"));Files.copy(fixture(name).toPath(),z);z.closeEntry();
    }
   }
   i.stage(List.of(input(x)),true);assertTrue(i.obb.isEmpty());assertEquals(1,i.queue.size());
   assertEquals(3,i.queue.get(0).size());assertTrue(i.report(i.queue.get(0)).contains("3 APK"));i.clear();
  }
 }
 @Test public void xapkAndObb()throws Exception{
   File x=File.createTempFile("game",".xapk",h.getCacheDir());
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(x))){
    z.putNextEntry(new ZipEntry("base.apk"));Files.copy(apk("Most-0.3").toPath(),z);z.closeEntry();
    z.putNextEntry(new ZipEntry("Android/obb/main.obb"));z.write(new byte[2048]);z.closeEntry();
   }
   i.stage(List.of(input(x)),true);assertEquals(1,i.obb.size());assertEquals(1,i.queue.size());
   String r=i.report(i.queue.get(0));assertTrue(r,r.contains("OBB не устанавливаются")&&r.contains("main.obb"));assertEquals(1,i.temp.list().length);
 }
 @Test public void releaseIntent(){
  w.hub.show();Dialog d=ShadowDialog.getLatestDialog();
  java.util.ArrayList<android.view.View> result=new java.util.ArrayList<>();
  d.getWindow().getDecorView().findViewsWithText(result,"Релизы",android.view.View.FIND_VIEWS_WITH_TEXT);
  assertFalse(result.isEmpty());result.get(0).performClick();assertEquals("ru.reliz.Main",Shadows.shadowOf(h).getNextStartedActivity().getComponent().getClassName());
 }
}
