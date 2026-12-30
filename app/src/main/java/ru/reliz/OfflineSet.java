package ru.reliz;

import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** APK copies in a separate SAF directory. Keep the trusted index in app storage too. */
final class OfflineSet {
    private final Main host;
    private final ContentResolver resolver;
    private final SharedPreferences prefs;
    private final List<JSONObject> selected=new ArrayList<>();
    OfflineSet(Main host){
        this.host=host;resolver=host.getContentResolver();prefs=host.prefs;
    }
    private File file(JSONObject row){return new File(host.getCacheDir(),row.optString("id")+".apk");}
    void remember(Uri uri,String name,String url,String version)throws Exception{
        String id=uri.getPathSegments().get(0);
        java.net.URL source=new java.net.URL(url);
        if(source.getQuery()!=null||source.getRef()!=null)return;
        JSONObject row=new JSONObject().put("id",id).put("name",name).put("url",url).put("version",version);
        row.put("sha256",Assets.readSeal(file(row)));
        prefs.edit().putString("apk."+id,row.toString()).apply();
    }
    void show(){
        host.menu("Офлайн-набор",new String[]{"Создать из APK в кэше • до 24 ч","Сверить последний набор без сети"},i->{
            if(i==1)host.work(()->verify(prefs.getString("offlineIndex","")),s->host.say("SHA-256 совпадает • "+s+" APK"));
            else choose();
        });
    }
    private void choose(){
        selected.clear();
        List<JSONObject> rows=new ArrayList<>();List<String> names=new ArrayList<>();
        // apk.rule.*, apk.pin.* and apk.floor.* are subscription settings, not cache entries.
        for(Map.Entry<String,?> entry:prefs.getAll().entrySet())try{
            String key=entry.getKey();
            if(!key.startsWith("apk.")||!(entry.getValue() instanceof String))continue;
            String id=key.substring(4);
            if(!id.matches("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}"))continue;
            JSONObject row=new JSONObject((String)entry.getValue());
            if(!id.equals(row.optString("id")))continue;
            File apk=file(row);
            if(!apk.isFile()||System.currentTimeMillis()-apk.lastModified()>Assets.TTL){prefs.edit().remove(key).apply();continue;}
            String title=row.getString("name")+" • "+row.getString("version");
            if(!row.optString("sha256").matches("(?i)[a-f0-9]{64}"))continue;
            rows.add(row);names.add(title);
        }catch(JSONException ignored){}
        if(rows.isEmpty()){host.say("Сначала загрузите APK с постоянными адресами");return;}
        boolean[] checked=new boolean[rows.size()];
        new ru.tools.FieldDialog(host).setTitle("Скопировать APK и ведомость с адресами и SHA-256")
            .setMultiChoiceItems(names.toArray(new String[0]),checked,(d,i,on)->checked[i]=on)
            .setNegativeButton("Отмена",null).setPositiveButton("Выбрать папку",(d,k)->{
                for(int i=0;i<checked.length;i++)if(checked[i])selected.add(rows.get(i));
                if(!selected.isEmpty())host.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),677);
            }).show();
    }
    private Uri create(Uri parent,String mime,String name)throws Exception{
        Uri result=DocumentsContract.createDocument(resolver,parent,mime,name);
        if(result==null)throw new IOException("Носитель не создал "+name);
        return result;
    }
    void export(Uri tree){
        if(selected.isEmpty())return;
        List<JSONObject> rows=new ArrayList<>(selected);selected.clear();
        host.persist(tree);
        host.work(()->{
            Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            Uri dir=create(parent,DocumentsContract.Document.MIME_TYPE_DIR,"Atlas-"+System.currentTimeMillis());
            JSONArray index=new JSONArray(),publicList=new JSONArray();
            byte[] block=new byte[65536];
            for(JSONObject row:rows){
                File apk=file(row);
                Assets.verify(apk,row.getString("sha256"));
                String name="update-"+(index.length()+1)+".apk";
                Uri dest=create(dir,"application/vnd.android.package-archive",name);
                try(InputStream in=new FileInputStream(apk);OutputStream out=resolver.openOutputStream(dest,"w")){
                    int n;while((n=in.read(block))!=-1)out.write(block,0,n);
                }
                JSONObject entry=new JSONObject(row,new String[]{"name","version","url","sha256"}).put("file",name);
                publicList.put(entry);index.put(new JSONObject().put("uri",dest.toString()).put("sha256",entry.getString("sha256")));
            }
            int count=verify(index.toString());
            Uri note=create(dir,"application/json","releases.json");
            try(OutputStream out=resolver.openOutputStream(note,"w")){out.write(publicList.toString(2).getBytes(StandardCharsets.UTF_8));}
            prefs.edit().putString("offlineIndex",index.toString()).apply();
            return count;
        },count->host.say("Скопировано и проверено • "+count+" APK"));
    }
    private int verify(String raw)throws Exception{
        if(raw.isEmpty())throw new IOException("Сначала создайте набор");
        JSONArray index=new JSONArray(raw);
        if(index.length()==0)throw new IOException("В наборе нет APK для проверки");
        for(int i=0;i<index.length();i++){
            JSONObject entry=index.getJSONObject(i);MessageDigest hash=MessageDigest.getInstance("SHA-256");
            try(InputStream in=resolver.openInputStream(Uri.parse(entry.getString("uri")))){
                byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)hash.update(buffer,0,n);
            }
            StringBuilder result=new StringBuilder();
            for(byte b:hash.digest())result.append(String.format(Locale.ROOT,"%02x",b&255));
            if(!entry.getString("sha256").equals(result.toString()))throw new IOException("Копия "+(i+1)+" изменилась");
        }
        return index.length();
    }
}
