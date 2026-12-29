package ru.fraza.translate;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import ru.atlas.one.OnePalette;
import ru.tools.FieldDialog;

/** Local SRT editor. Sending selected plain text always goes through TranslatorActivity's review. */
public final class Subtitles46 extends Activity {
    private static final int OPEN=4610,RUN=4611,SAVE=4612;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final BitSet marked=new BitSet();
    private final Lines adapter=new Lines();
    private Srt46 document;
    private Srt46.Selection pending;
    private Uri source;
    private byte[] bytes;
    private OnePalette palette;
    private TextView status,translate,save,sets,choose;
    private ListView list;
    private boolean busy,dirty;
    public static void open(Activity a){a.startActivity(new Intent(a,Subtitles46.class));}
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private TextView label(String text,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(dp(4),dp(4),dp(4),dp(4));return t;
    }
    private TextView action(String title,boolean primary,Runnable run){
        TextView t=label(title,14,primary?OnePalette.foreground(palette.accent):palette.accent,true);
        t.setGravity(Gravity.CENTER);t.setMinHeight(dp(48));t.setFocusable(true);
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(14));bg.setColor(primary?palette.accent:palette.card);
        t.setBackground(bg);t.setOnClickListener(v->run.run());return t;
    }
    private LinearLayout row(LinearLayout parent){
        LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(line,new LinearLayout.LayoutParams(-1,-2));return line;
    }
    private void weight(LinearLayout parent,View child){
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,-2,1f);
        params.setMargins(dp(3),dp(3),dp(3),dp(3));parent.addView(child,params);
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);palette=new OnePalette(this);palette.apply(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setBackgroundColor(palette.window);body.setPadding(dp(12),dp(6),dp(12),dp(10));
        if(android.os.Build.VERSION.SDK_INT>=35)body.setOnApplyWindowInsetsListener((v,in)->{
            Rect b=ru.tools.SystemBars.edges(in);v.setPadding(b.left+dp(12),b.top+dp(6),b.right+dp(12),b.bottom+dp(10));return in;});
        LinearLayout head=row(body);
        head.addView(action("‹ Назад",false,this::leave));
        weight(head,label("Перевод SRT",20,palette.ink,true));
        head.addView(action("?",false,this::help),dp(48),dp(48));
        LinearLayout tools=row(body);
        weight(tools,choose=action("Открыть SRT",false,()->confirm(this::choose)));
        weight(tools,sets=action("Выбор строк",false,this::select));
        body.addView(status=label("",14,palette.muted,false));
        list=new ListView(this);list.setDividerHeight(dp(6));list.setAdapter(adapter);
        list.setOnItemClickListener((l,v,p,id)->{if(!busy){marked.flip(p);refresh();}});
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout bottom=row(body);
        weight(bottom,translate=action("Перевести",true,this::translate));
        weight(bottom,save=action("Экспорт",false,this::save));
        setContentView(body);refresh();
    }
    private void help(){
        new FieldDialog(this).setTitle("Две версии субтитров").setMessage(
                "Откройте SRT в UTF-8 объёмом до 3 МБ. Отметьте реплики и нажмите «Перевести». В переводчик передаётся только текст. Строки с разметкой могут делиться на несколько фрагментов.\n\n"+
                "Один запрос вмещает до 100 фрагментов и 16 000 символов. Большие файлы переводите частями. Новые результаты добавляются к прежним в памяти.\n\n"+
                "При экспорте невыбранные строки останутся на месте. Для двух языков оригинал будет сверху. Завершите экспорт до выхода.")
                .setPositiveButton("Понятно",null).show();
    }
    private void confirm(Runnable run){
        if(busy){notifyUser("Дождитесь обработки");return;}
        if(!dirty){run.run();return;}
        new FieldDialog(this).setTitle("Есть несохранённый перевод").setMessage("Текст хранится только в памяти. После закрытия или выбора другого файла перевод может быть потерян.")
                .setPositiveButton("Продолжить", (d,i)->run.run()).setNegativeButton("Отмена",null).show();
    }
    private void leave(){confirm(this::finish);}
    @Override @SuppressWarnings("deprecation") public void onBackPressed(){leave();}
    private void notifyUser(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private void enable(TextView t,boolean allowed){t.setEnabled(allowed);t.setAlpha(allowed?1f:.45f);}
    private void refresh(){
        int n=document==null?0:document.finished();
        status.setText(busy?"Обработка…":document==null?"Откройте SRT в UTF-8. Перевод сохранится в отдельном файле.":"Выбрано "+marked.cardinality()+" из "+document.cues.size()+"  ·  Переведено "+n);
        enable(choose,!busy);enable(translate,!busy&&!marked.isEmpty());enable(sets,!busy&&document!=null);
        enable(save,!busy&&n>0);adapter.notifyDataSetChanged();
    }
    private void choose(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),OPEN);}
        catch(RuntimeException unavailable){notifyUser("Проводник недоступен");}
    }
    private void select(){
        new FieldDialog(this).setTitle("Выбор реплик").setItems(new String[]{
            "Следующая группа без перевода","От текущей строки","Снять отметки"},(d,i)->{
            marked.clear();int fragments=0,chars=0;
            if(i<2)for(int n=i==0?0:Math.max(0,list.getFirstVisiblePosition());n<document.cues.size();n++){
                Srt46.Cue c=document.cues.get(n);
                if(c.parts.isEmpty()||i==0&&c.done())continue;
                int length=0;boolean tooLong=false;
                for(Srt46.Piece p:c.parts){length+=p.to-p.from;if(p.to-p.from>3500)tooLong=true;}
                if(tooLong||c.parts.size()>100)continue;
                if(chars+length>16000||fragments+c.parts.size()>100)break;
                chars+=length;fragments+=c.parts.size();marked.set(n);
            }
            if(!marked.isEmpty())list.setSelection(marked.nextSetBit(0));
            else if(i<2)notifyUser("Нет подходящих строк");
            refresh();
        }).show();
    }
    private void translate(){
        try{
            pending=document.select(marked);
            TranslatorActivity.requestBatch(this,pending.input,RUN);
        }catch(IOException bad){notifyUser(bad.getMessage());}
        catch(RuntimeException bad){pending=null;notifyUser("Не удалось открыть переводчик");}
    }
    private void save(){
        new FieldDialog(this).setTitle("Экспорт SRT").setItems(new String[]{
                "Переведённые строки вместо исходных","Оригинал и перевод"},(d,i)->{
            busy=true;refresh();
            worker.execute(()->{
                try{
                    byte[] data=document.export(i==1);
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing())return;
                        bytes=data;
                        try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/x-subrip")
                                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,i==1?"atlas-dual.srt":"atlas-translated.srt"),SAVE);}
                        catch(RuntimeException bad){bytes=null;busy=false;refresh();notifyUser("Нет выбора файла");}
                    });
                }catch(Exception bad){failure("Проверьте формат и размер перевода. Экспорт ограничен 3 МБ.");}
            });
        }).show();
    }
    static boolean same(Uri a,Uri b){
        if(a==null||b==null||a.equals(b))return true;
        if(!Objects.equals(a.getAuthority(),b.getAuthority()))return false;
        if(Objects.equals(a.getPath(),b.getPath()))return true;
        try{return DocumentsContract.getDocumentId(a).equals(DocumentsContract.getDocumentId(b));}
        catch(Exception ignored){return false;}
    }
    private void failure(String message){
        runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()){busy=false;refresh();notifyUser(message);}});
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code==RUN){
            Srt46.Selection selection=pending;pending=null;
            if(result==RESULT_OK&&data!=null&&document!=null)try{
                document.apply(selection,data.getStringArrayListExtra("translations"));dirty=true;marked.clear();refresh();
            }catch(IOException bad){notifyUser(bad.getMessage());}
            return;
        }
        if(code!=OPEN&&code!=SAVE)return;
        Uri uri=result==RESULT_OK&&data!=null?data.getData():null;
        byte[] output=bytes;bytes=null;
        if(uri==null||!"content".equals(uri.getScheme())){busy=false;refresh();return;}
        if(code==SAVE&&(output==null||same(source,uri))){busy=false;refresh();notifyUser("Выберите новый файл для перевода");return;}
        busy=true;refresh();
        worker.execute(()->{
            try{
                if(code==OPEN){
                    Srt46 s;
                    try(InputStream in=getContentResolver().openInputStream(uri)){s=Srt46.read(in);}
                    runOnUiThread(()->{
                        if(isDestroyed()||isFinishing())return;
                        source=uri;document=s;marked.clear();pending=null;busy=false;dirty=false;refresh();list.setSelection(0);
                    });
                }else{
                    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                        if(out==null)throw new IOException();out.write(output);
                    }
                    runOnUiThread(()->{
                        if(!isDestroyed()&&!isFinishing()){dirty=false;busy=false;refresh();notifyUser("Копия SRT сохранена");}
                    });
                }
            }catch(Exception bad){failure(code==OPEN?"Нужен корректный SRT в UTF-8 до 3 МБ":"Не удалось сохранить перевод");}
        });
    }
    @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
    private final class Lines extends BaseAdapter{
        public int getCount(){return document==null?0:document.cues.size();}
        public Srt46.Cue getItem(int i){return document.cues.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            CheckedTextView row=old instanceof CheckedTextView?(CheckedTextView)old:new CheckedTextView(Subtitles46.this);
            Srt46.Cue c=getItem(i);
            row.setPadding(dp(12),dp(12),dp(12),dp(12));row.setTextSize(15);row.setTextColor(palette.ink);
            row.setCheckMarkDrawable(marked.get(i)?android.R.drawable.checkbox_on_background:android.R.drawable.checkbox_off_background);
            row.setChecked(marked.get(i));row.setBackgroundColor(marked.get(i)?palette.edge:palette.card);
            row.setText("№ "+c.id+"   "+c.range+"\n"+c.original(document.source)+(c.done()?"\n\n✓  "+c.current(document.source):""));
            return row;
        }
    }
}
