package ru.atlas;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static ru.atlas.FlipperFiles.*;

/** Only public catalog metadata and release-channel packages. No hardware identifiers are sent. */
final class FlipperRelease {
    static final String SITE="https://update.flipperzero.one";
    static final String CHANNEL=SITE+"/firmware/directory.json";
    static final String CATALOG="https://catalog.flipperzero.one/api/v0/1/application";
    final String target,version,url,sha;
    private FlipperRelease(String target,String version,String url,String sha){
        this.target=target;this.version=version;this.url=url;this.sha=sha;
    }
    static void fetch(String url,byte[] query,OutputStream out,int max)throws IOException{
        HttpsURLConnection connection=(HttpsURLConnection)new URL(url).openConnection();
        try{
            connection.setUseCaches(false);connection.setConnectTimeout(10000);connection.setReadTimeout(22000);
            connection.setInstanceFollowRedirects(false);
            if(query!=null){
                connection.setRequestMethod("POST");connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json");
                connection.setFixedLengthStreamingMode(query.length);
                try(OutputStream body=connection.getOutputStream()){body.write(query);}
            }
            int code=connection.getResponseCode();
            if(code!=200)throw new IOException("Сервис Flipper вернул HTTP "+code);
            try(InputStream in=connection.getInputStream()){Ops.pipe(in,out,max);}
        }finally{connection.disconnect();}
    }
    static String json(String url,byte[] query)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        fetch(url,query,data,3<<20);return data.toString("UTF-8");
    }
    static final class App {
        final String title,version,note,alias;
        App(JSONObject app)throws JSONException{
            JSONObject m=app.getJSONObject("current_version");
            title=m.getString("name");version=m.optString("version","");note=m.optString("short_description","");alias=app.optString("alias","");
        }
    }
    static List<App> apps(String data)throws JSONException{
        JSONArray values=new JSONArray(data);
        List<App> list=new ArrayList<>();
        for(int i=0;i<values.length()&&i<20;i++)list.add(new App(values.getJSONObject(i)));
        return list;
    }
    static List<App> catalog(String query,int page)throws Exception{
        JSONObject request=new JSONObject().put("limit",20).put("offset",20*page);
        if(!query.isEmpty())request.put("query",query);
        return apps(json(CATALOG,request.toString().getBytes(UTF_8)));
    }
    static String model(Map<String,String> device)throws IOException{
        String hw=device.get("hardware_target");
        if(!("7".equals(hw)||"18".equals(hw))||!hw.equals(device.get("firmware_target")))
            throw new IOException("Платформа устройства не подтверждена");
        return "f"+hw;
    }
    static FlipperRelease find(String data,String target)throws Exception{
        JSONArray channels=new JSONObject(data).getJSONArray("channels");
        for(int i=0;i<channels.length();i++){
            JSONObject c=channels.getJSONObject(i);if(!"release".equals(c.optString("id")))continue;
            JSONObject latest=c.getJSONArray("versions").getJSONObject(0);String v=latest.getString("version");
            if(!v.matches("[0-9]{1,6}([.][0-9]{1,6}){2}"))throw new IOException("Неизвестный формат версии");
            JSONArray files=latest.getJSONArray("files");
            for(int j=0;j<files.length();j++){
                JSONObject f=files.getJSONObject(j);
                if(!target.equals(f.optString("target"))||!"update_tgz".equals(f.optString("type")))continue;
                String hash=f.getString("sha256"),url=f.getString("url");
                String expected=SITE+"/builds/firmware/"+v+"/flipper-z-"+target+"-update-"+v+".tgz";
                if(!hash.matches("[0-9a-f]{64}")||!expected.equals(url))throw new IOException("Некорректные реквизиты обновления");
                return new FlipperRelease(target,v,url,hash);
            }
        }
        throw new IOException("Нет стабильного выпуска для "+target);
    }
    boolean newer(String installed)throws IOException{
        if(installed==null||!installed.matches("[0-9]{1,6}([.][0-9]{1,6}){2}"))
            throw new IOException("Невозможно сравнить версии. Воспользуйтесь официальным обновлением Flipper");
        String[] current=installed.split("[.]"),candidate=version.split("[.]");
        for(int i=0;i<3;i++){
            int cmp=Integer.compare(Integer.parseInt(candidate[i]),Integer.parseInt(current[i]));
            if(cmp!=0)return cmp>0;
        }
        return false;
    }
    void checkFor(FlipperRpc rpc)throws IOException{
        Map<String,String> device=rpc.device();
        if(!target.equals(model(device))||!newer(device.get("firmware_version")))throw new IOException("Устройство или версия изменились");
        String percent=rpc.power().get("charge_level");
        if(percent==null||!percent.matches("[0-9]{1,3}")||Integer.parseInt(percent)<50||Integer.parseInt(percent)>100)
            throw new IOException("Для обновления нужен подтверждённый заряд не менее 50 %");
    }
    private static String field(byte[] data,int offset,int len){
        int i=0;while(i<len&&data[offset+i]!=0)i++;
        return new String(data,offset,i,UTF_8);
    }
    private static boolean zero(byte[] data){
        for(byte b:data)if(b!=0)return false;return true;
    }
    // The official TGZ contains a single directory with regular files. Reject links and extensions.
    Map<String,File> unpack(File tgz,File dir)throws IOException{
        if(!sha.equals(hex(Ops.digest(tgz))))throw new IOException("SHA-256 не совпадает. Обновление остановлено");
        Map<String,File> files=new LinkedHashMap<>();long total=0;
        String prefix=target+"-update-"+version+"/";
        try(DataInputStream in=new DataInputStream(new GZIPInputStream(new BufferedInputStream(new FileInputStream(tgz))))){
            byte[] header=new byte[512];
            for(int idx=0;;idx++){
                Ops.check();in.readFully(header);
                if(zero(header)){
                    in.readFully(header);if(!zero(header))throw FlipperRpc.bad();
                    int pad=0,b;while((b=in.read())!=-1)if(++pad>65536||b!=0)throw FlipperRpc.bad();
                    break;
                }
                if(idx>=32||header[345]!=0)throw new IOException("Неподдерживаемая структура пакета");
                String name=field(header,0,100);
                if(!name.startsWith(prefix))throw new IOException("Пакет для другой платформы");
                String length=field(header,124,12).trim();
                if(!length.matches("[0-7]{1,11}"))throw FlipperRpc.bad();
                long size=Long.parseLong(length,8);
                if(name.equals(prefix)&&header[156]=='5'&&size==0)continue;
                name=name.substring(prefix.length());
                if((header[156]!=0&&header[156]!='0')||!name.matches("[a-zA-Z0-9_-]+[.][a-zA-Z0-9]+")||files.containsKey(name)
                    ||(total+=size)>64L*1024*1024)throw new IOException("Состав пакета не поддерживается");
                File file=Ops.child(dir,name);
                try(OutputStream out=new FileOutputStream(file)){
                    byte[] block=new byte[16384];
                    for(long left=size;left>0;){
                        Ops.check();int n=(int)Math.min(block.length,left);in.readFully(block,0,n);out.write(block,0,n);left-=n;
                    }
                }
                in.readFully(header,0,(int)((512-size%512)%512));files.put(name,file);
            }
        }
        File fuf=files.get("update.fuf");
        if(fuf==null||fuf.length()>65536||!files.containsKey("updater.bin")||!files.containsKey("firmware.dfu"))
            throw new IOException("Неполный пакет обновления");
        String config=new String(java.nio.file.Files.readAllBytes(fuf.toPath()),UTF_8).replace("\r","")+"\n";
        if(!config.startsWith("Filetype: Flipper firmware upgrade configuration\n")||
            !config.contains("\nTarget: "+target.substring(1)+"\n")||!config.contains("\nInfo: "+version+"\n"))
            throw new IOException("Описание прошивки не совпадает с выпуском");
        return files;
    }
    static final class Prepared {
        final String manifest;
        final FlipperRelease release;
        private final FlipperRpc session;
        private final Map<String,String> digest;
        private Prepared(FlipperRpc rpc,FlipperRelease release,String dir,Map<String,String> digest){
            this.session=rpc;this.release=release;manifest=dir+"/update.fuf";this.digest=digest;
        }
        void checkFor(FlipperRpc rpc)throws IOException{
            if(rpc!=session)throw new IOException("Соединение изменилось");
            release.checkFor(rpc);
            for(Map.Entry<String,String> file:digest.entrySet()){
                if(!file.getValue().equalsIgnoreCase(rpc.md5(file.getKey())))throw new IOException("Пакет изменился на карте");
            }
        }
    }
    Prepared prepare(FlipperRpc rpc,File cache,Progress progress)throws IOException{
        checkFor(rpc);
        File dir=Ops.child(cache,"atlas-fw-"+tag());
        if(!dir.mkdir())throw new IOException("Нет места для подготовки");
        try{
            File tgz=new File(dir,"package.tgz");
            progress.show("Загрузка с update.flipperzero.one");
            try(OutputStream out=new FileOutputStream(tgz)){fetch(url,null,out,32<<20);}
            return stage(rpc,tgz,dir,progress);
        }finally{Ops.discard(dir);}
    }
    Prepared stage(FlipperRpc rpc,File tgz,File dir,Progress progress)throws IOException{
        checkFor(rpc);
        progress.show("Проверка выпуска и SHA-256");
        Map<String,File> files=unpack(tgz,dir);
        long required=8L<<20;
        for(File f:files.values())required+=f.length();
        free(rpc,required);
        if(!rpc.exists("/ext/update"))rpc.mkdir("/ext/update");
        String dest="/ext/update/Atlas-"+tag();vacant(rpc,dest);rpc.mkdir(dest);
        Map<String,String> digest=new LinkedHashMap<>();
        for(String name:files.keySet()){
            String path=join(dest,name);
            progress.show("Подготовка · "+name);
            File file=files.get(name);
            MessageDigest md=hash("MD5");
            try(InputStream in=new FileInputStream(file)){
                byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)md.update(b,0,n);
            }
            upload(rpc,file,path);digest.put(path,hex(md.digest()));
        }
        return new Prepared(rpc,this,dest,digest);
    }
}
