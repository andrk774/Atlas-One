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
    private final Runnable expire=()->close();
    private CountDownLatch decision;
    volatile Socket active;volatile boolean sending,busy;
    File pack,partial;String address;AlertDialog pending;volatile Exception lastFailure;volatile long sentOffset;
    volatile int packing;
    void status(int job,String msg){
        runOnUiThread(()->{if(job==transferId&&!isFinishing()&&!isDestroyed())info.setText(msg);});
    }
    Transfer.Progress meter(int job,String name){
        return (n,total)->status(job,name+" • "+(total==0?100:n*100/total)+"%\n"+n+" / "+total+" байт");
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
    void joinPrompt(){
        if(busy||sending){say("Сначала завершите текущую передачу");return;}
        if(isFinishing()||isDestroyed())return;
        android.widget.EditText field=new android.widget.EditText(this);
        field.setTag("joinCode");field.setMinHeight(dp(48));
        field.setHint("Адрес, отпечаток и PIN через пробел");
        field.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                |android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setMaxLines(5);field.setSaveEnabled(false);
        field.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setImeOptions(field.getImeOptions()|android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        AlertDialog dialog=new ru.tools.FieldDialog(this).setTitle("Подключение").setView(field)
            .setNegativeButton("Отмена",null).setPositiveButton("Принять",null).create();
        dialog.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        dialog.setOnDismissListener(d->field.getText().clear());
        dialog.show();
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
                put("tag","");put("checkpoint","");say("Копии удалены");
            }
        }));
        if("ru.most.SEND".equals(getIntent().getAction()))onActivityResult(1,RESULT_OK,getIntent());
    }
    static String hex(byte[] data){
        StringBuilder s=new StringBuilder();for(byte b:data)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
    }
    static String fingerprint(X509Certificate c)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(c.getEncoded())).substring(0,20);}
    static String digest(File f)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return hex(md.digest());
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
    void tree(ZipOutputStream z,Uri u,String id,String prefix,int depth,byte[] buffer)throws Exception{
        if(depth>40)throw new IOException();
        try(Cursor c=getContentResolver().query(DocumentsContract.buildChildDocumentsUriUsingTree(u,id),new String[]{"document_id","_display_name","mime_type"},null,null,null)){
            while(c.moveToNext()){
                String path=prefix+clean(c.getString(1));
                if("vnd.android.document/directory".equals(c.getString(2)))tree(z,u,c.getString(0),path+"/",depth+1,buffer);
                else file(z,DocumentsContract.buildDocumentUriUsingTree(u,c.getString(0)),path,buffer);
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
    void prepare(int code,Intent i){
        confirm("Создать временную копию и предложить передачу выбранных данных? В папку входят все её подпапки.",()->{
            if(busy||sending)return;
            int job=++transferId;packing=job;
            busy=true;info.setText("Готовлю ZIP…");
            work(()->{
                try{
                    put("outHash","");left=2L<<30;
                    try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(pack))){
                        byte[] buffer=new byte[65536];
                        z.setLevel(1);
                        if(code==2)tree(z,i.getData(),DocumentsContract.getTreeDocumentId(i.getData()),"",0,buffer);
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
                    return serve(job);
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
            timer.postDelayed(expire,900000);
        }
        new Thread(()->{
            int failed=0;
            while(server==listener&&sending&&failed<6)try(Socket sock=listener.accept()){
                synchronized(this){if(server!=listener)break;active=sock;}sock.setSoTimeout(20000);
                InputStream in=sock.getInputStream();OutputStream out=sock.getOutputStream();
                if(!line(in).equals("GET /"+pin+" HTTP/1.1")){failed++;continue;}
                long off=0;String tag="";
                for(int k=0;k<20;k++){String l=line(in);if(l.isEmpty())break;
                    if(l.startsWith("Range: bytes="))off=Long.parseLong(l.substring(13,l.length()-1));
                    if(l.startsWith("If-Range: "))tag=l.substring(10);
                }
                if(!tag.equals(hash)||off<0||off>pack.length())off=0;
                CountDownLatch wait=new CountDownLatch(1);boolean[] ok={false};
                runOnUiThread(()->{
                    if(isDestroyed()||isFinishing()||server!=listener){wait.countDown();return;}
                    decision=wait;
                    pending=new ru.tools.FieldDialog(this).setMessage("Разрешить получение архива устройством "+sock.getInetAddress()+"?")
                        .setPositiveButton("Разрешить",(d,n)->{ok[0]=true;wait.countDown();})
                        .setNegativeButton("Отклонить",(d,n)->wait.countDown())
                        .setOnCancelListener(d->wait.countDown()).show();
                });
                boolean accepted=wait.await(45,TimeUnit.SECONDS)&&ok[0];
                runOnUiThread(()->{
                    if(decision==wait){decision=null;if(pending!=null)pending.dismiss();pending=null;}
                });
                if(!accepted||server!=listener||!sending)continue;
                sentOffset=off;
                long count=pack.length()-off;
                String range=off==0?"":"Content-Range: "+Transfer.range(off,count)+"\r\n";
                String response="HTTP/1.1 "+(off==0?"200 OK":"206 Partial Content")+"\r\nContent-Length: "+count+"\r\n"+range+"ETag: "+hash+"\r\nConnection: close\r\n\r\n";
                out.write(response.getBytes("US-ASCII"));
                try(FileInputStream src=new FileInputStream(pack)){src.getChannel().position(off);Transfer.copy(src,out,count,off,()->job!=transferId,meter(job,"Отправка"));}out.flush();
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
    static boolean validCheckpoint(File file,String tag,String previous)throws Exception{
        if(!file.isFile()||!tag.matches("[a-f0-9]{64}"))return false;
        return previous.isEmpty()?digest(file).equals(tag):previous.equals(checkpoint(file,tag));
    }
    void receive(String value){receive(value,false);}
    void receive(String value,boolean replace){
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
                if(!replace&&partial.length()>0&&!validCheckpoint(partial,get("tag"),get("checkpoint")))return false;
                SSLContext ctx=SSLContext.getInstance("TLS");ctx.init(null,new TrustManager[]{pin},null);
                try(SSLSocket s=(SSLSocket)ctx.getSocketFactory().createSocket()){
                    synchronized(this){if(job!=transferId)return false;active=s;}
                    s.connect(new InetSocketAddress(host[0],Integer.parseInt(host[1])),9000);s.setSoTimeout(60000);s.startHandshake();
                    long start=replace?0:partial.length();
                    String req="GET /"+args[2]+" HTTP/1.1\r\nHost: "+args[0]+"\r\nRange: bytes="+start+"-\r\nIf-Range: "+get("tag")+"\r\n\r\n";
                    s.getOutputStream().write(req.getBytes("US-ASCII"));InputStream in=s.getInputStream();
                    String status=line(in),tag="",range=null;long count=-1;
                    for(int k=0;k<20;k++){String l=line(in);if(l.isEmpty())break;
                        if(l.startsWith("Content-Length: "))count=Long.parseLong(l.substring(16));
                        if(l.startsWith("ETag: "))tag=l.substring(6);
                        if(l.startsWith("Content-Range: "))range=l.substring(15);
                    }
                    boolean append=status.startsWith("HTTP/1.1 206 ")&&start>0&&tag.equals(get("tag"));
                    // Older peers omit Content-Range. Both versions still require the full archive SHA-256.
                    if(append&&range!=null&&!Transfer.validRange(range,start,count))throw new IOException("Не совпало смещение архива");
                    if(!append&&!status.startsWith("HTTP/1.1 200 ")||count<0||count>getFilesDir().getUsableSpace()-16000000||!tag.matches("[a-f0-9]{64}"))throw new IOException("Ошибка данных или мало места");
                    if(!append&&start>0)return false;
                    if(job!=transferId)return false;
                    File target=replace?File.createTempFile("incoming-",".part",getFilesDir()):partial;
                    try{
                        if(!replace)put("tag",tag);
                        try(FileOutputStream out=new FileOutputStream(target,append)){
                            Transfer.copy(in,out,count,append?start:0,()->job!=transferId,meter(job,"Получение"));
                            out.getFD().sync();
                        }catch(IOException failure){
                            if(target.length()>0&&job==transferId){
                                if(replace)java.nio.file.Files.move(target.toPath(),partial.toPath(),
                                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                                prefs.edit().putString("tag",tag).putString("checkpoint",checkpoint(partial,tag)).commit();
                                status(job,"Связь прервана. Сохранено "+partial.length()+" байт. Восстановите Wi-Fi и выберите «Принять или продолжить».");
                            }
                            throw failure;
                        }
                        if(!digest(target).equals(tag)){
                            if(!replace){put("tag","");put("checkpoint","");}
                            throw new IOException("Не совпала SHA-256");
                        }
                        if(job!=transferId)throw new InterruptedIOException("Остановлено");
                        if(replace)java.nio.file.Files.move(target.toPath(),partial.toPath(),
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                        prefs.edit().putString("tag",tag).remove("checkpoint").apply();
                    }finally{if(replace)target.delete();}
                }return true;
            }finally{busy=false;}
        },done->{if(job!=transferId)return;
            if(!done){info.setText("Копия изменилась или нет подтверждённой контрольной точки");
                confirm("Предыдущая загрузка останется на устройстве до подтверждения. Начать заново и заменить временную копию?",()->{if(job==transferId&&!busy&&!sending)receive(value,true);});return;}
            info.setText("SHA-256 архива совпадает · "+partial.length()+" байт\n"+get("tag"));
            menu("Получено",new String[]{"Сравнить с папкой и извлечь","Сохранить ZIP"},k->{
                if(k==0)startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),4);
                else save("Most.zip","application/zip",3);
            });});
    }
    synchronized void close(){
        transferId++;sending=false;
        timer.removeCallbacks(expire);
        try{if(server!=null)server.close();}catch(IOException ignored){}
        try{if(active!=null)active.close();}catch(IOException ignored){}
        server=null;active=null;
        if(decision!=null)decision.countDown();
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
        String path,hash,state,output;long size;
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
    List<Item> compareTree(Uri tree,int job)throws Exception{
        if(!partial.isFile()||!digest(partial).equals(get("tag")))throw new IOException("Нужен полностью полученный ZIP");
        ArrayList<Item> items=new ArrayList<>();long budget=2L<<30;
        try(ZipFile z=new ZipFile(partial)){
            Enumeration<? extends ZipEntry> entries=z.entries();
            while(entries.hasMoreElements()){
                ZipEntry e=entries.nextElement();if(e.isDirectory())continue;
                if(items.size()>=500||e.getSize()<0||(budget-=e.getSize())<0)throw new IOException("До 500 файлов и 2 ГиБ");
                Item item=new Item(e.getName());item.size=e.getSize();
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
                items.add(item);
            }
        }return items;
    }
    void inspectTree(Uri tree){
        int job=transferId;String tag=get("tag");busy=true;
        work(()->{try{return compareTree(tree,job);}finally{busy=false;}},items->{
            if(job!=transferId||busy||sending)return;
            String[] labels=new String[items.size()];boolean[] choose=new boolean[items.size()];
            for(int i=0;i<items.size();i++){
                Item x=items.get(i);labels[i]=x.state+" • "+x.path+(x.output.equals(new File(x.path).getName())?"":"\nВторая версия • "+x.output)+" • "+x.size+" Б\nSHA-256 "+x.hash;
                choose[i]=!"Совпадает".equals(x.state);
            }
            new ru.tools.FieldDialog(this).setTitle("Снять флажок — пропустить. При конфликте сохранятся обе версии")
                .setMultiChoiceItems(labels,choose,(d,i,v)->choose[i]=v).setNegativeButton("Отмена",null)
                .setPositiveButton("Извлечь",(d,k)->{
                    if(busy||sending||job!=transferId)return;
                    busy=true;work(()->{
                        int count=0;
                        try(ZipFile z=new ZipFile(partial)){
                            if(!digest(partial).equals(tag))throw new IOException("Архив изменился");
                            for(int i=0;i<items.size();i++)if(choose[i]){
                                Item x=items.get(i);String name=x.output;
                                if("Совпадает".equals(x.state))continue;
                                Uri dir=parent(tree,x.path,true);
                                Uri occupied=child(tree,dir,name);
                                if(occupied!=null){
                                    if(x.hash.equals(stream(getContentResolver().openInputStream(occupied),null,2L<<30,job)))continue;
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
                                    count++;
                                }catch(Exception e){try{DocumentsContract.deleteDocument(getContentResolver(),target);}catch(Exception ignored){}throw e;}
                            }
                        }finally{busy=false;}
                        return count;
                    },count->{
                            info.setText("Сохранено и сверено • "+count);
                            menu("Проверка завершена",new String[]{"Предложить эту папку в обратную сторону","Завершить"},index->{
                                if(index==0)prepare(2,new Intent().setData(tree));
                            });
                        });
                }).show();
        });
    }
}
