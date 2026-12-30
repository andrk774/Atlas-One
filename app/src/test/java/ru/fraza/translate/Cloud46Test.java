package ru.fraza.translate;

import android.app.*;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;
import okhttp3.Request;
import okio.Buffer;
import org.json.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import static ru.fraza.translate.CloudApi46.Options;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w360dp-h760dp-port-mdpi")
public class Cloud46Test {
    @Test public void incompleteModelReplyIsNotACompletedTranslation(){
        String response="{\"choices\":[{\"message\":{\"content\":\"часть\"},\"finish_reason\":null}]}";
        assertThrows(IOException.class,()->CloudApi46.parse("model",response));
    }
    @Test public void rejectBrokenUnicodeAndNullBytesInTranslation(){
        for(String bad:new String[]{"\\ud800","\\udc00","\\u0000"})
            assertThrows(IOException.class,()->CloudApi46.parse("libre","{\"translatedText\":\"начало"+bad+"конец\"}"));
    }
    private final Context app=RuntimeEnvironment.getApplication();
    private static final String[] IDS={"google","yandex","microsoft","deepl","libre","model"};
    private static final String TOKEN="user-test-fixture";
    private static Options options(String id){
        String extra=id.equals("yandex")?"folder1":id.equals("microsoft")?"westus":id.equals("model")?"test/model":"";
        return new Options(id,id.equals("model")?"http://127.0.0.1:8080/v1":"https://example.org/api/",extra,"en ru fr");
    }
    private static String body(Request request)throws Exception{
        Buffer data=new Buffer();request.body().writeTo(data);return data.readUtf8();
    }
    @Test public void noServicesOnFreshInstallation()throws Exception{
        assertTrue(Cloud46.providers(app).isEmpty());
        assertTrue(Cloud46.allLanguages(app).isEmpty());
        for(String id:IDS){
            assertFalse(Cloud46.supports(app,id,"ru","en"));
            assertTrue(Cloud46.destination(app,id).isEmpty());
            assertThrows(IOException.class,()->Cloud46.translate(app,id,"ru","en","привет"));
        }
    }
    @Test public void explicitEndpointAndRevisionGuard()throws Exception{
        Options model=options("model");
        Cloud46.save(app,model,"",null,false);
        assertEquals(Collections.singletonList("model"),Cloud46.providers(app));
        assertEquals("http://127.0.0.1:8080/v1/chat/completions",Cloud46.destination(app,"model"));
        assertTrue(Cloud46.supports(app,"model","EN","ru"));assertFalse(Cloud46.supports(app,"model","de","ru"));
        assertEquals(3,Cloud46.allLanguages(app).size());
        String revision=Cloud46.revision(app,"model");assertFalse(revision.isEmpty());
        assertThrows(IOException.class,()->Cloud46.translate(app,"model","ru","en","hello","stale"));
        assertThrows(IOException.class,()->Cloud46.remove(app,"model","stale"));
        assertThrows(IOException.class,()->Cloud46.save(app,model,"",null,false));
        Cloud46.remove(app,"model",revision);
        assertTrue(Cloud46.providers(app).isEmpty());
    }
    @Test public void addressAndConfigurationValidation(){
        for(String url:new String[]{"http://server.net","http://127.0.0.1","http://localhost:1234","http://127.0.0.1.evil.test:80",
                "http://127.0.0.1:0","file:///foo","https://host.invalid:70000","https://user:pass@host.invalid",
                "https://test.invalid?q=key","https://test.invalid#token","https://test.invalid/v1/../v2","https://test.invalid/%2e%2e/"})
            assertThrows(IllegalArgumentException.class,()->CloudApi46.normalizeBase(url));
        assertEquals("https://host.invalid/subpath",CloudApi46.normalizeBase("https://host.invalid/subpath/"));
        assertEquals("http://127.0.0.1:80",CloudApi46.normalizeBase("http://127.0.0.1:80"));
        assertThrows(IllegalArgumentException.class,()->CloudApi46.validateKey(options("google"),""));
        assertThrows(IllegalArgumentException.class,()->CloudApi46.validateKey(options("microsoft"),"bad\nkey"));
        assertThrows(IllegalArgumentException.class,()->new Options("yandex","","",""));
        assertThrows(IllegalArgumentException.class,()->new Options("model","https://test.invalid","name","en en"));
        assertThrows(IllegalArgumentException.class,()->new Options("model","https://test.invalid","name","en bad/lang"));
    }
    @Test public void loopbackSelectedBeforeRemoteWithoutImplicitRequests()throws Exception{
        Cloud46.save(app,options("libre"),"",null,false);
        Cloud46.save(app,options("model"),"",null,false);
        assertEquals(Arrays.asList("model","libre"),Cloud46.providers(app));
        assertFalse(Cloud46.supports(app,"libre","en","ru"));
        assertTrue(Cloud46.supports(app,"model","en","ru"));
    }
    @Test public void languagesAndVariants(){
        Catalog46 g=Catalog46.seed("google",""),m=Catalog46.seed("microsoft","");
        assertEquals(194,g.all().size());assertEquals(156,m.all().size());
        assertTrue(g.supports("ru","zh_cn"));assertTrue(g.supports("iw","en"));
        assertTrue(m.supports("ja","zh-Hans"));assertTrue(m.supports("en","tlh-Piqd"));
        assertFalse(g.supports("zh-CN","zh_CN"));assertFalse(m.supports("xx","en"));
        assertEquals("pt-BR",Cloud46.canonical("PT_br"));
        assertEquals("sr-Latn",Cloud46.canonical("SR-latn"));
        assertEquals("",Cloud46.canonical("und"));
    }
    @Test public void downloadedPairsAndRoles()throws Exception{
        String libre="[{\"code\":\"en\",\"targets\":[\"ru\",\"pt-BR\"]},{\"code\":\"ru\",\"targets\":[\"pt-BR\"]}]";
        String deepl="[{\"lang\":\"de\",\"usable_as_source\":true,\"usable_as_target\":false},"+
                "{\"lang\":\"en-GB\",\"usable_as_source\":false,\"usable_as_target\":true}]";
        for(String id:new String[]{"libre","deepl"}){
            Catalog46 c=Catalog46.parse(id,id.equals("libre")?libre:deepl);
            for(Catalog46 item:Arrays.asList(c,Catalog46.parse(id,c.encode(id)))){
                String from=id.equals("libre")?"en":"de",to=id.equals("libre")?"ru":"en-GB";
                assertTrue(item.supports(from,to));assertFalse(item.supports(to,from));
            }
        }
        assertThrows(JSONException.class,()->Catalog46.parse("libre","[{\"code\":\"en\"}]"));
        assertThrows(IllegalArgumentException.class,()->Catalog46.parse("deepl","[]"));
    }
    @Test public void catalogContractsContainOnlyCodes()throws Exception{
        String[] values={"{\"data\":{\"languages\":[{\"language\":\"en\"},{\"language\":\"ru\",\"name\":\"ignored\"}]}}",
                "{\"languages\":[{\"code\":\"en\"},{\"code\":\"ru\",\"name\":\"ignored\"}]}",
                "{\"translation\":{\"en\":{},\"ru\":{\"name\":\"ignored\"}}}"};
        for(int i=0;i<3;i++){
            String id=IDS[i];
            Catalog46 c=Catalog46.parse(id,values[i]);assertTrue(c.supports("en","ru"));
            assertFalse(c.encode(id).contains("ignored"));assertEquals(c.all(),Catalog46.parse(id,c.encode(id)).all());
        }
        for(String id:IDS){
            if(id.equals("model"))continue;
            Request r=CloudApi46.catalog(options(id),TOKEN);
            assertFalse(r.url().toString().contains(TOKEN));
            if(id.equals("deepl"))assertTrue(r.url().toString().endsWith("/v3/languages?resource=translate_text"));
            if(id.equals("yandex"))assertEquals("folder1",new JSONObject(body(r)).getString("folderId"));
        }
    }
    @Test public void translationContracts()throws Exception{
        String content="Line\n<hello> \"A\" & 4";
        for(String id:IDS){
            Options o=options(id);
            Catalog46 languages=id.equals("libre")?Catalog46.parse(id,"[{\"code\":\"en\",\"targets\":[\"ru\"]}]"):
                    Catalog46.seed(id,o.modelLanguages);
            Request r=CloudApi46.translation(o,TOKEN,languages,"en","ru",content);
            assertFalse(r.url().toString().contains(TOKEN));assertEquals("POST",r.method());
            assertTrue(r.url().toString().startsWith(o.base+"/")||r.url().toString().equals(o.base));
            String result;
            if(id.equals("microsoft")){
                assertEquals(content,new JSONArray(body(r)).getJSONObject(0).getString("Text"));
                assertEquals("westus",r.header("Ocp-Apim-Subscription-Region"));
                result="[{\"translations\":[{\"text\":\"тест\"}]}]";
            }else{
                JSONObject b=new JSONObject(body(r));
                switch(id){
                    case "google":
                        assertEquals(content,b.getString("q"));assertEquals("text",b.getString("format"));
                        assertEquals(TOKEN,r.header("X-Goog-Api-Key"));
                        result="{\"data\":{\"translations\":[{\"translatedText\":\"тест\"}]}}";break;
                    case "yandex":case "deepl":
                        assertEquals(content,b.getJSONArray(id.equals("deepl")?"text":"texts").getString(0));
                        assertTrue(r.header("Authorization").contains(TOKEN));
                        result="{\"translations\":[{\"text\":\"тест\"}]}";break;
                    case "libre":
                        assertEquals(content,b.getString("q"));assertEquals(TOKEN,b.getString("api_key"));
                        result="{\"translatedText\":\"тест\"}";break;
                    default:
                        assertEquals(content,b.getJSONArray("messages").getJSONObject(1).getString("content"));
                        assertFalse(b.getBoolean("stream"));
                        result="{\"choices\":[{\"message\":{\"content\":\"тест\"},\"finish_reason\":\"stop\"}]}";
                }
            }
            assertEquals("тест",CloudApi46.parse(id,result));
            assertThrows(Exception.class,()->CloudApi46.parse(id,"{}"));
            assertThrows(IllegalArgumentException.class,()->CloudApi46.translation(o,TOKEN,languages,"en","en",content));
        }
    }
    @Test public void rejectMalformedAndEmptyResults(){
        for(String response:new String[]{"{\"translatedText\":null}","{\"translatedText\":123}","{\"translatedText\":\"  \"}"})
            assertThrows(IOException.class,()->CloudApi46.parse("libre",response));
        assertThrows(IOException.class,()->CloudApi46.parse("model","{\"choices\":[{\"message\":{\"content\":\"часть\"},\"finish_reason\":\"length\"}]}"));
        assertTrue(CloudApi46.error(302).contains("заблокирована"));
        assertTrue(CloudApi46.error(456).contains("квоту"));
    }
    @Test public void settingsRequireActionAndSecureDialog(){
        try(ActivityController<Activity> ctl=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=ctl.get();
            for(int i=0;i<IDS.length;i++){
                Cloud46.settings(a,()->fail("No changes expected"));
                AlertDialog list=ShadowAlertDialog.getLatestAlertDialog();
                assertEquals(IDS.length,list.getListView().getCount());
                Shadows.shadowOf(list).clickOnItem(i);
                AlertDialog details=ShadowAlertDialog.getLatestAlertDialog();
                assertNotSame(list,details);
                assertTrue((details.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE)!=0);
                details.cancel();
            }
            assertTrue(Cloud46.providers(a).isEmpty());
        }
    }
}
