package ru.atlas;

import android.app.*;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static ru.atlas.FilesActivity.*;
import static ru.atlas.SqliteBook.*;

/** Read-only table browser. Activity is private to Atlas. */
public final class SqliteViewer extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private CancellationSignal signal;
    private SqliteBook book;
    private Page current;
    private LinearLayout root,controls;
    private TextView status,table,prev,next,columns,position,structure;
    private EditText input;
    private FrameLayout body;
    private int index,first,offset,sort=-1;
    private boolean desc;
    private String term="";
    private int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private LinearLayout line(){
        LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    private TextView text(String s,int size,int color){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);t.setPadding(dp(9),dp(5),dp(9),dp(5));return t;
    }
    private void grow(LinearLayout row,View view,int height){
        row.addView(view,new LinearLayout.LayoutParams(0,height,1));
    }
    private TextView button(String s,Runnable fn){
        TextView t=text(s,15,ACCENT);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(44));
        t.setFocusable(true);t.setSingleLine();t.setEllipsize(TextUtils.TruncateAt.END);
        t.setOnClickListener(v->fn.run());
        t.setBackgroundResource(android.R.drawable.list_selector_background);
        return t;
    }
    private GradientDrawable card(){
        GradientDrawable d=new GradientDrawable();d.setColor(CARD);d.setCornerRadius(dp(14));return d;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setPadding(dp(9),0,dp(9),dp(5));
        LinearLayout title=line();
        TextView back=button("‹",this::finish);back.setTextSize(29);back.setContentDescription("Назад");title.addView(back,dp(42),dp(48));
        TextView heading=text("SQLite Viewer",20,WHITE);heading.setTypeface(Typeface.DEFAULT_BOLD);grow(title,heading,AUTO);
        title.addView(button("Открыть",this::pick));root.addView(title,FULL,AUTO);
        status=text("",12,DIM);root.addView(status,FULL,AUTO);
        controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);controls.setBackground(card());
        LinearLayout tools=line();table=button("Таблицы",this::chooseTable);table.setGravity(Gravity.CENTER_VERTICAL);
        table.setTypeface(Typeface.DEFAULT_BOLD);grow(tools,table,dp(44));structure=button("Схема",this::schema);tools.addView(structure);
        tools.addView(button("Столбцы",this::chooseColumns));controls.addView(tools,FULL,AUTO);
        LinearLayout search=line();input=new EditText(this);input.setSingleLine();input.setTextSize(14);input.setTextColor(WHITE);
        input.setHintTextColor(DIM);input.setHint("Искать в видимых столбцах");input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        input.setOnEditorActionListener((v,action,e)->{if(action==EditorInfo.IME_ACTION_SEARCH||e!=null&&e.getKeyCode()==KeyEvent.KEYCODE_ENTER&&e.getAction()==KeyEvent.ACTION_DOWN){search();return true;}return false;});
        ru.tools.Fields.search(input);grow(search,input,dp(48));search.addView(button("Найти",this::search));
        TextView clear=button("×",()->{input.setText("");search();});clear.setContentDescription("Сбросить поиск");clear.setTextSize(20);search.addView(clear,dp(43),dp(46));
        controls.addView(search,FULL,AUTO);root.addView(controls,FULL,AUTO);
        columns=text("",12,DIM);root.addView(columns,FULL,AUTO);
        body=new FrameLayout(this);root.addView(body,new LinearLayout.LayoutParams(FULL,0,1));
        LinearLayout pager=line();prev=button("‹  Назад",()->{offset-=ROWS;load();});next=button("Далее  ›",()->{offset+=ROWS;load();});
        position=text("",14,WHITE);position.setGravity(Gravity.CENTER);
        pager.addView(prev);grow(pager,position,dp(46));pager.addView(next);root.addView(pager,FULL,AUTO);
        setContentView(root);hideData();
        String path=getIntent().getStringExtra("source");
        if(path!=null)open(path,null);
        else if(getIntent().getData()!=null)open(null,getIntent().getData());
        else{
            status.setText("Локально  /  Только чтение");
            message("Выберите файл SQLite 3","Поддерживаются .db, .sqlite, .sqlite3 и другие базы SQLite до 256 МиБ. Откройте готовую копию из исходного приложения. Журнал WAL и зашифрованные базы не поддерживаются.");
        }
    }
    private void hideData(){
        controls.setVisibility(View.GONE);columns.setVisibility(View.GONE);
        ((View)prev.getParent()).setVisibility(View.GONE);
    }
    private void message(String title,String detail){
        body.removeAllViews();
        ScrollView scroll=new ScrollView(this);LinearLayout l=new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(9),dp(18),dp(9),dp(18));l.setBackground(card());
        l.addView(text(title,20,WHITE));l.addView(text(detail,15,DIM));l.addView(button("Выбрать базу",this::pick));
        scroll.addView(l);body.addView(scroll);
    }
    private void pick(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),12);}
        catch(ActivityNotFoundException missing){Toast.makeText(this,"Откройте файл из папки в Атласе",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(code!=12||result!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        getIntent().removeExtra("source");getIntent().setData(uri);open(null,uri);
    }
    private CancellationSignal start(){
        if(signal!=null)signal.cancel();
        signal=new CancellationSignal();body.removeAllViews();
        ProgressBar progress=new ProgressBar(this);body.addView(progress,new FrameLayout.LayoutParams(dp(36),dp(36),Gravity.CENTER));
        prev.setEnabled(false);next.setEnabled(false);structure.setEnabled(false);current=null;
        return signal;
    }
    private void failure(CancellationSignal token,Exception e){
        if(token.isCanceled())return;
        final String note=e instanceof IOException?e.getMessage():"Проверьте доступ к файлу. Нужна целая незашифрованная база SQLite 3.";
        ui.post(()->{if(!token.isCanceled()){position.setText("");message("Не удалось прочитать данные",note);}});
    }
    private void open(String path,Uri uri){
        hideData();status.setText("Чтение локальной копии…");
        CancellationSignal token=start();
        worker.execute(()->{
            if(book!=null){book.close();book=null;}
            if(token.isCanceled())return;
            try{
                InputStream in;
                if(path!=null){
                    File file=new File(path);
                    if(!file.isFile()||!file.canRead())throw new IOException("Нет доступа к файлу");
                    if(new File(path+"-wal").length()>0||new File(path+"-journal").length()>0)
                        throw new IOException("Рядом обнаружен журнал изменений. Экспортируйте отдельную копию базы в исходном приложении.");
                    in=new FileInputStream(file);
                }else in=getContentResolver().openInputStream(uri);
                book=SqliteBook.copy(getCacheDir(),in,token);
                SqliteBook opened=book;
                ui.post(()->{
                    if(token.isCanceled())return;
                    status.setText("Только чтение  ·  Без WAL  ·  Таблиц "+opened.names.size()+"  ·  "+Math.max(1,opened.size/1024)+" КиБ");
                    if(opened.names.isEmpty()){message("Нет обычных таблиц","Представления, виртуальные и системные таблицы скрыты.");return;}
                    controls.setVisibility(View.VISIBLE);columns.setVisibility(View.VISIBLE);((View)prev.getParent()).setVisibility(View.VISIBLE);
                    select(0);
                });
            }catch(Exception e){ui.post(()->{if(!token.isCanceled())status.setText("Только чтение");});failure(token,e);}
        });
    }
    private void chooseTable(){
        if(book==null)return;
        ru.tools.StudioUI.menu(this,"Таблицы",book.names.toArray(new String[0]),this::select);
    }
    private void select(int n){
        index=n;first=offset=0;sort=-1;desc=false;input.setText("");term="";
        table.setText("▾  "+book.names.get(index));load();
    }
    private void chooseColumns(){
        if(current==null)return;
        List<Column> all=current.columns;
        String[] blocks=new String[(all.size()+COLS-1)/COLS];
        for(int i=0;i<blocks.length;i++){
            int j=i*COLS,end=Math.min(j+COLS,all.size());
            blocks[i]=(j+1)+"–"+end+"   "+all.get(j).name+" … "+all.get(end-1).name;
        }
        ru.tools.StudioUI.menu(this,"Группа столбцов",blocks,n->{first=n*COLS;offset=0;sort=-1;load();});
    }
    private void search(){
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(),0);
        term=input.getText().toString();offset=0;load();
    }
    private void load(){
        int n=index,from=first,skip=offset,order=sort;boolean reverse=desc;String q=term;
        CancellationSignal token=start();position.setText("Чтение…");columns.setText("");
        worker.execute(()->{
            if(token.isCanceled())return;
            try{
                Page data=book.page(n,from,skip,order,reverse,q,token);
                ui.post(()->{if(!token.isCanceled())render(data);});
            }catch(Exception e){failure(token,e);}
        });
    }
    private void render(Page data){
        current=data;structure.setEnabled(true);body.removeAllViews();
        int count=Math.min(COLS,data.columns.size()-first);
        columns.setText((first+1)+"–"+(first+count)+" из "+data.columns.size()+"  ·  Заголовок сортирует, строка открывает детали");
        prev.setEnabled(offset>0);next.setEnabled(data.more);
        prev.setAlpha(offset>0?1:.32f);next.setAlpha(data.more?1:.32f);
        position.setText(data.rows.isEmpty()?"0 строк":(offset+1)+" – "+(offset+data.rows.size()));
        if(data.rows.isEmpty()){
            TextView empty=text(term.isEmpty()?"В таблице нет записей":"Совпадений нет. Поиск учитывает регистр.",16,DIM);
            empty.setGravity(Gravity.CENTER);body.addView(empty);return;
        }
        HorizontalScrollView horizontal=new HorizontalScrollView(this);
        ScrollView vertical=new ScrollView(this);LinearLayout rows=new LinearLayout(this);rows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout head=line();head.setBackgroundColor(GLOW);
        for(int i=0;i<count;i++){
            int pos=first+i;
            TextView col=button((sort==pos?(desc?"↓ ":"↑ "):"")+data.columns.get(pos).name,()->{
                desc=sort==pos&&!desc;sort=pos;offset=0;load();
            });
            col.setGravity(Gravity.CENTER_VERTICAL);col.setTypeface(Typeface.DEFAULT_BOLD);head.addView(col,dp(152),dp(44));
        }
        rows.addView(head);
        int r=0;
        for(String[] record:data.rows){
            LinearLayout row=line();row.setBackgroundColor(r%2==0?CARD:BG);
            for(String value:record){
                TextView cell=text(value==null?"NULL":value,14,value==null?DIM:WHITE);
                cell.setSingleLine();cell.setEllipsize(TextUtils.TruncateAt.END);row.addView(cell,dp(152),dp(46));
            }
            int num=offset+(++r);
            row.setFocusable(true);row.setOnClickListener(v->{
                LinearLayout box=ru.tools.Fields.body(this);
                for(int j=0;j<record.length;j++){
                    String cell=record[j];
                    ru.tools.Fields.detail(box,data.columns.get(first+j).name,cell==null?"NULL":cell.isEmpty()?"Пустая строка":cell);
                }
                new ru.tools.FieldDialog(this).setTitle("Строка "+num).setView(box)
                    .setPositiveButton("Закрыть",null).show();
            });
            rows.addView(row);
        }
        vertical.addView(rows);horizontal.addView(vertical);body.addView(horizontal);
    }
    private void schema(){
        if(current==null)return;
        StringBuilder s=new StringBuilder();for(Column c:current.columns)s.append(c.detail()).append("\n\n");
        details("Схема · "+book.names.get(index),s.toString());
    }
    private void details(String label,String value){
        ScrollView scroll=new ScrollView(this);TextView t=text(value,15,WHITE);t.setTextIsSelectable(true);
        t.setPadding(dp(22),dp(14),dp(22),dp(8));scroll.addView(t);
        new ru.tools.FieldDialog(this).setTitle(label).setView(scroll).setPositiveButton("Закрыть",null).show();
    }
    @Override protected void onDestroy(){
        if(signal!=null)signal.cancel();
        ui.removeCallbacksAndMessages(null);
        worker.execute(()->{if(book!=null)book.close();});worker.shutdown();
        super.onDestroy();
    }
}
