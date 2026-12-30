package ru.atlas.one;

import android.app.Activity;
import android.content.*;
import java.text.Normalizer;
import java.util.*;

/** Local personalization namespaces, not authentication. Existing installations keep the original files. */
public final class LocalUsers {
    private LocalUsers(){}
    public static final String OWNER="owner";
    public static final int LIMIT=8;
    private static final String CATALOG="atlas.local.users.v1";
    private static final String[] USER_FILES={"atlas.one.launcher","translate46","atlas.translate.providers.v1","data.fraza","atlas.desktop.saves"};
    private static final int[] COLORS={0xff166a64,0xff3854ad,0xff7c3da4,0xffa34326,0xffa32f60,0xff2a6191,0xff3d6b27,0xff76462a};
    private static final Map<Activity,String> bindings=new WeakHashMap<>();
    private static SharedPreferences catalog(Context c){return c.getApplicationContext().getSharedPreferences(CATALOG,0);}
    private static boolean known(SharedPreferences p,String id){
        return OWNER.equals(id)||id!=null&&id.matches("[a-f0-9]{32}")&&p.contains("name."+id);
    }
    public static String active(Context c){
        SharedPreferences p=catalog(c);
        String id=p.getString("current",OWNER);
        return known(p,id)?id:OWNER;
    }
    public static synchronized String bind(Activity activity){
        String id=bindings.get(activity);
        if(id==null){id=active(activity);bindings.put(activity,id);}
        return id;
    }
    // Keep asynchronous work from a closed screen in its original namespace.
    public static String session(Context c){
        Context current=c;
        for(int i=0;i<8&&current instanceof ContextWrapper;i++){
            if(current instanceof Activity)return bind((Activity)current);
            current=((ContextWrapper)current).getBaseContext();
        }
        return active(c);
    }
    private static String file(String id,String key){return OWNER.equals(id)?key:key+".user."+id;}
    public static SharedPreferences prefs(Context c,String key){
        for(String allowed:USER_FILES)if(allowed.equals(key)){
            String id=session(c);
            if(!known(catalog(c),id))throw new IllegalStateException("Профиль удалён");
            return c.getSharedPreferences(file(id,key),Context.MODE_PRIVATE);
        }
        return c.getSharedPreferences(key,Context.MODE_PRIVATE);
    }
    public static synchronized List<String> ids(Context c){
        SharedPreferences p=catalog(c);
        List<String> ids=new ArrayList<>();ids.add(OWNER);
        for(String id:p.getString("order","").split(","))if(known(p,id)&&!ids.contains(id))ids.add(id);
        return Collections.unmodifiableList(ids);
    }
    public static String name(Context c,String id){
        return catalog(c).getString("name."+id,OWNER.equals(id)?"Владелец":"");
    }
    public static int color(Context c,String id){
        return COLORS[Math.floorMod(catalog(c).getInt("color."+id,0),COLORS.length)];
    }
    private static String validate(Context c,String id,String raw){
        if(raw==null)throw new IllegalArgumentException("Введите имя");
        String n=Normalizer.normalize(raw,Normalizer.Form.NFC).replaceAll("[\\s\\p{Z}]+"," ").trim();
        if(n.isEmpty()||n.codePointCount(0,n.length())>32||n.codePoints().anyMatch(ch->
            Character.isISOControl(ch)||Character.getType(ch)==Character.SURROGATE||
            (Character.getType(ch)==Character.FORMAT&&ch!=0x200d))
            ||n.codePoints().noneMatch(ch->Character.isLetterOrDigit(ch)||Character.getType(ch)==Character.OTHER_SYMBOL))
            throw new IllegalArgumentException("Введите имя до 32 символов");
        for(String other:ids(c))if(!other.equals(id)&&name(c,other).equalsIgnoreCase(n))
            throw new IllegalArgumentException("Такое имя уже есть");
        return n;
    }
    public static synchronized String add(Context c,String raw){
        List<String> ids=ids(c);
        if(ids.size()>=LIMIT)throw new IllegalArgumentException("Можно добавить до 8 пользователей");
        String name=validate(c,"",raw);
        String id=UUID.randomUUID().toString().replace("-","");
        int index=0;
        Set<Integer> used=new HashSet<>();
        for(String other:ids)used.add(color(c,other));
        while(index<COLORS.length-1&&used.contains(COLORS[index]))index++;
        List<String> order=new ArrayList<>(ids);order.remove(OWNER);order.add(id);
        catalog(c).edit().putString("name."+id,name).putInt("color."+id,index)
                .putString("order",String.join(",",order)).apply();
        return id;
    }
    public static synchronized boolean rename(Context c,String id,String raw){
        if(!known(catalog(c),id))return false;
        String name=validate(c,id,raw);
        catalog(c).edit().putString("name."+id,name).apply();
        return true;
    }
    public static synchronized boolean select(Context c,String id){
        if(!known(catalog(c),id))return false;
        if(!id.equals(active(c))){
            catalog(c).edit().putString("current",id).apply();
            // A pending reminder may contain the previous reader's information.
            try{c.getSystemService(android.app.NotificationManager.class).cancel(711);}catch(RuntimeException ignored){}
        }
        return true;
    }
    public static synchronized boolean remove(Context c,String id){
        if(OWNER.equals(id)||active(c).equals(id)||!known(catalog(c),id))return false;
        List<String> order=new ArrayList<>(ids(c));order.remove(OWNER);order.remove(id);
        for(String key:USER_FILES)c.getSharedPreferences(file(id,key),0).edit().clear().apply();
        catalog(c).edit().remove("name."+id).remove("color."+id).putString("order",String.join(",",order)).apply();
        return true;
    }
    static SharedPreferences desktopSaves(Context c){
        return OWNER.equals(session(c))?c.getSharedPreferences("atlas.rules",0):prefs(c,"atlas.desktop.saves");
    }
    public static void restart(Activity a){
        TileWidget.refresh(a.getApplicationContext());
        a.startActivity(new Intent(a,Dashboard.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        a.finish();
    }
}
