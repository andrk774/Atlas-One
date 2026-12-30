package ru.drive;

import android.content.*;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.util.Xml;
import org.json.*;
import org.xmlpull.v1.XmlPullParser;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Library {
    static final String MUSIC="Музыка", LIVE="Радио", BOOK="Аудиокниги", POD="Подкасты", TEXT="Чтение", LESSON="Уроки";
    static final int MAX=1500;
    static String compact(String value,int limit){
        String s=value.trim().replace('\n',' ').replace('\r',' ');
        if(s.length()<=limit)return s;
        int head=(limit-1)/2,tail=s.length()-(limit-1-head);
        if(Character.isHighSurrogate(s.charAt(head-1)))head--;
        if(Character.isLowSurrogate(s.charAt(tail)))tail++;
        return s.substring(0,head)+"…"+s.substring(tail);
    }
    static int chapterOrder(String a,String b){
        int i=0,j=0;
        while(i<a.length()&&j<b.length()){
            char x=a.charAt(i),y=b.charAt(j);
            if(x>='0'&&x<='9'&&y>='0'&&y<='9'){
                int l=i,r=j;
                while(i<a.length()&&a.charAt(i)>='0'&&a.charAt(i)<='9')i++;
                while(j<b.length()&&b.charAt(j)>='0'&&b.charAt(j)<='9')j++;
                while(l<i-1&&a.charAt(l)=='0')l++;
                while(r<j-1&&b.charAt(r)=='0')r++;
                int cmp=Integer.compare(i-l,j-r);
                if(cmp==0)cmp=a.substring(l,i).compareTo(b.substring(r,j));
                if(cmp!=0)return cmp;
            }else{
                int cmp=Character.compare(Character.toLowerCase(x),Character.toLowerCase(y));
                if(cmp!=0)return cmp;
                i++;j++;
            }
        }
        return Integer.compare(a.length()-i,b.length()-j);
    }
    static final class Track {
        final String id,title,group,source,words;
        final int paragraph;
        Track(String title,String group,String source,String words,int paragraph){
            this(title,group,source,words,paragraph,source);
        }
        Track(String title,String group,String source,String words,int paragraph,String identity){
            this.title=compact(title,140);this.group=group;this.source=source;this.words=words;this.paragraph=paragraph;
            id=UUID.nameUUIDFromBytes((group+"\n"+identity+"\n"+paragraph).getBytes(StandardCharsets.UTF_8)).toString();
        }
        boolean speech(){return words!=null;}
        boolean live(){return group.equals(LIVE);}
        boolean spoken(){return speech()||BOOK.equals(group)||POD.equals(group);}
    }
    static String shorten(String value,int n){
        String s=value.trim().replace('\n',' ').replace('\r',' ');
        if(s.length()<=n)return s;
        if(Character.isHighSurrogate(s.charAt(n-1)))n--;
        return s.substring(0,n)+"…";
    }
    static String profile(Context c){
        int n=c.getSharedPreferences("account",0).getInt("profile",0);
        return n==0?"library":"library"+n;
    }
    static SharedPreferences settings(Context c){return c.getSharedPreferences("drive-"+profile(c),0);}
    static boolean allowed(Context c){
        return !c.getSharedPreferences(profile(c),0).contains("pin");
    }
    static boolean shared(Context c,String source){return settings(c).getBoolean("publish."+source,false);}
    static SharedPreferences cards(Context c){return ru.atlas.one.LocalUsers.prefs(c,"data.fraza");}
    static SharedPreferences data(Context c){return c.getSharedPreferences("data.reader",0);}
    static String title(Context c,Uri u){
        try(Cursor cur=c.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
            if(cur!=null&&cur.moveToFirst()&&!cur.isNull(0))return compact(cur.getString(0),120);
        }catch(Exception ignored){}
        return "Аудиофайл";
    }
    static boolean link(String s){
        try{
            URI u=new URI(s);return "https".equalsIgnoreCase(u.getScheme())&&u.getHost()!=null&&u.getUserInfo()==null&&u.getPort()!=0&&u.getPort()<=65535;
        }catch(Exception e){return false;}
    }
    static JSONArray rows(SharedPreferences store){
        try{return new JSONArray(store.getString("shelf","[]"));}catch(JSONException e){return new JSONArray();}
    }
    static JSONArray entry(String title,String group,String source){
        return new JSONArray().put(compact(title,140)).put(group).put(source);
    }
    static String identity(JSONArray row){
        return row.optString(3).isEmpty()?row.optString(2):"episode/"+row.optString(4)+"/"+row.optString(3);
    }
    static synchronized void add(SharedPreferences store,List<JSONArray> added){
        Map<String,Integer> counts=new HashMap<>();
        JSONArray old=rows(store),next=new JSONArray();Set<String> seen=new HashSet<>();
        for(int i=0;i<added.size()+old.length();i++){
            JSONArray row=i<added.size()?added.get(i):old.optJSONArray(i-added.size());
            if(row==null||!seen.add(identity(row)))continue;
            String feed=row.optString(4);
            if(!feed.isEmpty()){
                int limit=store.getInt("history/"+feed,100);
                int count=counts.getOrDefault(feed,0);counts.put(feed,count+1);
                Track t=new Track("",POD,row.optString(2),null,-1,identity(row));
                if(count>=limit&&store.getLong("at/"+t.id,0)<=0&&!t.id.equals(store.getString("last","")))continue;
            }
            next.put(row);
        }
        if(next.length()>MAX)throw new IllegalArgumentException("В коллекции допускается до 1500 записей");
        store.edit().putString("shelf",next.toString()).apply();
    }
    static List<Track> read(Context c)throws Exception{
        List<Track> out=new ArrayList<>();
        if(!allowed(c))return out;
        SharedPreferences prefs=settings(c);
        if(shared(c,"reader")){
            String doc=data(c).getString("doc","");
            if(!doc.isEmpty())try{document(c,doc,out);}catch(Exception unavailable){/* Keep independent audio items available. */}
        }
        if(shared(c,"fraza")){
            Map<String,?> all=cards(c).getAll();
            for(String key:new TreeSet<>(all.keySet())){
                if(!key.startsWith("card")||out.size()>=MAX)continue;
                try{
                    JSONArray pair=new JSONArray(String.valueOf(all.get(key)));
                    String a=pair.getString(0),b=pair.getString(1);
                    if(!a.isEmpty())out.add(new Track(a,LESSON,key,shorten(a,1500)+". … "+shorten(b,1500),-1));
                }catch(JSONException ignored){}
            }
        }
        {
            String doc=prefs.getString("text","");
            if(!doc.isEmpty() && !(shared(c,"reader") && doc.equals(data(c).getString("doc",""))))try{document(c,doc,out);}catch(Exception ignored){}
        }
        Set<String> seen=new HashSet<>();
        JSONArray shelf=rows(prefs);
        for(int i=0;i<shelf.length();i++){
            JSONArray row=shelf.optJSONArray(i);if(row==null)continue;
            String source=row.optString(2),group=row.optString(1);
            if(!seen.add(source))continue;
            if(source.startsWith("content://")||link(source)||
               (source.startsWith("/")&&new File(source).isFile()))
                out.add(new Track(row.optString(0),group,source,null,-1,identity(row)));
        }
        {
            JSONArray stars;
            try{stars=new JSONArray(c.getSharedPreferences(profile(c),0).getString("stars","[]"));}
            catch(JSONException damaged){return out;}
            for(int i=0;i<stars.length()&&i<MAX;i++)try{
                JSONArray row=stars.getJSONArray(i);
                String s=row.getString(1);
                if(!s.startsWith("content://")||!seen.add(s))continue;
                String type=c.getContentResolver().getType(Uri.parse(s));
                if(type!=null&&type.startsWith("audio/"))out.add(new Track(row.getString(0),MUSIC,s,null,-1));
            }catch(Exception ignored){}
        }
        return out;
    }
    static void document(Context c,String doc,List<Track> out)throws Exception{
        Uri uri=Uri.parse(doc);
        if(!"content".equals(uri.getScheme()))throw new IOException("Нужен документ");
        String name=title(c,uri);
        try(InputStream in=c.getContentResolver().openInputStream(uri)){
            if(in==null)throw new IOException("Нет доступа к книге");
            String text=StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes(in,4000000))).toString();
            List<String> pieces=split(text);
            for(int i=0;i<pieces.size();i++){
                String s=pieces.get(i);
                out.add(new Track((i+1)+" · "+shorten(s,60)+" · "+name,TEXT,doc,s,i));
            }
        }
    }
    static List<String> split(String s)throws IOException{
        List<String> lines=new ArrayList<>();
        for(int i=0;i<s.length();){
            if(s.charAt(i)=='\r'||s.charAt(i)=='\n'){i++;continue;}
            int start=i;
            while(i<s.length()&&i-start<3000&&s.charAt(i)!='\r'&&s.charAt(i)!='\n')i++;
            if(i<s.length()&&Character.isHighSurrogate(s.charAt(i-1))&&Character.isLowSurrogate(s.charAt(i)))i--;
            if(lines.size()==100000)throw new IOException("Разделите документ на части");
            lines.add(s.substring(start,i));
        }
        return lines;
    }
    static byte[] bytes(InputStream in,int limit)throws IOException{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        byte[] buffer=new byte[16384];
        for(int n;(n=in.read(buffer))!=-1;){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            if(n>limit-b.size())throw new IOException("Превышен размер файла");
            b.write(buffer,0,n);
        }
        return b.toByteArray();
    }
    static List<JSONArray> feed(String url)throws Exception{
        String feedId=UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)).toString();
        for(int hops=0;hops<5;hops++){
            if(!link(url))throw new IOException("Укажите HTTPS-адрес RSS");
            HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
            try{
                conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(7000);conn.setReadTimeout(12000);
                int code=conn.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String target=conn.getHeaderField("Location");
                    if(target==null||target.trim().isEmpty())throw new IOException("Нет адреса перенаправления");
                    url=new URL(new URL(url),target).toString();continue;
                }
                if(code!=200)throw new IOException("Лента недоступна");
                try(InputStream in=conn.getInputStream()){return parse(bytes(in,2097152),feedId);}
            }finally{conn.disconnect();}
        }
        throw new IOException("Слишком много перенаправлений");
    }
    static List<JSONArray> parse(byte[] xml)throws Exception{return parse(xml,"");}
    static List<JSONArray> parse(byte[] xml,String feedId)throws Exception{
        XmlPullParser p=Xml.newPullParser();p.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL,false);
        p.setInput(new ByteArrayInputStream(xml),null);
        ArrayList<JSONArray> result=new ArrayList<>();
        String title="",url="",guid="";int depth=-1;
        while(p.next()!=XmlPullParser.END_DOCUMENT&&result.size()<100){
            String name=p.getName();
            if(p.getEventType()==XmlPullParser.START_TAG){
                if("item".equals(name)){depth=p.getDepth();title="";url="";guid="";}
                else if(depth>=0&&p.getDepth()==depth+1){
                    if("title".equals(name))title=p.nextText();
                    if("guid".equals(name))guid=p.nextText().trim();
                    if("enclosure".equals(name)){
                        String type=p.getAttributeValue(null,"type"),src=p.getAttributeValue(null,"url");
                        if(src!=null)src=src.trim();
                        if((type==null||type.trim().toLowerCase(Locale.ROOT).startsWith("audio/"))&&link(src))url=src;
                    }
                }
            }else if(p.getEventType()==XmlPullParser.END_TAG&&"item".equals(name)&&depth==p.getDepth()){
                if(!url.isEmpty())result.add(entry(title.isEmpty()?"Выпуск "+(result.size()+1):title,POD,url).put(guid).put(feedId));depth=-1;
            }
        }
        if(result.isEmpty())throw new IOException("В RSS нет аудиовыпусков по HTTPS");
        return result;
    }
    static int find(List<Track> list,String id){
        if(id!=null)for(int i=0;i<list.size();i++)if(list.get(i).id.equals(id))return i;
        return -1;
    }
    static int match(List<Track> list,String query){
        String q=query.trim().toLowerCase(Locale.ROOT);int found=-1;
        for(int i=0;i<list.size();i++){
            Track t=list.get(i);String name=t.title.toLowerCase(Locale.ROOT);
            if(name.equals(q))return i;
            if(found<0&&(name.contains(q)||t.group.toLowerCase(Locale.ROOT).equals(q)))found=i;
        }
        return found;
    }
}
