package ru.atlas;

import android.app.AlertDialog;
import android.content.Context;
import ru.tools.Downloads;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.URI;
import java.util.*;
import javax.net.ssl.*;
import java.security.MessageDigest;
import jcifs.CIFSContext;
import jcifs.context.BaseContext;
import jcifs.config.PropertyConfiguration;
import jcifs.smb.*;
import com.jcraft.jsch.*;
import org.apache.commons.net.ftp.*;
import okhttp3.*;
import org.xmlpull.v1.XmlPullParser;

final class Server {
    final URI base;final String user,pass,pin,kind;
    Server(String address,String user,String pass,String pin)throws Exception{
        base=new URI(address.endsWith("/")?address:address+"/");
        this.user=user;this.pass=pass;this.pin=pin;kind=base.getScheme();
        if(base.getHost()==null||base.getRawUserInfo()!=null||base.getQuery()!=null||base.getFragment()!=null||
            !Arrays.asList("https","sftp","smb","ftps","ftp").contains(kind)||base.getPort()>65535)
            throw new IOException("Укажите адрес сервера с протоколом и папкой. Введите логин отдельно.");
        for(String value:new String[]{base.getPath(),user,pass})if(value.matches("(?s).*[\\r\\n\\x00].*"))throw new IOException("Недопустимые символы");
        if(kind.equals("sftp")&&!pin.startsWith("SHA256:"))throw new IOException("Укажите отпечаток ключа сервера SHA256 от администратора");
        if(kind.equals("smb")&&base.getPath().equals("/"))throw new IOException("Укажите имя общего ресурса SMB");
    }
    static void dialog(FilesActivity h,File upload){
        if(upload!=null&&!upload.isFile()){h.toast("Сначала упакуйте папку");return;}
        LinearLayout form=h.box(false);form.setPadding(h.dp(18),0,h.dp(18),0);
        form.addView(h.text("https:// для WebDAV, smb://, sftp://, ftps:// или ftp://. Укажите путь к папке. FTP передаёт данные открыто.",14,h.DIM));
        EditText uri=h.field("https://server/path/",""),login=h.field("Логин",""),password=h.field("Пароль",""),finger=h.field("SFTP • SHA256:…","");
        ru.tools.Fields.label(uri,"Сервер");ru.tools.Fields.label(finger,"Отпечаток");password.setInputType(129);password.setSaveEnabled(false);
        for(EditText e:new EditText[]{uri,login,password,finger})form.addView(e);
        ScrollView scroll=new ScrollView(h);scroll.addView(form);
        AlertDialog dialog=new ru.tools.FieldDialog(h).setTitle("Сетевой сервер").setView(scroll).setPositiveButton("Открыть",null).setNegativeButton("Отмена",null).create();
        dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
        dialog.getButton(-1).setOnClickListener(v->{
            try{
                Server s=new Server(uri.getText().toString().trim(),login.getText().toString(),password.getText().toString(),finger.getText().toString().trim());
                password.setText("");dialog.dismiss();
                if(s.kind.equals("ftp"))h.confirm("FTP без шифрования","Логин, пароль и файлы будут переданы открытым текстом.","Продолжить",()->s.show(h,"",upload));
                else s.show(h,"",upload);
            }catch(Exception ex){h.error(ex);}
        });
    }
    void show(FilesActivity h,String dir,File upload){
        h.task("Подключение к "+base.getHost(),()->transfer(dir,null,null,null),entries->{
            List<String> names=new ArrayList<>();names.add(dir.isEmpty()?"Обновить":"↑ Вверх");
            if(upload!=null)names.add("↑ Отправить "+upload.getName());
            for(String name:entries.keySet())names.add((entries.get(name)?"▸  ":"")+name);
            h.choose(base.getHost()+base.getPath()+dir,names.toArray(new String[0]),i->{
                if(i==0){show(h,dir.substring(0,dir.lastIndexOf('/',dir.length()-2)+1),upload);return;}
                if(upload!=null&&i==1){
                    if(entries.containsKey(upload.getName())){h.toast("Имя занято");return;}
                    h.confirm("Отправить копию?",upload+"\n→ "+base.getHost()+base.getPath()+dir,"Отправить",()->h.task("Отправка",()->{
                        transfer(dir,Ops.name(upload.getName()),upload,null);return true;
                    },ok->h.toast("Передача завершена")));return;
                }
                String name=new ArrayList<>(entries.keySet()).get(i-(upload==null?1:2));
                if(entries.get(name)){show(h,dir+name+"/",upload);return;}
                File folder=h.dir;
                Runnable start=()->h.task("Загрузка",()->{
                    downloadTo(h,dir,name,Ops.child(folder,name));
                    return true;
                },ok->h.go(folder));
                new ru.tools.FieldDialog(h).setTitle("Скачать "+name+"?").setMessage(folder.getPath())
                    .setPositiveButton("Скачать",(d,n)->start.run())
                    .setNeutralButton("Скачать и открыть очередь",(d,n)->{
                        start.run();h.startActivity(new android.content.Intent(h,ru.torrent.DownloadPage.class));
                    }).setNegativeButton("Отмена",null).show();
            });
        });
    }
    private void downloadTo(Context c,String dir,String name,File out)throws Exception{
        String protocol=kind.equals("https")?"HTTPS · WebDAV":kind.toUpperCase(Locale.ROOT);
        Downloads.Retry retry=(kind.equals("https")||kind.equals("sftp")&&key==null)?
            retryPrompt(base,dir,name,pin,out):null;
        Downloads.run(protocol,name,base.toASCIIString(),-1,retry,()->{
            if(out.exists()||java.nio.file.Files.isSymbolicLink(out.toPath()))throw new IOException("Имя занято");
            if(kind.equals("https")){resume(c,dir,name,out);return null;}
            File tmp=File.createTempFile(".server",".part",out.getParentFile());
            try{transfer(dir,name,null,tmp);Downloads.commitFile();Ops.move(tmp,out);}
            finally{tmp.delete();}
            return null;
        });
    }
    // Deliberately static: history must not retain the old Server, password or Activity.
    private static Downloads.Retry retryPrompt(URI address,String dir,String name,String pin,File out){
        return host->{
            LinearLayout form=ru.tools.Fields.body(host);
            form.addView(ru.tools.Fields.note(host,"Повторная загрузка с "+address.getHost()+". Введите данные заново."));
            EditText login=new EditText(host),password=new EditText(host);
            for(EditText field:new EditText[]{login,password}){
                field.setSingleLine(true);field.setSaveEnabled(false);
                field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);form.addView(field);
            }
            password.setInputType(129);
            login.setHint("Логин");password.setHint("Пароль");
            AlertDialog prompt=new ru.tools.FieldDialog(host).setTitle("Повторить загрузку?").setView(form)
                .setNegativeButton("Отмена",null).setPositiveButton("Загрузить",(d,i)->{
                    String user=login.getText().toString(),pass=password.getText().toString();
                    Downloads.repeat(host,()->{
                        new Server(address.toASCIIString(),user,pass,pin).downloadTo(host.getApplicationContext(),dir,name,out);
                        return null;
                    });
                }).create();
            prompt.setOnDismissListener(d->{login.setText("");password.setText("");});
            prompt.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            prompt.show();
        };
    }
    static void entry(Map<String,Boolean> map,String name,boolean folder)throws IOException{
        if(name.equals(".")||name.equals("..")||name.isEmpty())return;
        if(map.size()>=20000)throw new IOException("Слишком много объектов");
        map.put(Ops.name(name),folder);
    }
    static void download(InputStream stream,File target)throws IOException{
        if(stream==null)throw new IOException("Нет доступа к файлу");
        try(InputStream in=ru.tools.Downloads.track(stream);OutputStream out=new FileOutputStream(target)){
            Ops.pipe(in,out,Math.max(0,target.getUsableSpace()-(16L<<20)));
        }
    }
    static void upload(File file,OutputStream stream)throws IOException{
        if(stream==null)throw new IOException("Запись недоступна");
        try(OutputStream out=stream;InputStream in=new FileInputStream(file)){Ops.pipe(in,out,Long.MAX_VALUE);}
    }
    int port(int fallback){return base.getPort()<0?fallback:base.getPort();}
    Map<String,Boolean> transfer(String dir,String name,File send,File get)throws Exception{
        Map<String,Boolean> items=new TreeMap<>();
        String path=base.getPath()+dir+(name==null?"":name);
        URI endpoint=new URI(kind,null,base.getHost(),base.getPort(),path,null,null);
        if(kind.equals("https"))dav(endpoint,name,send,get,items);
        else if(kind.equals("sftp"))sftp(path,name,send,get,items);
        else if(kind.equals("smb")){
            Properties opts=new Properties();
            opts.put("jcifs.smb.client.minVersion","SMB202");opts.put("jcifs.smb.client.maxVersion","SMB311");
            opts.put("jcifs.smb.client.enableSMB2","true");opts.put("jcifs.smb.client.disableSMB1","true");
            opts.put("jcifs.smb.client.signingEnforced","true");
            CIFSContext ctx=new BaseContext(new PropertyConfiguration(opts)).withCredentials(new NtlmPasswordAuthenticator(user,pass));
            try(SmbFile f=new SmbFile(endpoint.toASCIIString(),ctx)){
                if(name==null){for(SmbFile x:f.listFiles())try(SmbFile resource=x){entry(items,x.getName().replaceFirst("/$",""),x.isDirectory());}}
                else if(send!=null){f.createNewFile();upload(send,f.getOutputStream());}
                else download(f.getInputStream(),get);
            }finally{ctx.close();}
        }else{
            FTPClient client;
            if(kind.equals("ftps")){
                FTPSClient tls=new FTPSClient(false,SSLContext.getDefault());tls.setEndpointCheckingEnabled(true);client=tls;
            }else client=new FTPClient();
            client.setConnectTimeout(12000);client.setDefaultTimeout(20000);client.setDataTimeout(java.time.Duration.ofSeconds(30));client.setControlEncoding("UTF-8");
            try{
                client.connect(base.getHost(),port(21));
                if(!client.login(user,pass))throw new IOException("Вход не выполнен");
                if(client instanceof FTPSClient){((FTPSClient)client).execPBSZ(0);((FTPSClient)client).execPROT("P");}
                client.enterLocalPassiveMode();if(!client.setFileType(FTP.BINARY_FILE_TYPE))throw new IOException("Режим передачи недоступен");
                if(!client.changeWorkingDirectory(base.getPath()+dir))throw new IOException("Папка недоступна");
                if(name==null){
                    for(FTPFile f:client.listFiles())if(f.isFile()||f.isDirectory())entry(items,f.getName(),f.isDirectory());
                    if(!FTPReply.isPositiveCompletion(client.getReplyCode()))throw new IOException("Ошибка списка");
                }else{
                    if(send!=null){
                        String[] matches=client.listNames(name);
                        if(matches!=null&&matches.length>0)throw new IOException("Имя занято");
                        if(matches==null&&client.getReplyCode()!=550)throw new IOException("Не удалось проверить имя");
                        upload(send,client.storeFileStream(name));
                    }else download(client.retrieveFileStream(name),get);
                    if(!client.completePendingCommand())throw new IOException("Передача не подтверждена");
                }
            }finally{if(client.isConnected())client.disconnect();}
        }
        return items;
    }
    android.content.ContentResolver keys;
    android.net.Uri key;
    Session newSession()throws Exception{
        JSch j=new JSch();
        j.setHostKeyRepository(new HostKeyRepository(){
            public int check(String host,byte[] key){
                try{
                    String fp="SHA256:"+Base64.getEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(key));
                    if(fp.equals(pin))return OK;
                }catch(Exception ignored){}
                return CHANGED;
            }
            public void add(HostKey k,UserInfo u){}
            public void remove(String h,String t){}
            public void remove(String h,String t,byte[] k){}
            public String getKnownHostsRepositoryID(){return "SHA256";}
            public HostKey[] getHostKey(){return new HostKey[0];}
            public HostKey[] getHostKey(String h,String t){return getHostKey();}
        });
        Session session=j.getSession(user,base.getHost(),port(22));if(key==null)session.setPassword(pass);
        else {
            byte[] secret=new byte[65537],phrase=pass.getBytes("UTF-8");
            try(InputStream input=keys.openInputStream(key)){
                if(input==null)throw new IOException("Нет доступа к ключу");
                int n=0;
                while(n<secret.length){int count=input.read(secret,n,secret.length-n);if(count<0)break;n+=count;}
                if(n==0||n>65536)throw new IOException("Неверный размер файла ключа");
                byte[] bytes=Arrays.copyOf(secret,n);
                try{j.addIdentity("atlas",bytes,null,phrase.length==0?null:phrase);}finally{Arrays.fill(bytes,(byte)0);}
            }finally{Arrays.fill(secret,(byte)0);Arrays.fill(phrase,(byte)0);}
        }
        session.setConfig("StrictHostKeyChecking","yes");session.setConfig("PreferredAuthentications",key==null?"password":"publickey");
        session.setTimeout(20000);
        return session;
    }
    void sftp(String path,String name,File send,File get,Map<String,Boolean> items)throws Exception{
        Session session=newSession();
        try{
            session.connect(15000);ChannelSftp c=(ChannelSftp)session.openChannel("sftp");c.connect(12000);
            String safe=path.replace("\\","\\\\").replace("*","\\*").replace("?","\\?");
            if(name==null){
                for(ChannelSftp.LsEntry e:c.ls(safe))if(!e.getAttrs().isLink())entry(items,e.getFilename(),e.getAttrs().isDir());
            }else if(send!=null){
                try{c.lstat(safe);throw new IOException("Имя занято");}catch(SftpException e){if(e.id!=ChannelSftp.SSH_FX_NO_SUCH_FILE)throw e;}
                upload(send,c.put(safe));
            }else{
                SftpATTRS attrs=c.lstat(safe);
                if(attrs.isLink()||attrs.isDir())throw new IOException("Нужен обычный файл");
                Downloads.progress(0,attrs.getSize());
                download(c.get(safe),get);
                if(get.length()!=attrs.getSize())throw new IOException("Размер изменился. Повторите загрузку");
            }
        }finally{session.disconnect();}
    }
    void resume(Context h,String dir,String name,File dest)throws Exception{
        android.content.SharedPreferences settings=h.getSharedPreferences("settings",Context.MODE_PRIVATE);
        URI endpoint=new URI(kind,null,base.getHost(),base.getPort(),base.getPath()+dir+name,null,null);
        String key="webdav-"+UUID.nameUUIDFromBytes((endpoint.toASCIIString()+"\n"+user).getBytes("UTF-8"));
        File part=new File(h.getCacheDir(),key+".part");
        String etag=settings.getString(key,"");long start=etag.isEmpty()?0:part.length();
        OkHttpClient client=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build();
        Request.Builder req=new Request.Builder().url(endpoint.toASCIIString()).header("Accept-Encoding","identity");
        if(!user.isEmpty())req.header("Authorization",Credentials.basic(user,pass,java.nio.charset.StandardCharsets.UTF_8));
        if(start>0)req.header("Range","bytes="+start+"-").header("If-Range",etag);
        synchronized(Server.class){
            try(Response r=client.newCall(req.build()).execute()){
                String tag=r.header("ETag","");boolean append=r.code()==206;
                if(r.code()==416){part.delete();settings.edit().remove(key).apply();throw new IOException("Размер изменился. Повторите загрузку");}
                if(!append&&r.code()!=200)throw new IOException("WebDAV HTTP "+r.code());
                String range=r.header("Content-Range","");
                if(append&&(start==0||!tag.equals(etag)||!range.startsWith("bytes "+start+"-")||part.length()!=start))throw new IOException("Сервер не подтвердил смещение");
                if(!append)start=0;
                Downloads.progress(start,r.body().contentLength()<0?-1:start+r.body().contentLength());
                try(InputStream in=ru.tools.Downloads.track(r.body().byteStream());OutputStream out=new FileOutputStream(part,append)){
                    settings.edit().putString(key,tag.startsWith("\"")?tag:"").apply();
                    long got=Ops.pipe(in,out,Math.max(0,part.getUsableSpace()-(16L<<20)));
                    if(r.body().contentLength()>=0&&got!=r.body().contentLength()||append&&!range.endsWith("/"+(start+got)))throw new IOException("Загрузка прервана. Повторно выберите файл");
                }
            }
            Downloads.commitFile();
            File tmp=Ops.child(dest.getParentFile(),".dav-"+UUID.randomUUID());
            try{Ops.copy(part,tmp,text->{if(h instanceof FilesActivity)((FilesActivity)h).progress(text);},0);Ops.move(tmp,dest);}finally{Ops.discard(tmp);}
            part.delete();settings.edit().remove(key).apply();
        }
    }
    void dav(URI endpoint,String name,File send,File get,Map<String,Boolean> items)throws Exception{
        OkHttpClient http=new OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).build();
        Request.Builder req=new Request.Builder().url(endpoint.toASCIIString());
        if(!user.isEmpty())req.header("Authorization",Credentials.basic(user,pass,java.nio.charset.StandardCharsets.UTF_8));
        if(name==null)req.header("Depth","1").method("PROPFIND",RequestBody.create(MediaType.parse("application/xml"),"<propfind xmlns='DAV:'><prop><resourcetype/></prop></propfind>"));
        else if(send!=null)req.header("If-None-Match","*").put(RequestBody.create(MediaType.parse("application/octet-stream"),send));
        try(Response response=http.newCall(req.build()).execute()){
            if(!response.isSuccessful())throw new IOException("WebDAV HTTP "+response.code());
            if(send!=null)return;
            if(get!=null){download(response.body().byteStream(),get);return;}
            XmlPullParser xml=android.util.Xml.newPullParser();xml.setInput(response.body().byteStream(),null);
            String href=null;boolean folder=false;
            for(int event=xml.getEventType();event!=XmlPullParser.END_DOCUMENT;event=xml.next()){
                Ops.check();String tag=xml.getName();
                if(event==XmlPullParser.START_TAG){
                    if("response".equals(tag)){href=null;folder=false;}
                    if("href".equals(tag)&&href==null)href=xml.nextText();
                    if("collection".equals(tag))folder=true;
                }else if(event==XmlPullParser.END_TAG&&"response".equals(tag)&&href!=null){
                    String p=endpoint.resolve(href).getPath();
                    if(!p.startsWith(endpoint.getPath()))continue;
                    String child=p.substring(endpoint.getPath().length()).replaceFirst("/$","");
                    if(!child.contains("/"))entry(items,child,folder);
                }
            }
        }
    }
}
