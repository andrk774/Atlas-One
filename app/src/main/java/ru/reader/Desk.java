package ru.reader;
import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.widget.*;
import android.graphics.drawable.*;
import android.graphics.*;
import android.view.*;
import java.util.*;
import java.io.*;
import java.util.function.*;
import java.util.concurrent.Callable;

abstract class Desk extends Activity {
    SharedPreferences prefs;
    LinearLayout body;TextView info;
    final int ink=0xffF8CB85;
    int dp(int v){return (int)(v*getResources().getDisplayMetrics().density);}
    private ru.atlas.one.Design.Tasks screen;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);prefs=getSharedPreferences("data.reader",0);
        screen=new ru.atlas.one.Design.Tasks(this,"ЧТЕНИЕ ВСЛУХ");
        body=screen.body;info=screen.info;
        try{init();ru.tools.StudioUI.reveal(body);}catch(Exception e){error(e);}
    }
    abstract void init()throws Exception;
    TextView label(String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);
        v.setPadding(0,dp(10),0,dp(9));body.addView(v,-1,-2);return v;
    }
    TextView key(int icon,String s,Runnable fn){
        return screen.button(s,icon,()->{try{fn.run();}catch(Exception e){error(e);}});
    }
    void say(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void error(Exception e){say("Ошибка • "+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()));}
    void show(String title,String msg){
        if(isFinishing()||isDestroyed())return;
        TextView text=new TextView(this);
        text.setText(msg);text.setTextSize(16);text.setTextIsSelectable(true);
        text.setPaddingRelative(dp(20),dp(10),dp(20),dp(14));
        ScrollView page=new ScrollView(this);page.addView(text);
        new ru.tools.FieldDialog(this).setTitle(title).setView(page).setPositiveButton("Закрыть",null).show();
    }
    void ask(String title,String value,Consumer<String> cb){
        if(isFinishing()||isDestroyed())return;
        EditText input=new EditText(this);input.setText(value);input.setMaxLines(7);
        input.setMinHeight(dp(48));input.setContentDescription(title);
        new ru.tools.FieldDialog(this).setTitle(title).setView(input).setNegativeButton("Отмена",null)
            .setPositiveButton("Готово",(dialog,which)->{
                if(isFinishing()||isDestroyed())return;
                try{cb.accept(input.getText().toString().trim());}catch(Exception e){error(e);}
            }).show();
    }
    void menu(String title,String[] items,IntConsumer cb){
        if(items.length==0){say("Пока пусто");return;}
        ru.tools.StudioUI.menu(this,title,items,n->{try{cb.accept(n);}catch(Exception e){error(e);}});
    }
    void confirm(String msg,Runnable yes){if(isFinishing()||isDestroyed())return;new ru.tools.FieldDialog(this).setMessage(msg).setNegativeButton("Отмена",null).setPositiveButton("Продолжить",(d,i)->{if(!isFinishing()&&!isDestroyed())yes.run();}).show();}
    <T>void work(Callable<T> job,Consumer<T> done){
        if(!ru.tools.StudioUI.submit(this,()->{try{T v=job.call();runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())try{done.accept(v);}catch(Exception e){error(e);}});}
        catch(Exception e){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing())error(e);});}}))onQueueFull();
    }
    void onQueueFull(){}
    String get(String k){return prefs.getString(k,"");}
    void put(String k,String s){prefs.edit().putString(k,s).apply();}
    static String text(InputStream in)throws Exception{return text(in,"UTF-8");}
    static String text(InputStream in,String encoding)throws Exception{
        try(InputStream s=in;ByteArrayOutputStream b=new ByteArrayOutputStream()){
            byte[] buf=new byte[8192];int n;
            while((n=s.read(buf))>0){if(b.size()+n>4000000)throw new IOException("Лимит текста 4 МБ");b.write(buf,0,n);}
            try {
                return java.nio.charset.Charset.forName(encoding).newDecoder()
                    .decode(java.nio.ByteBuffer.wrap(b.toByteArray())).toString();
            } catch (java.nio.charset.CharacterCodingException malformed) {
                throw new IOException("Сохраните документ в кодировке UTF-8",malformed);
            }
        }
    }
    void pick(String mime,int id){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE),id);}
    void save(String name,String mime,int id){startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).putExtra(Intent.EXTRA_TITLE,name),id);}
    void persist(Uri u){try{getContentResolver().takePersistableUriPermission(u,1);}catch(Exception e){say("Доступ только до перезапуска");}}
    void open(Intent i){try{startActivity(i);}catch(Exception e){say("Нет совместимого приложения");}}
}
