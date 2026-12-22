package ru.atlas;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.net.Uri;
import android.util.AtomicFile;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import java.util.concurrent.*;
import okhttp3.*;

public final class Studio extends ru.tools.BackActivity {
    private final LabTools lab=new LabTools(this);
    private WebView editor, preview;
    private boolean pageReady;
    private final SharedPreferences.OnSharedPreferenceChangeListener buildListener=(p,k)->{
        if("output".equals(k)&&pageReady&&!isFinishing()&&!isDestroyed())emit("build",p.getString(k,""));
    };
    protected void onStart(){
        super.onStart();BuildReply.store(this).registerOnSharedPreferenceChangeListener(buildListener);
    }
    protected void onStop(){
        BuildReply.store(this).unregisterOnSharedPreferenceChangeListener(buildListener);super.onStop();
    }
    private AtomicFile state;
    private StudioStorage storage;
    private String selected;
    private byte[] pending;
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private final OkHttpClient http=new OkHttpClient.Builder().callTimeout(55,TimeUnit.SECONDS)
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    private static final String ORIGIN="https://studio.invalid/";
    private static final Charset UTF=StandardCharsets.UTF_8;
    static byte[] read(InputStream stream,int max)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];
        for(int n;(n=stream.read(b))!=-1;){if(n+out.size()>max)throw new IOException("Превышен лимит размера");out.write(b,0,n);}
        return out.toByteArray();
    }
    static String decode(byte[] bytes)throws IOException{
        String s=UTF.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        if(s.indexOf(0)>=0)throw new IOException("Требуется текст UTF-8");
        return s;
    }
    void emit(String type,String data){
        runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())editor.evaluateJavascript("receive("+JSONObject.quote(type)+","+JSONObject.quote(data)+")",null);});
    }
    private void background(String type,Callable<String> action){
        work.submit(()->{try{emit(type,action.call());}catch(Exception e){emit("error",e instanceof IOException&&e.getMessage()!=null?e.getMessage():"Проверьте ответ сервиса и параметры");}});
    }
    private void secure(WebView v){
        WebSettings s=v.getSettings();s.setJavaScriptEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);
        // File origins are already denied by Android for this target SDK. No file:// URLs are loaded.
        s.setBlockNetworkLoads(v!=editor);s.setGeolocationEnabled(false);v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        v.setWebViewClient(new WebViewClient(){
            public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){return true;}
            public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r){
                String u=r.getUrl().toString();
                if(w==editor&&u.startsWith(ORIGIN)){
                    String name=u.substring(ORIGIN.length());
                    if(name.matches("(index[.]html|lib[.]css|lib[.]js|studio[.]js|lab[.]js|lab[.]css|dev[.]js|typescript[.]js|style[.]css)"))
                        try{return new WebResourceResponse(name.endsWith("js")?"application/javascript":name.endsWith("css")?"text/css":"text/html","utf-8",getAssets().open("studio/"+name));}catch(IOException ignored){}
                }
                return new WebResourceResponse("text/plain","utf-8",new ByteArrayInputStream(new byte[0]));
            }
        });
    }
    public void onCreate(Bundle b){
        super.onCreate(b);
        state=new AtomicFile(new File(getFilesDir(),"studio10.json"));
        storage=new StudioStorage(new File(getFilesDir(),"studio-files"));
        selected=b==null?getIntent().getStringExtra("source"):null;
        editor=new WebView(this);secure(editor);editor.setBackgroundColor(0xff101923);
        editor.addJavascriptInterface(new Api(),"Atlas");setContentView(editor);editor.loadUrl(ORIGIN+"index.html");
    }
    protected void onPause(){if(editor!=null)editor.evaluateJavascript("if(typeof save==='function')save()",null);super.onPause();}
    public void navigateBack(){editor.evaluateJavascript("typeof back==='function' ? (back(),true) : false",r->{if(!"true".equals(r))finish();});}
    protected void onDestroy(){
        work.shutdownNow();http.dispatcher().cancelAll();editor.removeJavascriptInterface("Atlas");editor.destroy();storage.close();
        if(preview!=null)preview.destroy();super.onDestroy();
    }
    private void show(String html,boolean profile){
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        Button close=new Button(this);close.setText("←   В редактор     /     Локальный просмотр");close.setOnClickListener(v->dialog.dismiss());box.addView(close);
        WebView page=new WebView(this);preview=page;secure(page);
        page.setWebChromeClient(new WebChromeClient(){
            public boolean onConsoleMessage(ConsoleMessage m){
                emit("console",m.lineNumber()+" · "+m.message().substring(0,Math.min(1500,m.message().length())));return true;
            }
        });
        box.addView(page,new LinearLayout.LayoutParams(-1,0,1));dialog.setContentView(box);
        dialog.show();
        PreviewStats stats=profile?new PreviewStats(dialog.getWindow(),close,lab):null;
        dialog.setOnDismissListener(d->{
            if(stats!=null)emit("profile",stats.finish());
            box.removeView(page);page.destroy();preview=null;
        });
        page.loadDataWithBaseURL("https://preview.invalid/",html,"text/html","utf-8",null);
    }
    private void choose(Intent intent,int id){
        try{startActivityForResult(intent.addCategory(Intent.CATEGORY_OPENABLE),id);}
        catch(Exception ex){pending=null;emit("error","Не удалось открыть системный выбор файла");}
    }
    protected void onActivityResult(int id,int result,Intent data){
        super.onActivityResult(id,result,data);
        byte[] bytes=pending;pending=null;
        if(result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();
        if(id==5)background("project",()->StudioProjects.unpack(getContentResolver().openInputStream(uri),false));
        if(id==3)background("sqlite",()->lab.inspect(uri));
        if(id==4)background("restore",()->{try(InputStream in=getContentResolver().openInputStream(uri)){return decode(read(in,8192));}});
        if(id==1||id==6){
            Callable<InputStream> source=()->getContentResolver().openInputStream(uri);
            work.submit(()->{
                String label=uri.getLastPathSegment();
                try(android.database.Cursor c=getContentResolver().query(uri,new String[]{"_display_name"},null,null,null)){
                    if(c!=null&&c.moveToFirst())label=c.getString(0);
                }catch(RuntimeException ignored){/* Some document providers do not expose a name. */}
                String name=label;
                runOnUiThread(()->{
                    if(isFinishing()||isDestroyed())return;
                    if(id==6)selectEncoding(name,source);
                    else importLocal(name,source,null);
                });
            });
        }
        if(id==2&&bytes!=null)background("info",()->{
            try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){out.write(bytes);}return "Экспорт завершён";
        });
    }
    private void selectEncoding(String name,Callable<InputStream> source){
        if(isFinishing()||isDestroyed())return;
        String[] options=TextDocument.encodings();
        new ru.tools.FieldDialog(this).setTitle("Кодировка исходного файла")
            .setItems(options,(d,i)->importLocal(name,source,options[i]))
            .setNegativeButton("Отмена",null).show();
    }
    private void importLocal(String name,Callable<InputStream> source,String encoding){
        work.submit(()->{
            try(InputStream in=source.call()){
                emit("import",pack(name,in,encoding));
            }catch(CharacterCodingException|TextDocument.EncodingError e){
                runOnUiThread(()->selectEncoding(name,source));
            }catch(Exception e){
                emit("error","Не удалось импортировать копию. Проверьте доступ, кодировку и свободное место.");
            }
        });
    }
    String pack(String name,InputStream in)throws Exception{return pack(name,in,null);}
    String pack(String name,InputStream in,String selected)throws Exception{
        if(in==null)throw new IOException("Не удалось открыть файл");
        BufferedInputStream data=new BufferedInputStream(in);
        data.mark(8);String mark=TextDocument.signature(data);data.reset();
        String charset=mark!=null?mark:selected==null?"UTF-8":selected;
        if(!Charset.isSupported(charset))throw new IOException("Недоступная кодировка");
        if(mark!=null){
            int skip=mark.equals("UTF-8")?3:mark.startsWith("UTF-32")?4:2;
            for(int i=0;i<skip;i++)if(data.read()<0)throw new EOFException();
        }
        try(StudioStorage staging=new StudioStorage(new File(getFilesDir(),"studio-files"));
            Reader reader=new InputStreamReader(data,Charset.forName(charset).newDecoder())){
            staging.begin();
            char[] block=new char[32768];
            for(int n;(n=reader.read(block))!=-1;){
                Ops.check();
                String part=new String(block,0,n);
                if(part.indexOf(0)>=0)throw new TextDocument.EncodingError();
                staging.append(part);
            }
            return new JSONObject().put("name",name==null?"file.txt":new File(name).getName())
                .put("reference",staging.finish()).toString();
        }
    }
    private byte[] archive(JSONObject files)throws Exception{
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(ZipOutputStream z=new ZipOutputStream(out)){
            Iterator<String> names=files.keys();
            while(names.hasNext()){
                String name=names.next();
                if(!name.matches("[\\p{L}\\p{N}_. /-]+")||name.startsWith("/")||name.contains(".."))throw new IOException("Неверный путь");
                z.putNextEntry(new ZipEntry(name));z.write(files.getString(name).getBytes(UTF));z.closeEntry();
            }
            if(files.has("settings.gradle")&&files.has("app/build.gradle")){
                for(String path:new String[]{"gradlew","gradle-wrapper.jar","gradle-wrapper.properties"}){
                    try(InputStream in=getAssets().open("studio/"+path)){
                        z.putNextEntry(new ZipEntry(path.equals("gradlew")?path:"gradle/wrapper/"+path));
                        z.write(read(in,4*1024*1024));z.closeEntry();
                    }
                }
            }
        }
        return out.toByteArray();
    }
    public void onRequestPermissionsResult(int id,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(id,permissions,grants);
        if(id==511)emit("info",grants.length>0&&grants[0]==0?"Доступ разрешён. Повторите действие в меню.":"Нет доступа к Termux");
    }
    static List<String> missingLocal(Map<String,String> files){
        Set<String> missing=new TreeSet<>();
        java.util.regex.Pattern local=java.util.regex.Pattern.compile("(?i)(?:\\b(?:src|href)\\s*=\\s*|url\\(\\s*)[\"']?([^\"'?#)\\s]+)");
        for(Map.Entry<String,String> item:files.entrySet()){
            String path=item.getKey();
            if(!path.matches("(?i).*[.](html?|css|svg)$"))continue;
            java.util.regex.Matcher m=local.matcher(item.getValue());
            while(m.find()){
                String ref=m.group(1);
                if(ref.startsWith("//")||ref.contains(":"))continue;
                String dir=path.substring(0,path.lastIndexOf('/')+1);
                String resolved=java.nio.file.Paths.get(ref.startsWith("/")?ref.substring(1):dir+ref).normalize().toString();
                if(!files.containsKey(resolved))missing.add(resolved);
                if(missing.size()>=100)break;
            }
        }
        return new ArrayList<>(missing);
    }
    private void review(String name,JSONObject files,boolean dirty)throws Exception{
        Map<String,String> contents=new LinkedHashMap<>();
        for(Iterator<String> it=files.keys();it.hasNext();){
            String path=it.next();contents.put(path,files.getString(path));
        }
        String[] labels=contents.keySet().toArray(new String[0]);
        boolean[] selected=new boolean[labels.length];Arrays.fill(selected,true);
        long[] sizes=new long[labels.length];long total=0;
        for(int i=0;i<labels.length;i++){sizes[i]=contents.get(labels[i]).getBytes(UTF).length;total+=sizes[i];}
        List<String> missing=missingLocal(contents);
        long[] bytes={total};
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing())return;
            TextView summary=ru.tools.Fields.note(this,"");
            Runnable refresh=()->summary.setText("Незаписанные изменения • "+(dirty?"есть":"нет")+"\nТексты • "+bytes[0]+" Б"+
                "\nОтсутствующие ссылки HTML/CSS • "+missing.size()+(missing.isEmpty()?"":"\n"+String.join("\n",missing.subList(0,Math.min(3,missing.size())))));
            refresh.run();
            new ru.tools.FieldDialog(this).setTitle("Проверка проекта").setView(summary)
                .setMultiChoiceItems(labels,selected,(d,i,on)->{selected[i]=on;bytes[0]+=on?sizes[i]:-sizes[i];refresh.run();})
                .setNegativeButton("Отмена",null)
                .setPositiveButton("Создать ZIP",(d,n)->work.submit(()->{
                    try{
                        JSONObject subset=new JSONObject();
                        for(int i=0;i<labels.length;i++)if(selected[i])subset.put(labels[i],contents.get(labels[i]));
                        if(subset.length()==0){emit("error","Выберите файлы проекта");return;}
                        byte[] zipped=archive(subset);
                        runOnUiThread(()->{
                            if(isDestroyed()||isFinishing())return;
                            pending=zipped;
                            choose(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip").putExtra(Intent.EXTRA_TITLE,name),2);
                        });
                    }catch(Exception e){emit("error","Не удалось создать архив. Проверьте имена файлов");}
                })).show();
        });
    }
    public final class Api {
        @JavascriptInterface public String lastBuild(){
            SharedPreferences p=BuildReply.store(Studio.this);
            return p.getString("output",p.getString("pending","Результатов пока нет"));
        }
        @JavascriptInterface public void forgetBuild(){
            runOnUiThread(()->new ru.tools.FieldDialog(Studio.this).setTitle("Очистить результат?")
                .setMessage("Это удалит локальный журнал и отключит ожидание ответа. Запущенный процесс в Termux продолжит работу.")
                .setNegativeButton("Отмена",null).setPositiveButton("Очистить",(d,i)->BuildReply.reset(Studio.this)).show());
        }
        @JavascriptInterface public void arduino(String json,String board){
            work.submit(()->{try{
                if(board==null||!board.matches("[A-Za-z0-9_-]{1,32}:[A-Za-z0-9_-]{1,32}:[A-Za-z0-9_-]{1,48}"))throw new IOException("Нужен идентификатор платы, например arduino:avr:uno");
                JSONObject files=new JSONObject(json),sketch=new JSONObject();
                String main=files.getString("Sketch.ino");
                sketch.put("Sketch/Sketch.ino",main);
                for(Iterator<String> it=files.keys();it.hasNext();){
                    String k=it.next();
                    if(k.matches("[A-Za-z0-9_ -]+\\.(c|cpp|h|hpp|ino)"))sketch.put("Sketch/"+k,files.getString(k));
                }
                byte[] bytes=archive(sketch);
                runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())StudioProjects.send(Studio.this,bytes,true,board);});
            }catch(Exception e){emit("error",e instanceof IOException?e.getMessage():"В проекте нужен файл Sketch.ino");}});
        }
        @JavascriptInterface public void termux(String json,boolean build){
            work.submit(()->{try{
                byte[] zip=archive(new JSONObject(json));
                runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())StudioProjects.send(Studio.this,zip,build);});
            }catch(Exception ex){emit("error","Ошибка архива проекта");}});
        }
        @JavascriptInterface public void restoreZip(){runOnUiThread(()->choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),5));}
        @JavascriptInterface public void repo(String slug,String branch,boolean github){
            background("project",()->StudioProjects.repo(http,slug,branch,github));
        }
        @JavascriptInterface public String load(){
            try{
                String index=storage.open();
                if(!index.isEmpty())return index;
                // An existing studio10.json remains available until a complete new index is saved.
                try{return decode(state.readFully());}
                catch(FileNotFoundException e){return state.getBaseFile().exists()?"!":"";}
            }catch(Exception error){return "!";}
        }
        @JavascriptInterface public boolean beginText(){
            try{storage.begin();return true;}catch(IOException e){storage.abort();return false;}
        }
        @JavascriptInterface public boolean writeTextPart(String part){
            try{storage.append(part);return true;}catch(IOException e){storage.abort();return false;}
        }
        @JavascriptInterface public String endText(){
            try{return storage.finish();}catch(IOException e){return "";}
        }
        @JavascriptInterface public boolean openText(String id){
            try{storage.startRead(id);return true;}catch(IOException e){return false;}
        }
        @JavascriptInterface public String readTextPart(){
            try{return storage.next();}catch(IOException e){return null;}
        }
        @JavascriptInterface public boolean save(String index){
            try{return storage.commit(index);}catch(Exception e){return false;}
        }
        @JavascriptInterface public void ready(){
            pageReady=true;String path=selected;selected=null;
            if(path!=null)importLocal(path,()->new FileInputStream(path),null);
        }
        @JavascriptInterface public void preview(String html){runOnUiThread(()->show(html,false));}
        @JavascriptInterface public boolean startLab(){return getIntent().getBooleanExtra("lab",false);}
        @JavascriptInterface public String metrics(){return lab.metrics();}
        @JavascriptInterface public void events(){background("events",lab::events);}
        @JavascriptInterface public void profile(String html){runOnUiThread(()->show(html,true));}
        @JavascriptInterface public void labFile(boolean sqlite){runOnUiThread(()->choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),sqlite?3:4));}
        @JavascriptInterface public void openWithCharset(){runOnUiThread(()->choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),6));}
        @JavascriptInterface public void open(){runOnUiThread(()->choose(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),1));}
        @JavascriptInterface public void exportFile(String name,String contents,boolean zip){
            if(zip){
                runOnUiThread(()->editor.evaluateJavascript("typeof dirty!=='undefined' && dirty",value->{
                    if(isDestroyed()||isFinishing())return;
                    work.submit(()->{try{review(name,new JSONObject(contents),"true".equals(value));}
                        catch(Exception e){emit("error","Не удалось проверить состав проекта");}});
                }));
                return;
            }
            work.submit(()->{try{
                byte[] b=contents.getBytes(UTF);
                runOnUiThread(()->{pending=b;choose(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(zip?"application/zip":"text/plain").putExtra(Intent.EXTRA_TITLE,name),2);});
            }catch(Exception e){emit("error","Не удалось создать архив. Проверьте имена файлов");}});
        }
        @JavascriptInterface public void exit(String target){
            runOnUiThread(()->{
                if(target.equals("termux")){
                    Intent app=getPackageManager().getLaunchIntentForPackage("com.termux");
                    if(app==null)app=new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/termux/termux-app/releases"));
                    try{startActivity(app);}catch(Exception e){emit("error","Нет Termux или браузера");}return;
                }
                if(target.equals("ssh"))setResult(RESULT_OK);finish();
            });
        }
        @JavascriptInterface public void request(String spec){runOnUiThread(()->{try{confirm(new JSONObject(spec));}catch(Exception e){emit("error","Некорректные параметры");}});}
    }
    private static final String[] SERVICES={
        "https://openrouter.ai/api/v1/chat/completions",
        "https://api.openai.com/v1/chat/completions",
        "https://chat.immers.cloud/v1/endpoints/generate/chat/completions",
        "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions",
        "https://api.anthropic.com/v1/messages"
    };
    private void confirm(JSONObject s)throws Exception{
        String op=s.getString("op");
        boolean git=op.equals("git"),run=op.equals("run");
        int service=s.optInt("service",0);
        String url=git?s.getString("url"):run?s.getString("url")+"/submissions?base64_encoded=false&wait=true":SERVICES[service];
        HttpUrl u=HttpUrl.parse(url);
        if(u==null||!u.isHttps()||!u.username().isEmpty()||!u.password().isEmpty()||
            (git&&!u.host().equals("raw.githubusercontent.com")&&!u.host().equals("gitlab.com"))){
            emit("error","Проверьте HTTPS-адрес");return;
        }
        EditText key=new EditText(this);key.setSingleLine();key.setHint(run?"X-Auth-Token, если нужен":"Ключ API на один запрос");
        key.setInputType(129);key.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog.Builder dialog=new ru.tools.FieldDialog(this).setTitle(git?"Импорт файла":"Отправить файл?")
            .setMessage(git?u.toString():s.getString("file")+" и "+(run?"ввод программы":"ваш запрос")+" будут переданы на "+u.host()+". Возможна оплата по тарифу сервиса.");
        if(!git)dialog.setView(key);
        dialog.setNegativeButton("Отмена",null).setPositiveButton(git?"Скачать":"Отправить",(d,n)->{
            String token=key.getText().toString().trim();key.setText("");
            if(!git&&!run&&token.isEmpty()){emit("error","Нужен ключ API");return;}
            emit("info","Запрос к "+u.host()+"…");
            background(git?"import":run?"output":"ai",()->remote(s,u,token,git,run,service));
        });
        AlertDialog a=dialog.create();a.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);a.show();
    }
    static OkHttpClient aiClient(Context context,OkHttpClient normal)throws IOException{
        if(!ru.tools.AiRoute.required(context))return normal;
        android.net.Network network=ru.tools.AiRoute.vpn(context);
        if(network==null)throw new ru.tools.AiRoute.Offline();
        // Isolate this request from connections opened on an earlier network.
        return normal.newBuilder().connectionPool(new ConnectionPool(0,1,TimeUnit.SECONDS))
            .dns(host->Arrays.asList(network.getAllByName(host)))
            .socketFactory(network.getSocketFactory()).build();
    }
    private String remote(JSONObject s,HttpUrl u,String token,boolean git,boolean run,int service)throws Exception{
        Request.Builder req=new Request.Builder().url(u);
        if(!git){
            JSONObject body=new JSONObject();
            if(run){
                body.put("language_id",s.getInt("language")).put("source_code",s.getString("code")).put("stdin",s.optString("input"));
                if(!token.isEmpty())req.header("X-Auth-Token",token);
            }else{
                if(service==4)req.header("anthropic-version","2023-06-01").header("x-api-key",token);
                else req.header("Authorization","Bearer "+token);
                String prompt=s.getString("prompt")+"\n"+(s.getBoolean("edit")?"Return only the complete updated source file without Markdown.":"Explain in Russian.")+"\nFile: "+s.getString("file")+"\n"+s.getString("code");
                body.put("model",s.getString("model")).put("max_tokens",4096).put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",prompt)));
            }
            req.post(RequestBody.create(MediaType.parse("application/json"),body.toString()));
        }
        OkHttpClient client=git||run?http:aiClient(this,http);
        try(Response response=client.newCall(req.build()).execute()){
            if(!response.isSuccessful())throw new IOException("HTTP "+response.code()+" · "+u.host());
            InputStream in=response.body().byteStream();
            if(git)return pack(u.pathSegments().get(u.pathSize()-1),new ByteArrayInputStream(read(in,4*1024*1024)));
            JSONObject r=new JSONObject(decode(read(in,1048576)));
            if(run){
                StringBuilder out=new StringBuilder(r.getJSONObject("status").getString("description"));
                for(String k:new String[]{"stdout","stderr","compile_output","message"})if(!r.isNull(k))out.append("\n").append(r.getString(k));
                return out.toString();
            }
            String value=service==4?ru.tools.AiReply.blocks(r,false):ru.tools.AiReply.chat(r);
            return new JSONObject().put("id",s.getString("id")).put("file",s.getString("file")).put("original",s.getString("code")).put("value",value).put("edit",s.getBoolean("edit")).toString();
        }
    }
}
