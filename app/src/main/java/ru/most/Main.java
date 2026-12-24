package ru.most;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.*;
import android.security.keystore.*;
import android.provider.DocumentsContract;
import android.database.Cursor;
import java.io.*;
import java.util.*;
import java.net.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.concurrent.*;
import javax.net.ssl.*;
import java.util.zip.*;
public class Main extends Desk {
    volatile SSLServerSocket server;
    volatile int transferId;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private long invitationEnds;
    private final Runnable expire=()->close();
    static final class Approval {
        final int job;
        final CountDownLatch gate=new CountDownLatch(1);
        private boolean approved,closed;
        Approval(int id){job=id;}
        synchronized void approve(int current){
            if(!closed&&job==current)approved=true;
            gate.countDown();
        }
        synchronized void revoke(){closed=true;approved=false;gate.countDown();}
        synchronized boolean accepted(int current){return job==current&&!closed&&approved;}
    }
    private Approval decision;
    volatile Socket active;volatile boolean sending,busy;
    File pack,partial;String address;AlertDialog pending;volatile Exception lastFailure;volatile long sentOffset;
    volatile int packing;
    void status(int job,String msg){
        runOnUiThread(()->{if(job==transferId&&!isFinishing()&&!isDestroyed())info.setText(msg);});
    }
    Transfer.Progress meter(int job,String name){
        Transfer.Estimate estimate=new Transfer.Estimate();
        Runnable idle=()->{if(job==transferId&&(busy||sending)&&info.getText().toString().startsWith(name+" • "))status(job,name+" • ожидание данных");};
        return (n,total)->{
            timer.removeCallbacks(idle);
            status(job,name+" • "+(total==0?100:n*100/total)+"%"+estimate.sample(SystemClock.elapsedRealtime(),n,total)+"\n"+n+" / "+total+" байт");
            if(n<total)timer.postDelayed(idle,6000);
        };
    }
    @Override void onQueueFull(){
        busy=false;
        info.setText("Операция не началась. Подождите завершения текущих задач и повторите.");
    }
    private boolean securedHere;
    void showPairing(String message){
        int flag=android.view.WindowManager.LayoutParams.FLAG_SECURE;
        if((getWindow().getAttributes().flags&flag)==0){
            getWindow().addFlags(flag);securedHere=true;
        }
        info.setText(message);
    }
    String summary(){
        return sending?"Идёт передача. Код подключения показан на главном экране.":info.getText().toString();
    }
    private Nearby nearby;
    void joinPrompt(){joinPrompt("");}
    void joinPrompt(String endpoint){
        if(busy||sending){say("Сначала завершите текущую передачу");return;}
        if(isFinishing()||isDestroyed())return;
        android.widget.EditText field=new android.widget.EditText(this);
        field.setTag("joinCode");field.setMinHeight(dp(48));
        field.setHint("Адрес, отпечаток и PIN через пробел");
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                |android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        if(!endpoint.isEmpty()){
            field.setText(endpoint+" ");field.setSelection(field.length());
        }
        field.setMaxLines(5);field.setSaveEnabled(false);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(field.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle(endpoint.isEmpty()?"Подключение":"Введите отпечаток и PIN с экрана отправителя").setView(field)
            .setNeutralButton("Тест 2 МиБ",null).setNegativeButton("Отмена",null).setPositiveButton("Принять",null).create();
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d->field.getText().clear());
        dialog.show();
        dialog.getButton(-3).setOnClickListener(v->{
            String value=field.getText().toString().trim();
            if(value.isEmpty()){field.setError("Введите данные подключения");return;}
            dialog.dismiss();
            confirm("Запросить проверку скорости? После разрешения отправителя будут приняты 2 МиБ тестовых данных без файлов.",()->{
                if(!busy&&!sending)receive(value,false,true);
            });
        });
        dialog.getButton(-1).setOnClickListener(v->{
            String value=field.getText().toString().trim();
            if(value.isEmpty()){field.setError("Введите данные подключения");return;}
            dialog.dismiss();
            if(!busy&&!sending&&!isFinishing()&&!isDestroyed())receive(value);
        });
    }
    void init(){
        pack=new File(getFilesDir(),"out.zip");partial=new File(getFilesDir(),"in.part");
        info.setText("Подключите оба устройства к одной сети Wi-Fi и сверьте код лично. Во время передачи оставьте приложение открытым.");
        key(ru.atlas.one.R.drawable.atlas_transfer,"Сверить и синхронизировать папки",()->startActivity(new android.content.Intent(this,ru.atlas.one.DocumentsPage.class).putExtra("task","sync")));
        key(ru.atlas.one.R.drawable.atlas_wifi,"Обмен папками по Wi-Fi",()->menu("Двусторонний обмен",new String[]{
            "Предложить папку другому телефону","Принять или продолжить по коду","Сравнить полученное с папкой"},choice->{
                if(busy||sending){say("Сначала завершите текущую передачу");return;}
                if(choice==0)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),2);
                if(choice==1)joinPrompt();
                if(choice==2){
                    if(!partial.isFile()||get("tag").isEmpty()){say("Сначала примите папку по коду");return;}
                    startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),4);
                }
            }));
        key(ru.atlas.one.R.drawable.drop_up,"Отправить файлы",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),1));
        key(ru.atlas.one.R.drawable.bt_folder,"Отправить папку",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),2));
        key(ru.atlas.one.R.drawable.drop_download,"Принять или продолжить",this::joinPrompt);
        nearby=new Nearby(this);
        key(ru.atlas.one.R.drawable.atlas_wifi,"Устройства рядом · поиск или видимость",nearby::open);
        key(ru.atlas.one.R.drawable.bt_pause,"Остановить передачу",this::close);
        key(ru.atlas.one.R.drawable.bt_clock,"Новый код для прежнего ZIP",()->{
            if(busy||sending){say("Сначала остановите текущую передачу");return;}
            String expected=get("outHash");
            if(expected.isEmpty()||!pack.isFile()){say("Подготовьте архив для отправки");return;}
            confirm("Снова предложить прежний ZIP ("+pack.length()+" байт)? Получатель сможет продолжить с места обрыва. Ещё раз подтвердите его подключение.",()->{
                if(busy||sending)return;
                int job=++transferId;busy=true;info.setText("Проверяю прежний архив…");
                work(()->{try{return serve(job,expected);}finally{busy=false;}},message->{if(job==transferId&&sending)showPairing(message);});
            });
        });
        key(ru.atlas.one.R.drawable.bt_clock,"Состояние и очередь",()->show("Передача",summary()+"\n\nПринято на диск • "+partial.length()+" байт\nАрхив отправителя • "+pack.length()+" байт\n\nДля продолжения используйте «Принять или продолжить» и повторно подтвердите передачу у отправителя."));
        if(new File(getFilesDir(),"incoming.part").length()>0)info.append("\nЕсть прерванная передача. Для продолжения введите код отправителя.");
        if(partial.length()>0)info.append("\nЕсть загруженные данные • "+partial.length()+" байт. Сохраните ZIP или продолжите приём.");
        key(ru.atlas.one.R.drawable.drop_layers,"Сравнить и извлечь полученные файлы",()->{
            if(!busy&&!sending)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),4);
        });
        key(ru.atlas.one.R.drawable.atlas_disk,"Сохранить полученный ZIP повторно",()->{
            if(busy||sending)return;
            work(()->partial.isFile()&&digest(partial).equals(get("tag")),ok->{
                if(ok)save("Most.zip","application/zip",3);else say("Нет полной копии. Продолжите передачу");
            });
        });
        key(ru.atlas.one.R.drawable.one_clear,"Удалить временные копии",()->confirm("Удалить ZIP и прерванную загрузку?",()->{
            if(!busy&&!sending){
                if((pack.exists()&&!pack.delete())||(partial.exists()&&!partial.delete())){say("Не удалось удалить все файлы");return;}
                File pendingZip=new File(getFilesDir(),"incoming.part");
                if(pendingZip.exists()&&!pendingZip.delete()){say("Осталась неполная загрузка");return;}
                prefs.edit().remove("tag").remove("checkpoint").remove("incomingTag").remove("incomingPoint").apply();say("Копии удалены");
            }
        }));
        key(ru.atlas.one.R.drawable.drop_up,"Предложить только пропущенные документы",()->{
            Set<String> skipped=prefs.getStringSet("skipped",Collections.emptySet());
            if(skipped.isEmpty()||!get("skippedHash").equals(get("tag"))){say("Нет пропущенных документов последнего ZIP");return;}
            confirm("Собрать новый ZIP из полученных, но не сохранённых документов?\n"+String.join("\n",skipped),()->prepare(5,new Intent()));
        });
        key(ru.atlas.one.R.drawable.bt_clock,"Квитанция последней передачи",()->show("Квитанция",get("receipt").isEmpty()?"Завершённых передач нет":get("receipt")));
        Intent launch=getIntent();
        ComponentName component=launch.getComponent();
        if(component!=null&&"ru.most.ReceiveShare".equals(component.getClassName())){
            try{
                Intent selected=externalSelection(launch);
                if(selected==null)throw new SecurityException();
                onActivityResult(1,RESULT_OK,selected);
            }catch(RuntimeException invalid){say("Нужны документы с доступом на чтение");finish();}
        }else if("ru.most.SEND".equals(launch.getAction()))onActivityResult(1,RESULT_OK,launch);
    }
    static boolean externalDocument(Uri uri){
        if(uri==null||!"content".equals(uri.getScheme()))return false;
        String authority=uri.getAuthority();
        return authority!=null&&authority.matches("[A-Za-z0-9_.-]+")&&!authority.toLowerCase(Locale.ROOT).startsWith("ru.atlas.one.");
    }
    Intent externalSelection(Intent incoming){
        boolean many=Intent.ACTION_SEND_MULTIPLE.equals(incoming.getAction());
        if(!many&&!Intent.ACTION_SEND.equals(incoming.getAction()))return null;
        if((incoming.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)return null;
        ArrayList<Uri> files=new ArrayList<>();
        ClipData clip=incoming.getClipData();
        if(clip!=null){
            if(clip.getItemCount()>500)return null;
            for(int i=0;i<clip.getItemCount();i++)files.add(clip.getItemAt(i).getUri());
        }else if(many){
            ArrayList<Uri> entries=androidx.core.content.IntentCompat.getParcelableArrayListExtra(incoming,Intent.EXTRA_STREAM,Uri.class);
            if(entries!=null)files.addAll(entries);
        }else files.add(androidx.core.content.IntentCompat.getParcelableExtra(incoming,Intent.EXTRA_STREAM,Uri.class));
        if(files.isEmpty()||files.size()>500)return null;
        ClipData documents=null;
        for(Uri uri:files){
            if(!externalDocument(uri)||checkUriPermission(uri,android.os.Process.myPid(),android.os.Process.myUid(),Intent.FLAG_GRANT_READ_URI_PERMISSION)!=android.content.pm.PackageManager.PERMISSION_GRANTED)return null;
            android.content.pm.ProviderInfo provider=getPackageManager().resolveContentProvider(uri.getAuthority(),0);
            if(provider!=null&&getPackageName().equals(provider.packageName))return null;
            if(documents==null)documents=ClipData.newRawUri("Документы",uri);
            else documents.addItem(new ClipData.Item(uri));
        }
        Intent selected=new Intent();selected.setClipData(documents);return selected;
    }
    static String hex(byte[] data){
        StringBuilder s=new StringBuilder();for(byte b:data)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    static String fingerprint(X509Certificate c)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(c.getEncoded())).substring(0,20);}
    static String digest(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return hex(md.digest());
    }
    void receipt(File archive,String sha,String direction)throws IOException{
        int count=0;long bytes=0;
        try(ZipFile z=new ZipFile(archive)){
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();
                if(!e.isDirectory()){count++;bytes+=e.getSize();}
            }
        }
        put("receipt",direction+" • файлов "+count+" • "+bytes+" Б\nZIP • "+archive.length()+" Б\nSHA-256 "+sha);
    }
    long left;
    String clean(String s)throws IOException{
        if(s==null||s.isEmpty()||s.equals(".")||s.equals("..")||s.contains("/")||s.contains("\\")||s.contains(":"))throw new IOException("Недопустимое имя");
        return s;
    }
    void file(ZipOutputStream z,Uri uri,String name)throws Exception{
        file(z,uri,name,new byte[65536]);
    }
    private void file(ZipOutputStream z,Uri uri,String name,byte[] b)throws Exception{
        if(!"content".equals(uri.getScheme()))throw new IOException();
        ZipEntry entry=new ZipEntry(name);z.putNextEntry(entry);MessageDigest hash=MessageDigest.getInstance("SHA-256");
        try(InputStream in=getContentResolver().openInputStream(uri)){
            int n;while((n=in.read(b))!=-1){if(packing!=transferId)throw new InterruptedIOException("Остановлено");if((left-=n)<0||isDestroyed())throw new IOException("Превышен лимит 2 ГиБ");hash.update(b,0,n);z.write(b,0,n);}
        }entry.setComment("sha256="+hex(hash.digest()));z.closeEntry();
    }
    static final class Document {
        final String name;
        final Uri uri;
        final long bytes;
        Document(String name,Uri uri,long bytes){this.name=name;this.uri=uri;this.bytes=bytes;}
    }
    void scan(Uri tree,String id,String prefix,int depth,List<Document> found,int job)throws Exception{
        if(depth>40)throw new IOException("Слишком глубокий путь");
        try(Cursor c=getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(tree,id),
            new String[]{"document_id","_display_name","mime_type","_size"},null,null,null)){
            if(c==null||c.getExtras().containsKey(DocumentsContract.EXTRA_ERROR)||c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING))throw new IOException("Не удалось прочитать папку целиком");
            while(c.moveToNext()){
                if(job!=transferId)throw new InterruptedIOException("Остановлено");
                if(found.size()>=500)throw new IOException("Выберите папку до 500 элементов");
                String path=prefix+clean(c.getString(1));
                if(DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2))){
                    found.add(new Document(path+"/",null,0));
                    scan(tree,c.getString(0),path+"/",depth+1,found,job);
                }else found.add(new Document(path,DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)),c.isNull(3)?-1:c.getLong(3)));
            }
        }
    }
    static List<Document> included(List<Document> files,Set<String> excluded){
        List<Document> result=new ArrayList<>();
        outer:for(Document file:files){
            for(String folder:excluded)if(file.name.startsWith(folder))continue outer;
            result.add(file);
        }
        return result;
    }
    void preview(Intent i){
        int job=++transferId;busy=true;info.setText("Проверка состава папки…");
        work(()->{
            List<Document> files=new ArrayList<>();
            try{scan(i.getData(),DocumentsContract.getTreeDocumentId(i.getData()),"",0,files,job);return files;}
            finally{busy=false;}
        },files->{
            if(job!=transferId)return;
            String[] directories=files.stream().filter(x->x.uri==null).map(x->x.name).toArray(String[]::new);
            Set<String> excluded=new HashSet<>();
            Runnable review=()->{
                if(job!=transferId)return;
                List<Document> selected=included(files,excluded);
                if(selected.isEmpty()){say("Папка пуста");return;}
                long size=0;boolean known=true;
                for(Document doc:selected){if(doc.bytes<0)known=false;else size+=doc.bytes;}
                confirm("В ZIP • "+selected.size()+" элементов, "+(known?"":"не менее ")+size+" Б. Исключено папок • "+excluded.size(),()->compression(2,i,selected));
            };
            if(directories.length==0){review.run();return;}
            new ru.tools.FieldDialog(this).setTitle("Отметьте папки для исключения вместе с содержимым")
                .setMultiChoiceItems(directories,new boolean[directories.length],(d,n,checked)->{
                    if(checked)excluded.add(directories[n]);else excluded.remove(directories[n]);
                }).setNegativeButton("Отмена",null).setPositiveButton("Проверить состав",(d,k)->review.run()).show();
        });
    }
    void repack(ZipOutputStream out,int job)throws Exception{
        if(!digest(partial).equals(get("skippedHash")))throw new IOException("Архив изменился");
        try(ZipFile original=new ZipFile(partial)){
            for(String name:prefs.getStringSet("skipped",Collections.emptySet())){
                ZipEntry entry=original.getEntry(name);if(entry==null||entry.isDirectory())throw new IOException("Путь изменился");
                ZipEntry copy=new ZipEntry(name);out.putNextEntry(copy);
                String sha=stream(original.getInputStream(entry),out,entry.getSize(),job);
                copy.setComment("sha256="+sha);out.closeEntry();
            }
        }
    }
    protected void onActivityResult(int code,int r,Intent i){
        if(r!=RESULT_OK||i==null||busy||sending)return;
        if(code==4&&i.getData()!=null){inspectTree(i.getData());return;}
        if(code==3){busy=true;work(()->{try{if(!partial.isFile()||!digest(partial).equals(get("tag")))throw new IOException("ZIP не прошёл проверку");try(InputStream in=new FileInputStream(partial);OutputStream out=getContentResolver().openOutputStream(i.getData(),"wt")){pipe(in,out,partial.length());}return true;}finally{busy=false;}},ok->say("ZIP сохранён"));return;}
        if(code==1){
            ClipData data=i.getClipData();
            List<Uri> queue=new ArrayList<>();
            if(data==null)queue.add(i.getData());
            else for(int j=0;j<data.getItemCount();j++)queue.add(data.getItemAt(j).getUri());
            if(queue.isEmpty()||queue.size()>500||queue.contains(null)){say("Выберите от 1 до 500 файлов");return;}
            work(()->{
                ArrayList<String> names=new ArrayList<>();
                for(Uri u:queue){
                    if(!"content".equals(u.getScheme()))throw new IOException("Выберите файлы в проводнике");
                    try(Cursor c=getContentResolver().query(u,new String[]{"_display_name"},null,null,null)){
                        names.add(c!=null&&c.moveToFirst()?clean(c.getString(0)):"Файл");
                    }
                }
                return names;
            },names->review(queue,names));
            return;
        }
        prepare(code,i);
    }
    void review(List<Uri> files,List<String> names){
        if(names.isEmpty()){say("Очередь пуста");return;}
        new ru.tools.FieldDialog(this).setTitle("Очередь • "+names.size())
            .setItems(names.toArray(new String[0]),(d,k)->menu(names.get(k),new String[]{"Переместить в начало","Исключить из передачи","К очереди"},n->{
                if(n==0){names.add(0,names.remove(k));files.add(0,files.remove(k));}
                if(n==1){names.remove(k);files.remove(k);}
                review(files,names);
            })).setPositiveButton("Подготовить ZIP",(d,k)->{
                ClipData data=ClipData.newRawUri("Передача",files.get(0));
                for(int j=1;j<files.size();j++)data.addItem(new ClipData.Item(files.get(j)));
                Intent intent=new Intent();intent.setClipData(data);prepare(1,intent);
            }).setNegativeButton("Отмена",null).show();
    }
    static void publish(File staged,File ready,int job,int current)throws IOException{
        if(job!=current)throw new InterruptedIOException("Остановлено");
        try(ZipFile ignored=new ZipFile(staged)){
            java.nio.file.Files.move(staged.toPath(),ready.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
    }
    void prepare(int code,Intent i){
        if(busy||sending)return;
        if(code==2){preview(i);return;}
        compression(code,i,Collections.emptyList());
    }
    private void compression(int code,Intent i,List<Document> documents){
        menu("Как упаковать данные?",new String[]{"Быстрое сжатие","Без сжатия • видео, ZIP и фото"},level->prepare(code,i,level==0?1:0,documents));
    }
    private void prepare(int code,Intent i,int level,List<Document> documents){
        confirm("Создать временную копию и предложить передачу выбранных данных?",()->{
            if(busy||sending)return;
            int job=++transferId;packing=job;
            busy=true;info.setText("Упаковка ZIP…");
            work(()->{
                try{
                    File staged=File.createTempFile("outgoing-",".part",getFilesDir());
                    try{
                    left=2L<<30;
                    try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(staged))){
                        byte[] buffer=new byte[65536];
                        z.setLevel(level);
                        if(code==2){
                            int n=0;
                            for(Document doc:documents){
                                if(job!=transferId)throw new InterruptedIOException("Остановлено");
                                status(job,"Упаковка • "+(++n)+" / "+documents.size()+"\n"+doc.name);
                                if(doc.uri==null){z.putNextEntry(new ZipEntry(doc.name));z.closeEntry();}
                                else file(z,doc.uri,doc.name,buffer);
                            }
                        }else if(code==5)repack(z,job);
                        else{
                            ClipData clip=i.getClipData();
                            for(int j=0;j<(clip==null?1:clip.getItemCount());j++){
                                Uri u=clip==null?i.getData():clip.getItemAt(j).getUri();
                                if(u==null||!"content".equals(u.getScheme()))throw new IOException();
                                String name="file";
                                try(Cursor c=getContentResolver().query(u,new String[]{"_display_name"},null,null,null)){if(c!=null&&c.moveToFirst())name=clean(c.getString(0));}
                                if(job!=transferId)throw new InterruptedIOException("Остановлено");
                                status(job,"В архив • "+(j+1)+" / "+(clip==null?1:clip.getItemCount())+"\n"+name);
                                file(z,u,clip==null||clip.getItemCount()==1?name:(j+1)+"-"+name,buffer);
                            }
                        }
                    }
                    status(job,"Проверка ZIP • SHA-256…");
                    String readyHash=digest(staged);
                    synchronized(this){
                        publish(staged,pack,job,transferId);
                        put("outHash",readyHash);
                    }
                    return serve(job,readyHash);
                    }finally{staged.delete();}
                }finally{busy=false;}
            },s->{if(job==transferId&&sending)showPairing(s);});
        });
    }
    static void pipe(InputStream in,OutputStream out,long remaining)throws IOException{
        byte[] b=new byte[65536];
        while(remaining>0){int n=in.read(b,0,(int)Math.min(remaining,b.length));if(n<0)throw new EOFException();out.write(b,0,n);remaining-=n;}
    }
    static String line(InputStream in)throws IOException{
        StringBuilder s=new StringBuilder();while(s.length()<1024){int n=in.read();if(n<0)throw new EOFException();if(n==10)return s.toString();if(n!=13)s.append((char)n);}throw new IOException();
    }
    String serve(int job)throws Exception{return serve(job,"");}
    private String serve(int job,String expected)throws Exception{
        if(job!=transferId)return "";
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);InetAddress ip=null;
        for(android.net.Network n:ru.tools.Platform.snapshot(cm)){
            NetworkCapabilities caps=cm.getNetworkCapabilities(n);LinkProperties lp=cm.getLinkProperties(n);
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&lp!=null)
                for(LinkAddress a:lp.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())ip=a.getAddress();
        }
        if(ip==null)throw new IOException("Нет локального Wi-Fi");
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
        if(!ks.containsAlias("most_ec")){
            KeyPairGenerator g=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
            g.initialize(new KeyGenParameterSpec.Builder("most_ec",KeyProperties.PURPOSE_SIGN).setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1")).setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512).build());g.generateKeyPair();
        }
        KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,null);
        // Other Atlas modules may have generated EC certificates in this same keystore.
        X509KeyManager manager=null;
        for(KeyManager k:km.getKeyManagers())if(k instanceof X509KeyManager)manager=(X509KeyManager)k;
        final X509KeyManager keys=manager;
        X509ExtendedKeyManager only=new X509ExtendedKeyManager(){
            public String chooseServerAlias(String type,Principal[] issuers,Socket s){return type.startsWith("EC")?"most_ec":null;}
            public String[] getServerAliases(String type,Principal[] issuers){return new String[]{"most_ec"};}
            public String[] getClientAliases(String type,Principal[] issuers){return null;}
            public String chooseClientAlias(String[] types,Principal[] issuers,Socket s){return null;}
            public PrivateKey getPrivateKey(String alias){return keys.getPrivateKey("most_ec");}
            public X509Certificate[] getCertificateChain(String alias){return keys.getCertificateChain("most_ec");}
        };
        SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(new KeyManager[]{only},null,null);
        String hash=digest(pack),pin=""+(100000+new SecureRandom().nextInt(900000)),fp=fingerprint((X509Certificate)ks.getCertificate("most_ec"));
        if(!expected.isEmpty()&&!expected.equals(hash))throw new IOException("Архив изменился. Подготовьте новый ZIP");
        if(job!=transferId)return "";
        put("outHash",hash);
        SSLServerSocket listener=(SSLServerSocket)ctx.getServerSocketFactory().createServerSocket(0,2,ip);
        synchronized(this){
            if(job!=transferId||isDestroyed()){listener.close();return "";}
            server=listener;sending=true;
            address=ip.getHostAddress()+":"+listener.getLocalPort()+" "+fp+" "+pin;
            invitationEnds=android.os.SystemClock.elapsedRealtime()+900000;timer.postDelayed(expire,900000);
        }
        new Thread(()->{
            int failed=0;
            while(server==listener&&sending&&failed<6)try(Socket sock=listener.accept()){
                synchronized(this){if(server!=listener)break;active=sock;}sock.setSoTimeout(20000);
                InputStream in=sock.getInputStream();OutputStream out=sock.getOutputStream();
                String request=line(in);
                boolean probe=request.equals("GET /"+pin+"/probe HTTP/1.1");
                if(!probe&&!request.equals("GET /"+pin+" HTTP/1.1")){failed++;out.write("HTTP/1.1 401 Unauthorized\r\n\r\n".getBytes("US-ASCII"));out.flush();continue;}
                long off=0;String tag="";boolean preview=false;
                for(int k=0;k<20;k++){String l=line(in);if(l.isEmpty())break;
                    if(l.equals("Atlas-Preview: 1"))preview=true;
                    if(l.startsWith("Range: bytes="))off=Long.parseLong(l.substring(13,l.length()-1));
                    if(l.startsWith("If-Range: "))tag=l.substring(10);
                }
                if(!tag.equals(hash)||off<0||off>pack.length())off=0;
                Approval wait=new Approval(job);
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()||server!=listener||job!=transferId){wait.revoke();return;}
                    decision=wait;
                    pending=new ru.tools.FieldDialog(this).setMessage((probe?"Передать тестовый блок 2 МиБ без файлов устройству ":"Разрешить получение архива устройством ")+sock.getInetAddress()+"?\nДо истечения приглашения • "+Math.max(0,(invitationEnds-android.os.SystemClock.elapsedRealtime())/1000)+" с")
                        .setPositiveButton("Разрешить",(d,n)->{if(decision==wait&&server==listener)wait.approve(transferId);})
                        .setNegativeButton("Отклонить",(d,n)->wait.revoke())
                        .setOnCancelListener(d->wait.revoke()).show();
                });
                boolean answered=wait.gate.await(45,TimeUnit.SECONDS);
                boolean accepted=answered&&wait.accepted(transferId);
                wait.revoke();
                runOnUiThread(()->{
                    if(decision==wait){decision=null;if(pending!=null)pending.dismiss();pending=null;}
                });
                if(server!=listener||!sending||job!=transferId)continue;
                if(!accepted){
                    out.write(("HTTP/1.1 "+(answered?"403 Forbidden":"408 Request Timeout")+"\r\nContent-Length: 0\r\n\r\n").getBytes("US-ASCII"));out.flush();continue;
                }
                if(probe){
                    out.write(("HTTP/1.1 200 OK\r\nContent-Length: "+Transfer.PROBE+"\r\nAtlas-Size: "+pack.length()+"\r\n\r\n").getBytes("US-ASCII"));
                    byte[] test=new byte[65536];
                    for(int n=0;n<Transfer.PROBE&&job==transferId;n+=test.length)out.write(test);
                    out.flush();continue;
                }
                sentOffset=off;
                long count=pack.length()-off;
                String range=off==0?"":"Content-Range: "+Transfer.range(off,count)+"\r\n";
                String response="HTTP/1.1 "+(off==0?"200 OK":"206 Partial Content")+"\r\nContent-Length: "+count+"\r\n"+range+"ETag: "+hash+"\r\nConnection: close\r\n\r\n";
                response=response.replace("Connection: close","Atlas-Version: 1\r\nAtlas-Features: preview,range,sha256\r\nConnection: close");
                byte[] listing=preview?Nearby.summary(pack):null;
                if(preview)response=response.replace("Connection: close","Atlas-Preview: "+listing.length+"\r\nConnection: close");
                out.write(response.getBytes("US-ASCII"));
                if(preview){
                    out.write(listing);out.flush();sock.setSoTimeout(60000);
                    if(!"ACCEPT".equals(line(in))){status(job,"Получатель отклонил архив");continue;}
                }
                try(FileInputStream src=new FileInputStream(pack)){src.getChannel().position(off);Transfer.copy(src,out,count,off,()->job!=transferId,meter(job,"Отправка"));}out.flush();
                if(job==transferId)receipt(pack,hash,"Отправлено");
                runOnUiThread(()->{if(server==listener){showPairing("Отправлено • "+pack.length()+" байт\n"+address);say("Передано");}});
            }catch(Exception e){
                lastFailure=e;failed++;
                runOnUiThread(()->{if(server==listener)showPairing("Связь прервана. После восстановления Wi-Fi повторите приём по коду или создайте новый код для прежнего ZIP.\n"+address);});
            }
            runOnUiThread(()->{if(server==listener)close();});
        }).start();
        return "Введите на получателе через пробел\n"+address+"\n\nОжидание до 15 минут • "+pack.length()+" байт";
    }
    static String checkpoint(File file,String expected)throws Exception{
        return expected+"/"+file.length()+"/"+digest(file);
    }
    static void publishVerified(File incoming,File completed,String tag,java.util.function.BooleanSupplier allowed)throws Exception{
        if(!digest(incoming).equals(tag))throw new IOException("Не совпала SHA-256");
        if(!allowed.getAsBoolean())throw new InterruptedIOException("Остановлено");
        java.nio.file.Files.move(incoming.toPath(),completed.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,
            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }
    static boolean validCheckpoint(File file,String tag,String previous)throws Exception{
        if(!file.isFile()||!tag.matches("[a-f0-9]{64}"))return false;
        return previous.isEmpty()?digest(file).equals(tag):previous.equals(checkpoint(file,tag));
    }
    void receive(String value){receive(value,false);}
    void receive(String value,boolean replace){receive(value,replace,false);}
    void receive(String value,boolean replace,boolean probe){
        int job=++transferId;
        busy=true;info.setText("Ожидаю подтверждения отправителя…");
        work(()->{
            try{
                String[] args=value.trim().split("\\s+"),host=args[0].split(":",-1);
                if(args.length!=3||host.length!=2||!host[1].matches("[0-9]{1,5}")||Integer.parseInt(host[1])<1||Integer.parseInt(host[1])>65535)
                    throw new IOException("Введите адрес с портом, отпечаток и PIN через пробел");
                if(!host[0].matches("[0-9.]+")||!InetAddress.getByName(host[0]).isSiteLocalAddress()||!args[2].matches("[0-9]{6}"))throw new IOException("Проверьте адрес и код");
                X509TrustManager pin=new X509TrustManager(){
                    public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
                    public void checkClientTrusted(X509Certificate[] chain,String auth)throws java.security.cert.CertificateException{throw new java.security.cert.CertificateException();}
                    public void checkServerTrusted(X509Certificate[] chain,String auth)throws java.security.cert.CertificateException{
                        try{if(fingerprint(chain[0]).equalsIgnoreCase(args[1]))return;}catch(Exception ignored){}
                        throw new java.security.cert.CertificateException("Отпечаток не совпадает");
                    }
                };
                File pendingZip=new File(getFilesDir(),"incoming.part");
                String pendingTag=get("incomingTag");
                if(!probe&&!replace){
                    if(pendingZip.length()>0){
                        if(!validCheckpoint(pendingZip,pendingTag,get("incomingPoint")))return false;
                    }else if(partial.length()>0)return false;
                }
                SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,new TrustManager[]{pin},null);
                try(SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket()){
                    synchronized(this){if(job!=transferId)return false;active=s;}
                    s.connect(new InetSocketAddress(host[0],Integer.parseInt(host[1])),9000);s.setSoTimeout(60000);s.startHandshake();
                    long start=replace||probe?0:pendingZip.length();
                    String req="GET /"+args[2]+(probe?"/probe":"")+" HTTP/1.1\r\nHost: "+args[0]+"\r\nRange: bytes="+start+"-\r\nIf-Range: "+pendingTag+"\r\nAtlas-Preview: 1\r\nAtlas-Version: 1\r\nAtlas-Features: preview,range,sha256\r\n\r\n";
                    s.getOutputStream().write(req.getBytes("US-ASCII"));InputStream in=s.getInputStream();
                    String status=line(in),tag="",range=null;long count=-1,archiveSize=-1;int previewSize=0;String protocol="Базовый";
                    if(status.startsWith("HTTP/1.1 403 "))throw new IOException("Владелец отклонил запрос. Попросите разрешение на повтор.");
                    if(status.startsWith("HTTP/1.1 408 "))throw new IOException("Время подтверждения истекло. Повторите запрос.");
                    if(status.startsWith("HTTP/1.1 401 "))throw new IOException("Приглашение недействительно. Запросите новое.");
                    for(int k=0;k<20;k++){String l=line(in);if(l.isEmpty())break;
                        if(l.startsWith("Content-Length: "))count=Long.parseLong(l.substring(16));
                        if(l.startsWith("Atlas-Preview: "))previewSize=Integer.parseInt(l.substring(15));
                        if(l.equals("Atlas-Version: 1"))protocol="Атлас 1";
                        if(l.startsWith("Atlas-Size: "))archiveSize=Long.parseLong(l.substring(12));
                        if(l.startsWith("ETag: "))tag=l.substring(6);
                        if(l.startsWith("Content-Range: "))range=l.substring(15);
                    }
                    if(probe){
                        if(count!=Transfer.PROBE||archiveSize<0)throw new IOException("Тест не поддерживается");
                        long began=System.nanoTime();
                        byte[] block=new byte[65536];
                        DataInputStream data=new DataInputStream(in);
                        for(int n=0;n<Transfer.PROBE;n+=block.length)data.readFully(block);
                        double speed=Transfer.PROBE*1e9/Math.max(1,System.nanoTime()-began);
                        status(job,String.format(Locale.getDefault(),"Тест • %.2f МиБ/с • архив около %.1f с. Для приёма подтвердите подключение повторно.",speed/1048576,archiveSize/speed));
                        return true;
                    }
                    boolean append=status.startsWith("HTTP/1.1 206 ")&&start>0&&tag.equals(pendingTag);
                    // Older peers omit Content-Range. Both versions still require the full archive SHA-256.
                    if(append&&range!=null&&!Transfer.validRange(range,start,count))throw new IOException("Не совпало смещение архива");
                    if(!append&&!status.startsWith("HTTP/1.1 200 ")||count<0||count>getFilesDir().getUsableSpace()-16000000||!tag.matches("[a-f0-9]{64}"))throw new IOException("Ошибка данных или мало места");
                    if(!append&&start>0)return false;
                    if(job!=transferId)return false;
                    if(previewSize!=0){
                        if(previewSize<1||previewSize>65536)throw new IOException("Повреждённое описание");
                        byte[] preview=new byte[previewSize];new DataInputStream(in).readFully(preview);
                        String offer=new String(preview,"UTF-8").replaceAll("[\\p{Cf}]","");
                        boolean ok=approveOffer(job,args[0],protocol+" • ZIP целиком\nОсталось получить "+count+" Б • свободно "+getFilesDir().getUsableSpace()+" Б\nРешение в течение 45 с\n\n"+offer);
                        s.getOutputStream().write((ok?"ACCEPT\r\n":"CANCEL\r\n").getBytes("US-ASCII"));
                        s.getOutputStream().flush();
                        if(!ok){status(job,"Приём отменён");throw new IOException("Приём отменён или время ожидания истекло");}
                    }
                    File target=pendingZip;
                    {
                        try(FileOutputStream out=new FileOutputStream(target,append)){
                            Transfer.copy(in,out,count,append?start:0,()->job!=transferId,meter(job,"Получение"));
                            out.getFD().sync();
                        }catch(IOException failure){
                            if(target.length()>0&&job==transferId){
                                prefs.edit().putString("incomingTag",tag).putString("incomingPoint",checkpoint(target,tag)).commit();
                                status(job,"Связь прервана. Сохранено "+target.length()+" байт. Восстановите Wi-Fi и выберите «Принять или продолжить».");
                            }
                            throw failure;
                        }
                        status(job,"Получено. Проверка SHA-256…");
                        if(job!=transferId)throw new InterruptedIOException("Остановлено");
                        publishVerified(target,partial,tag,()->job==transferId);
                        prefs.edit().putString("tag",tag).remove("checkpoint").remove("incomingTag").remove("incomingPoint").apply();
                        receipt(partial,tag,"Получено");
                    }
                }return true;
            }catch(SocketTimeoutException timeout){throw new IOException("Время ожидания истекло. Повторите приём.");}
            catch(SocketException|EOFException lost){throw new IOException("Связь недоступна. Проверьте Wi-Fi и запросите действующий код.");}
            finally{busy=false;}
        },done->{if(job!=transferId||probe)return;
            if(!done){info.setText("Копия изменилась или нет подтверждённой контрольной точки");
                confirm("Предыдущая загрузка останется на устройстве до подтверждения. Начать заново и заменить временную копию?",()->{if(job==transferId&&!busy&&!sending)receive(value,true);});return;}
            info.setText("SHA-256 архива совпадает · "+partial.length()+" байт\n"+get("tag"));
            AlertDialog result=new ru.tools.FieldDialog(this).setTitle("Получено · SHA-256 совпадает")
                .setItems(new String[]{"Сравнить с папкой и извлечь","Сохранить ZIP"},(dialog,k)->{
                if(k==0)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),4);
                else save("Most.zip","application/zip",3);
            }).show();
            android.widget.TextView heading=result.findViewById(ru.atlas.one.R.id.field_title);
            if(heading!=null)ru.tools.StudioUI.success(heading);
        });
    }
    boolean approveOffer(int job,String host,String listing)throws InterruptedException{
        Approval choice=new Approval(job);
        runOnUiThread(()->{
            if(isDestroyed()||isFinishing()||job!=transferId||isChangingConfigurations()||!getWindow().getDecorView().isShown()){choice.revoke();return;}
            decision=choice;
            pending=new ru.tools.FieldDialog(this).setTitle("Отправитель · "+host).setMessage(listing)
                .setPositiveButton("Принять",(d,n)->choice.approve(transferId))
                .setNegativeButton("Отмена",(d,n)->choice.revoke()).setOnCancelListener(d->choice.revoke()).show();
        });
        boolean accepted=choice.gate.await(45,TimeUnit.SECONDS)&&choice.accepted(transferId);
        choice.revoke();
        runOnUiThread(()->{if(decision==choice){decision=null;if(pending!=null)pending.dismiss();pending=null;}});
        return accepted&&job==transferId;
    }
    @Override protected void onStop(){if(nearby!=null)nearby.stop();super.onStop();}
    synchronized void close(){
        if(nearby!=null)nearby.stop();
        transferId++;sending=false;
        timer.removeCallbacks(expire);
        try{if(server!=null)server.close();}catch(IOException ignored){}
        try{if(active!=null)active.close();}catch(IOException ignored){}
        server=null;active=null;
        if(decision!=null)decision.revoke();
        decision=null;
        if(pending!=null)pending.dismiss();
        address=null;pending=null;info.setText("Передача остановлена");
        if(securedHere){
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
            securedHere=false;
        }
    }
    protected void onDestroy(){close();super.onDestroy();}
    static final class Item{
        String path,hash,state,output;long size;boolean folder;
        Item(String path){this.path=path;}
    }
    Uri child(Uri tree,Uri parent,String name)throws Exception{
        Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(tree,DocumentsContract.getDocumentId(parent));
        try(Cursor c=getContentResolver().query(list,new String[]{"document_id","_display_name"},null,null,null)){
            if(c==null||c.getExtras().containsKey(DocumentsContract.EXTRA_ERROR)||c.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING))throw new IOException("Нет доступа к папке");
            while(c.moveToNext())if(name.equalsIgnoreCase(c.getString(1)))return DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0));
        }return null;
    }
    Uri parent(Uri tree,String path,boolean create)throws Exception{
        Uri dir=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        String[] parts=path.split("/",-1);
        if(parts.length>41)throw new IOException("Слишком глубокий путь");
        for(String part:parts)clean(part);
        for(int i=0;i+1<parts.length;i++){
            Uri next=child(tree,dir,parts[i]);
            if(next==null){
                if(!create)return null;
                next=DocumentsContract.createDocument(getContentResolver(),dir,DocumentsContract.Document.MIME_TYPE_DIR,parts[i]);
                if(next==null)throw new IOException("Папка недоступна");
            }dir=next;
        }return dir;
    }
    String stream(InputStream source,OutputStream out,long limit,int job)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=source){
            if(in==null)throw new IOException("Не удалось прочитать");
            byte[] buf=new byte[65536];int n;
            while((n=in.read(buf))!=-1){
                if(job!=transferId)throw new InterruptedIOException("Остановлено");
                if((limit-=n)<0)throw new IOException("Размер изменился");
                if(out!=null)out.write(buf,0,n);md.update(buf,0,n);
            }
        }return hex(md.digest());
    }
    static String copyName(String name,String hash,int suffix){
        int dot=name.lastIndexOf('.');
        String stem=dot<=0?name:name.substring(0,dot);
        String ext=dot<=0?"":name.substring(dot);
        return stem+" ("+hash.substring(0,8)+(suffix==0?"":"-"+suffix)+")"+ext;
    }
    static String reserve(Set<String> planned,String path,String output,String hash)throws IOException{
        String folder=path.substring(0,path.lastIndexOf('/')+1);
        String candidate=output;
        for(int k=0;k<=500;k++){
            if(planned.add(folder+candidate))return candidate;
            candidate=copyName(output,hash,k);
        }
        throw new IOException("Нет свободного имени");
    }
    List<Item> compareTree(Uri tree,int job)throws Exception{
        if(!partial.isFile()||!digest(partial).equals(get("tag")))throw new IOException("Нужен полностью полученный ZIP");
        ArrayList<Item> items=new ArrayList<>();long budget=2L<<30;
        Set<String> planned=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<String> entriesSeen=new HashSet<>();
        try(ZipFile z=new ZipFile(partial)){
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();
                if(!entriesSeen.add(e.getName()))throw new IOException("Повтор пути в ZIP");
                if(job!=transferId)throw new InterruptedIOException("Остановлено");
                if(items.size()>=500||e.getSize()<0||(budget-=e.getSize())<0)throw new IOException("До 500 файлов и 2 ГиБ");
                Item item=new Item(e.getName());item.size=e.getSize();
                if(e.isDirectory()){
                    item.folder=true;item.output=new File(item.path).getName();
                    item.state=parent(tree,item.path+"_",false)==null?"Новый":"Совпадает";
                    items.add(item);continue;
                }
                Uri dir=parent(tree,item.path,false);
                Uri old=dir==null?null:child(tree,dir,new File(item.path).getName());
                item.hash=stream(z.getInputStream(e),null,item.size,job);
                if(e.getComment()!=null&&!e.getComment().equals("sha256="+item.hash))throw new IOException("Неверная сумма • "+item.path);
                item.state=old==null?"Новый":item.hash.equals(stream(getContentResolver().openInputStream(old),null,2L<<30,job))?"Совпадает":"Конфликт";
                String leaf=new File(item.path).getName();
                item.output=leaf;
                if("Конфликт".equals(item.state)){
                    for(int k=0;;k++){
                        if(k>=50)throw new IOException("Слишком много совпадающих имён");
                        item.output=copyName(leaf,item.hash,k);
                        Uri candidate=child(tree,dir,item.output);
                        if(candidate==null)break;
                        if(item.hash.equals(stream(getContentResolver().openInputStream(candidate),null,2L<<30,job))){
                            item.state="Совпадает";break;
                        }
                    }
                }
                String chosen=reserve(planned,item.path,item.output,item.hash);
                if(!chosen.equals(item.output)){
                    while(dir!=null&&child(tree,dir,chosen)!=null)chosen=reserve(planned,item.path,item.output,item.hash);
                    item.output=chosen;item.state="Конфликт";
                }
                items.add(item);
            }
        }return items;
    }
    void inspectTree(Uri tree){
        int job=transferId;String tag=get("tag");busy=true;
        work(()->{try{return compareTree(tree,job);}finally{busy=false;}},items->{
            if(job!=transferId||busy||sending)return;
            boolean[] choose=new boolean[items.size()];
            for(int i=0;i<items.size();i++)choose[i]=!"Совпадает".equals(items.get(i).state);
            chooseItems(tree,job,tag,items,choose,"Все");
        });
    }
    long available(Uri tree){
        String id=DocumentsContract.getTreeDocumentId(tree);
        if("com.android.externalstorage.documents".equals(tree.getAuthority())&&id.startsWith("primary:"))
            return getFilesDir().getUsableSpace();
        try(Cursor c=getContentResolver().query(DocumentsContract.buildRootsUri(tree.getAuthority()),
            new String[]{DocumentsContract.Root.COLUMN_DOCUMENT_ID,DocumentsContract.Root.COLUMN_AVAILABLE_BYTES},null,null,null)){
            if(c!=null)while(c.moveToNext())if(!c.isNull(0)&&!c.isNull(1)&&id.startsWith(c.getString(0)))return c.getLong(1);
        }catch(RuntimeException unavailable){/* A tree grant may not expose provider roots. */}
        return -1;
    }
    void chooseItems(Uri tree,int job,String tag,List<Item> items,boolean[] choose,String filter){
        List<String> labels=new ArrayList<>();List<Integer> index=new ArrayList<>();
        for(int i=0;i<items.size();i++){
            Item x=items.get(i);
            if(!"Все".equals(filter)&&!filter.equals(x.state))continue;
            index.add(i);
            labels.add(x.state+" • "+x.path+(x.folder?" • папка":(x.output.equals(new File(x.path).getName())?"":"\nСохранить как • "+x.output)+" • "+x.size+" Б\nSHA-256 "+x.hash));
        }
        boolean[] visible=new boolean[index.size()];
        for(int n=0;n<index.size();n++)visible[n]=choose[index.get(n)];
        new ru.tools.FieldDialog(this).setTitle(filter+" • извлечь отмеченные во всех группах")
                .setMultiChoiceItems(labels.toArray(new String[0]),visible,(d,i,v)->choose[index.get(i)]=v).setNegativeButton("Отмена",null)
                .setNeutralButton("Фильтр",(d,k)->{
                    String[] filters={"Все","Новый","Совпадает","Конфликт"};
                    menu("Показать",filters,n->chooseItems(tree,job,tag,items,choose,filters[n]));
                })
                .setPositiveButton("Извлечь",(d,k)->{
                    if(busy||sending||job!=transferId)return;
                    busy=true;work(()->{
                        int count=0;long required=0;
                        Set<String> skipped=new LinkedHashSet<>();
                        for(int i=0;i<items.size();i++){
                            Item x=items.get(i);
                            if(!x.folder&&!"Совпадает".equals(x.state)){
                                skipped.add(x.path);if(choose[i])required+=x.size;
                            }
                        }
                        try(ZipFile z=new ZipFile(partial)){
                            long free=available(tree);
                            if(free>=0&&required>free)return -1;
                            if(!digest(partial).equals(tag))throw new IOException("Архив изменился");
                            for(int i=0;i<items.size();i++)if(choose[i]){
                                Item x=items.get(i);String name=x.output;
                                if("Совпадает".equals(x.state))continue;
                                if(job!=transferId)throw new InterruptedIOException("Остановлено");
                                status(job,"Извлечение • "+(i+1)+" / "+items.size()+"\n"+x.path);
                                if(x.folder){parent(tree,x.path+"_",true);count++;continue;}
                                Uri dir=parent(tree,x.path,true);
                                Uri occupied=child(tree,dir,name);
                                if(occupied!=null){
                                    if(x.hash.equals(stream(getContentResolver().openInputStream(occupied),null,2L<<30,job))){skipped.remove(x.path);continue;}
                                    throw new IOException("Папка изменилась. Повторите сравнение • "+name);
                                }
                                Uri original=child(tree,dir,new File(x.path).getName());
                                Uri target=DocumentsContract.createDocument(getContentResolver(),dir,"application/octet-stream",name);
                                if(target==null||target.equals(original)||(original!=null&&DocumentsContract.getDocumentId(target).equals(DocumentsContract.getDocumentId(original))))throw new IOException("Не удалось создать отдельный файл "+name);
                                try{
                                    try(Cursor c=getContentResolver().query(target,new String[]{"_display_name"},null,null,null)){
                                        if(c==null||!c.moveToFirst()||!name.equals(c.getString(0)))
                                            throw new IOException("Поставщик изменил имя. Выберите другую папку • "+name);
                                    }
                                    try(OutputStream out=getContentResolver().openOutputStream(target,"w")){
                                        if(out==null)throw new IOException("Нет записи");
                                        stream(z.getInputStream(z.getEntry(x.path)),out,x.size,job);
                                    }
                                    if(!x.hash.equals(stream(getContentResolver().openInputStream(target),null,x.size,job)))throw new IOException("Ошибка сверки "+name);
                                    skipped.remove(x.path);count++;
                                }catch(Exception e){try{DocumentsContract.deleteDocument(getContentResolver(),target);}catch(Exception ignored){}throw e;}
                            }
                        }finally{
                            prefs.edit().putStringSet("skipped",skipped).putString("skippedHash",tag).apply();busy=false;
                        }
                        return count;
                    },count->{
                            if(count<0){
                                confirm("ZIP уже занимает "+partial.length()+" Б. Недостаточно места для выбранных файлов. Выбрать другую папку?",()->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),4));
                                return;
                            }
                            info.setText("Сохранено и сверено • "+count);
                            menu("Проверка завершена",new String[]{"Предложить эту папку в обратную сторону","Завершить"},option->{
                                if(option==0)prepare(2,new Intent().setData(tree));
                            });
                        });
                }).show();
    }
}
