package ru.fraza.translate;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.JSONArray;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static ru.fraza.translate.Engine46.*;
import static org.junit.Assert.*;
import ru.fraza.CardBridge46;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Translator46Test {
    Context app;
    @Before public void setUp(){
        app=RuntimeEnvironment.getApplication();prefs(app).edit().clear().commit();
    }
    @Test public void allOfflineTagsHaveSizesExceptBaseEnglish(){
        assertEquals(59,local().size());
        assertEquals(233,languages(app).size());assertTrue(languages(app).containsAll(local().keySet()));
        Set<String> packs=local().keySet();
        assertTrue(packs.remove("en"));
        assertEquals(packs,sizes(app).keySet());
        for(long n:sizes(app).values())assertTrue(n>0);
        assertEquals("ru",model("ru").getLanguage());
        assertThrows(IllegalArgumentException.class,()->model("en"));
    }
    @Test public void mergedCatalogRetainsAllProviderCodesAndDirections()throws Exception{
        String[] ids={"google","microsoft","yandex","deepl"};
        List<Catalog46> catalogs=new ArrayList<>();
        Set<String> tags=new TreeSet<>(local().keySet());
        for(String id:ids){
            Catalog46 cat=Catalog46.seed(id,"");catalogs.add(cat);tags.addAll(cat.all());
        }
        assertTrue(tags.size()>=194);assertTrue(tags.contains("zh-Hant"));
        StringBuilder out=new StringBuilder("\ufeffКод;Название;ML Kit;Google Cloud;Microsoft;Яндекс;DeepL\r\n");
        for(String tag:tags){
            assertEquals(tag,code(tag));
            out.append(tag).append(";").append(name(tag)).append(";").append(local().containsKey(tag)?"да":"—");
            for(Catalog46 c:catalogs){
                boolean src=c.source(tag)!=null,dst=c.target(tag)!=null;
                out.append(";").append(src&&dst?"да":dst?"только перевод":src?"только источник":"—");
            }
            out.append("\r\n");
        }
        String dir=System.getenv("SCREENSHOTS");
        if(dir!=null)java.nio.file.Files.write(new File(dir,"languages46.csv").toPath(),out.toString().getBytes("UTF-8"));
    }
    @Test public void routeHonorsPrivacyAndNoSubstitution(){
        List<String> providers=Arrays.asList("local-server","provider");
        assertEquals(TERMS,pick(AUTO,true,true,providers));
        assertEquals(LOCAL,pick(AUTO,false,true,providers));
        assertEquals("",pick(LOCAL,false,false,providers));
        assertEquals("local-server",pick(AUTO,false,false,providers));
        assertEquals("provider",pick("provider",false,true,providers));
        assertEquals("",pick("missing",false,true,providers));
        assertEquals("",pick(AUTO,false,false,Collections.emptyList()));
    }
    @Test public void localManagerLoadsAndEnglishNeedsNoDownload()throws Exception{
        // Robolectric does not start manifest content providers unless explicitly requested.
        Robolectric.setupContentProvider(com.google.mlkit.common.internal.MlKitInitProvider.class);
        java.util.concurrent.FutureTask<Set<String>> task=new java.util.concurrent.FutureTask<>(Engine46::installed);
        new Thread(task).start();
        for(int i=0;!task.isDone()&&i<750;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(20);
        }
        Set<String> have=task.get(20,java.util.concurrent.TimeUnit.SECONDS);
        assertTrue(have.contains("en"));
        assertFalse(have.contains("ru"));
        assertTrue(TranslatorActivity.ocrSupported("ru"));assertTrue(TranslatorActivity.ocrSupported("en"));
    }
    @Test public void cancelRecognitionRetainsOriginal()throws Exception{
        Intent i=new Intent(app,TranslatorActivity.class).putExtra("text","Keep me");
        try(ActivityController<TranslatorActivity> ctl=Robolectric.buildActivity(TranslatorActivity.class,i).setup()){
            TranslatorActivity a=ctl.get();View root=a.findViewById(android.R.id.content);
            find(root,"Диалог").performClick();find(root,"Говорить").performClick();
            AlertDialog prompt=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
            prompt.getButton(DialogInterface.BUTTON_POSITIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
            org.robolectric.shadows.ShadowActivity.IntentForResult started=Shadows.shadowOf(a).getNextStartedActivityForResult();
            assertEquals("ru",started.intent.getStringExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE));
            assertTrue(started.intent.getBooleanExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE,false));
            a.onActivityResult(started.requestCode,Activity.RESULT_CANCELED,null);
            assertNotNull(find(root,"Keep me"));
        }
    }
    @Test public void ambiguousInputsNeedHumanSelection(){
        assertEquals("",confident("1234 567!!!","en"));assertEquals("",confident("Oui","fr"));
        assertEquals("",confident("ambiguous","und"));assertEquals("he",confident("שלום","iw"));
        assertEquals("ru",confident("Привет","ru"));assertEquals("zh-Hant",confident("一二三四","zh-hant"));
    }
    @Test public void glossaryUsesLongestMatchAndRejectsBrokenMarkers()throws Exception{
        Glossary g=new Glossary(app,"en","ru");
        g.entries.put("One","Один");g.entries.put("Atlas One","Атлас One");g.entries.put("C++","Си++");g.store(app);
        Glossary loaded=new Glossary(app,"en","ru");
        String in="Atlas One, One (C++), OneTwo";String masked=loaded.mask(in);
        assertTrue(masked.contains("OneTwo"));assertFalse(masked.contains("Atlas"));
        assertEquals("Атлас One, Один (Си++), OneTwo",loaded.restore(masked,masked));
        assertThrows(Failure.class,()->loaded.restore(masked,"lost"));
        assertThrows(Failure.class,()->loaded.mask("ATX46"));
        assertTrue(new Glossary(app,"ru","en").entries.isEmpty());
    }
    @Test public void actualBatchWithNoNetworkOrModels()throws Exception{
        Glossary g=new Glossary(app,"en","ru");
        g.entries.put("Hello","Привет");g.entries.put("World","Мир");g.store(app);
        Plan p=plan(app,Arrays.asList("Hello","World"),"en","ru",AUTO);
        assertFalse(p.remote());assertTrue(p.send.isEmpty());assertEquals(TERMS,p.engine);
        ArrayList<Integer> progress=new ArrayList<>();
        assertEquals(Arrays.asList("Привет","Мир"),Engine46.run(app,p,false,progress::add));
        assertEquals(Arrays.asList(1,2),progress);
        assertThrows(Failure.class,()->plan(app,p.rows,"en","en",LOCAL));
    }
    @Test public void limitsAndSelection(){
        assertTrue(validRows(Collections.nCopies(100,"hello")));
        assertFalse(validRows(Collections.nCopies(101,"x")));
        assertFalse(validRows(Arrays.asList("x"," ")));
        String big=String.join("",Collections.nCopies(3500,"x"));
        assertTrue(validRows(Arrays.asList(big)));assertFalse(validRows(Arrays.asList(big+"x")));
        assertFalse(validRows(Collections.nCopies(5,big)));
        Intent external=new Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT," chosen ").putExtra(Intent.EXTRA_TEXT,"rest").putExtra("engine","network");
        assertEquals("chosen",TranslateShare46.plain(external));
        assertEquals("rest",TranslateShare46.plain(external.setAction(Intent.ACTION_SEND)));
        assertEquals("",TranslateShare46.plain(external.setType("image/png")));
        assertEquals("",TranslateShare46.plain(external.setType("text/plain").putExtra(Intent.EXTRA_TEXT,big+"x")));
        assertEquals("",TranslateShare46.plain(external.setAction(Intent.ACTION_VIEW)));
    }
    static TextView find(View v,String name){
        if(v instanceof TextView&&name.contentEquals(((TextView)v).getText()))return (TextView)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            TextView match=find(((ViewGroup)v).getChildAt(i),name);if(match!=null)return match;
        }
        return null;
    }
    static void shot(View root,String name)throws Exception{
        String out=System.getenv("SCREENSHOTS");if(out==null)return;
        root.measure(View.MeasureSpec.makeMeasureSpec(392,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(820,View.MeasureSpec.EXACTLY));
        root.layout(0,0,392,820);Bitmap b=Bitmap.createBitmap(392,820,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));
        try(FileOutputStream f=new FileOutputStream(new File(out,"translation-"+name+".png"))){b.compress(Bitmap.CompressFormat.PNG,100,f);}
        b.recycle();
    }
    private static void waitFor(View root,String text)throws Exception{
        for(int i=0;i<120;i++){
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            if(find(root,text)!=null)return;
            Thread.sleep(25);
        }
        fail("No output: "+text);
    }
    @Test public void translateEditSwapClearAndTools()throws Exception{
        String en="Where is the nearest station?",ru="Где ближайшая станция?";
        Glossary g=new Glossary(app,"en","ru");g.entries.put(en,ru);g.store(app);
        Intent intent=new Intent(app,TranslatorActivity.class).putExtra("text",en);
        try(ActivityController<TranslatorActivity> ctl=Robolectric.buildActivity(TranslatorActivity.class,intent).setup()){
            Activity a=ctl.get();View root=a.findViewById(android.R.id.content);
            assertTrue((a.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
            find(root,"Перевести").performClick();waitFor(root,ru);
            assertFalse(prefs(a).contains("history"));
            shot(root,"text");find(root,"Диалог").performClick();
            assertEquals(180,find(root,ru).getRotation(),.01);shot(root,"dialog");
            find(root,"Текст").performClick();find(root,"⇄").performClick();
            assertNotNull(find(root,en));assertNotNull(find(root,ru));
            assertEquals("ru",prefs(a).getString("from",""));
            ((EditText)find(root,ru)).setText("Другой текст");assertNull(find(root,en));
            find(root,"Очистить").performClick();assertNull(find(root,"Другой текст"));
            find(root,"Ещё").performClick();shot(root,"tools");
        }
    }
    @Test public void batchReturnsOnlyAfterConfirmation()throws Exception{
        Glossary g=new Glossary(app,"en","ru");g.entries.put("First","Первый");g.entries.put("Last","Последний");g.store(app);
        Intent i=new Intent(app,TranslatorActivity.class).putStringArrayListExtra("rows",new ArrayList<>(Arrays.asList("First","Last")));
        try(ActivityController<TranslatorActivity> ctl=Robolectric.buildActivity(TranslatorActivity.class,i).setup()){
            Activity a=ctl.get();View root=a.findViewById(android.R.id.content);
            assertFalse(find(root,"Применить переводы").isEnabled());find(root,"Перевести").performClick();
            waitFor(root,"Первый\nПоследний");assertFalse(a.isFinishing());
            find(root,"Применить переводы").performClick();assertTrue(a.isFinishing());
            assertEquals(Activity.RESULT_OK,Shadows.shadowOf(a).getResultCode());
            assertEquals(Arrays.asList("Первый","Последний"),Shadows.shadowOf(a).getResultIntent().getStringArrayListExtra("translations"));
        }
    }
    @Test public void cardsKeepSourceAndAvoidDuplicate()throws Exception{
        try(ActivityController<Activity> ctl=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=ctl.get();
            assertTrue(CardBridge46.save(a,"Hello","Привет","video",4200,"",3,2,"en","ru"));
            assertFalse(CardBridge46.save(a," Hello ","Привет","video",4200,"",3,2,"en","ru"));
            int count=0;
            for(Map.Entry<String,?> entry:a.getSharedPreferences("data.fraza",0).getAll().entrySet()){
                if(!entry.getKey().startsWith("card"))continue;
                JSONArray row=new JSONArray((String)entry.getValue());count++;
                assertEquals(4200,row.getLong(2));assertEquals("video",row.getString(3));
                assertEquals(3,row.getInt(5));assertEquals(2,row.getInt(6));
            }
            assertEquals(1,count);
            assertTrue(CardBridge46.save(a,"C++","Язык","",0,"",0,0,"en","ru","Курс"));
            assertTrue(CardBridge46.save(a,"C","Язык","",0,"",0,0,"en","ru","Курс"));
        }
    }
}
