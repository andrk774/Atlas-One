package ru.atlas;

import android.app.*;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.io.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One editor session per window. Disk reads, page changes and writes share a serial queue. */
final class TextEditor {
    private final FilesActivity host;
    private final File file;
    private final boolean create,root,restore;
    private boolean viewOnly,closed,busy,saving,edited;
    private final Dialog dialog;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private Future<?> work;
    private TextDocument doc;
    private File snapshot;
    private String initial;
    private long page;
    private TextView encoding,status,prev,next,save,position,back;
    private LinearLayout pages;
    EditText text;
    private CodeHints hints;
    private HorizontalScrollView suggestions;
    private LinearLayout choices;
    private final Runnable updateHints=this::updateHints;

    private void scheduleHints(){
        if(hints==null||closed||suggestions==null)return;
        text.removeCallbacks(updateHints);
        suggestions.setVisibility(View.GONE);
        if(!busy&&!viewOnly)text.postDelayed(updateHints,80);
    }
    private void updateHints(){
        int cursor=text.getSelectionStart();
        if(closed||busy||viewOnly||cursor<=0||cursor!=text.getSelectionEnd())return;
        Editable value=text.getText();
        choices.removeAllViews();
        int start=hints.start(value,cursor);
        for(String word:hints.suggest(value,cursor)){
            choices.addView(host.button(word,false,()->{
                if(closed||busy||viewOnly||text.getSelectionStart()!=cursor||text.getSelectionEnd()!=cursor)return;
                if(!hints.suggest(value,cursor).contains(word))return;
                android.view.inputmethod.BaseInputConnection.removeComposingSpans(value);
                value.replace(start,cursor,word);
                text.setSelection(start+word.length());
                text.requestFocus();
            }));
            host.gap(choices,5);
        }
        suggestions.scrollTo(0,0);
        suggestions.setVisibility(choices.getChildCount()>0?View.VISIBLE:View.GONE);
    }

    TextEditor(FilesActivity h,File file,boolean create,int rootMode){
        host=h;this.file=file;this.create=create;root=rootMode>=0;
        viewOnly=rootMode==0;restore=rootMode==3;
        dialog=new Dialog(h,android.R.style.Theme_Material_NoActionBar);
    }

    private TextView button(String name,boolean primary,Runnable click){
        TextView v=host.button(name,primary,click);
        v.setMaxLines(1);
        v.setAutoSizeTextTypeUniformWithConfiguration(12,17,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        return v;
    }

    void show(){
        LinearLayout body=host.box(false);
        body.setPadding(host.dp(12),host.dp(6),host.dp(12),host.dp(6));
        body.setBackgroundColor(FilesActivity.BG);
        LinearLayout toolbar=host.box(true);
        back=button("×",false,this::leave);back.setContentDescription("Закрыть редактор");
        toolbar.addView(back,host.dp(48),host.dp(48));
        TextView name=host.text((restore?"Копия · ":"")+file.getName(),16,FilesActivity.WHITE);
        name.setSingleLine();name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        name.setPadding(host.dp(8),0,host.dp(6),0);
        toolbar.addView(name,new LinearLayout.LayoutParams(0,host.dp(48),1));
        save=button(viewOnly?"Изменить":restore?"Восстановить":"Сохранить",true,this::save);
        name.setOnClickListener(v->viewOptions());
        name.setContentDescription(file.getName()+" • Параметры отображения");
        toolbar.addView(button("¶",false,this::viewOptions),host.dp(48),host.dp(48));
        toolbar.addView(save,host.dp(116),host.dp(48));body.addView(toolbar,-1,-2);
        LinearLayout format=host.box(true);
        status=host.text("",13,FilesActivity.DIM);
        status.setMaxLines(1);
        status.setAutoSizeTextTypeUniformWithConfiguration(11,15,1,android.util.TypedValue.COMPLEX_UNIT_DIP);
        format.addView(status,new LinearLayout.LayoutParams(0,host.dp(48),1));
        encoding=button("Кодировка ▾",false,()->pickEncoding(false));
        encoding.setTextColor(FilesActivity.ACCENT);encoding.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        encoding.setBackgroundColor(FilesActivity.BG);
        format.addView(encoding,host.dp(142),host.dp(48));body.addView(format,-1,-2);
        hints=CodeHints.forExtension(Packs.ext(file));
        text=new EditText(host){
            @Override protected void onSelectionChanged(int start,int end){
                super.onSelectionChanged(start,end);
                scheduleHints();
            }
        };
        text.setTextColor(FilesActivity.WHITE);text.setHintTextColor(FilesActivity.DIM);
        text.setBackground(host.round(FilesActivity.CARD,14));text.setGravity(Gravity.TOP|Gravity.START);
        text.setPadding(host.dp(12),host.dp(10),host.dp(12),host.dp(10));text.setTextSize(16);
        text.setTypeface(Typeface.MONOSPACE);
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        text.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        text.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        text.setSaveEnabled(false);text.setVerticalScrollBarEnabled(true);
        text.setContentDescription("Текст файла "+file.getName());
        text.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable s){
                if(!busy&&!closed&&doc!=null&&!edited){edited=true;refresh();}
                scheduleHints();
            }
        });
        ru.tools.Fields.paper(text);body.addView(text,new LinearLayout.LayoutParams(-1,0,1));
        if(hints!=null){
            suggestions=new HorizontalScrollView(host);
            suggestions.setContentDescription("Автодополнение");
            choices=host.box(true);suggestions.addView(choices);
            suggestions.setVisibility(View.GONE);body.addView(suggestions,-1,-2);
        }
        pages=host.box(true);
        prev=button("←",false,()->go(page-1));prev.setContentDescription("Предыдущая страница");
        next=button("→",false,()->go(page+1));next.setContentDescription("Следующая страница");
        position=button("",false,this::jump);
        pages.addView(prev,host.dp(56),host.dp(48));host.gap(pages,6);
        pages.addView(position,new LinearLayout.LayoutParams(0,host.dp(48),1));host.gap(pages,6);
        pages.addView(next,host.dp(56),host.dp(48));
        pages.setPadding(0,host.dp(6),0,0);body.addView(pages,-1,-2);
        pages.setVisibility(View.GONE);
        dialog.setContentView(body);
        dialog.setCancelable(false);
        dialog.setOnKeyListener((d,code,event)->{
            if(code==KeyEvent.KEYCODE_BACK){
                if(event.getAction()==KeyEvent.ACTION_UP)leave();
                return true;
            }
            if(event.isCtrlPressed()&&code==KeyEvent.KEYCODE_S){
                if(event.getAction()==KeyEvent.ACTION_DOWN&&!busy&&!viewOnly)save();
                return true;
            }
            return false;
        });
        if(root)dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        ru.tools.Platform.resize(dialog.getWindow());
        dialog.show();
        dialog.getWindow().setLayout(-1,-1);
        load(null);
    }

    private boolean wrap=true;
    private void viewOptions(){
        if(closed||busy||doc==null)return;
        new ru.tools.FieldDialog(host).setTitle("Отображение")
            .setItems(new String[]{wrap?"Отключить перенос строк":"Переносить длинные строки","Показать пробелы, табуляцию и окончания строк"},(d,n)->{
                if(n==0){wrap=!wrap;text.setHorizontallyScrolling(!wrap);text.requestLayout();return;}
                AlertDialog view=new ru.tools.FieldDialog(host).setTitle("· пробел   ⇥ табуляция   ␍ CR   ␊ LF")
                    .setMessage(TextDocument.visible(text.getText().toString())).setPositiveButton("Закрыть",null).create();
                if(root)view.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                view.show();
            }).show();
    }
    private void pickEncoding(boolean required){
        if(closed||busy)return;
        if(!required&&(doc.dirty()||edited&&!initial.contentEquals(text.getText()))){
            host.toast("Сохраните правки перед повторным открытием файла");return;
        }
        String[] available=TextDocument.encodings();
        String[] labels=new String[available.length+1];
        labels[0]="Автоматически";
        System.arraycopy(available,0,labels,1,available.length);
        Runnable cancel=()->{if(required)dispose();};
        AlertDialog chooser=new ru.tools.FieldDialog(host)
            .setTitle(required?"Не удалось прочитать текст. Выберите кодировку":"Открыть в кодировке")
            .setItems(labels,(d,i)->load(i==0?null:labels[i]))
            .setNegativeButton("Отмена",(d,i)->cancel.run())
            .setOnCancelListener(d->cancel.run()).create();
        if(root)chooser.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        chooser.show();
    }

    private void load(String selected){
        run("Чтение текста…",()->{
            File source=file;
            if(root){
                if(snapshot==null)snapshot=RootText.snapshot(file,host.getNoBackupFilesDir());
                source=restore?RootText.backup(host.getNoBackupFilesDir(),file):snapshot;
                if(!source.isFile())throw new IOException("Для этого файла ещё нет копии");
            }
            if(!root&&!create){
                if(snapshot==null){
                    File tmp=File.createTempFile("atlas-original-",".part",host.getCacheDir());
                    try{
                        Ops.regular(file);
                        try(InputStream in=new FileInputStream(file);OutputStream out=new FileOutputStream(tmp)){
                            Ops.pipe(in,out,Long.MAX_VALUE);
                        }
                        Ops.verify(file,tmp);snapshot=tmp;
                    }finally{if(snapshot==null)tmp.delete();}
                }
                source=snapshot;
            }
            TextDocument candidate=new TextDocument(source,host.getCacheDir(),create,selected);
            String value=candidate.read(0);
            if(doc!=null)doc.close();
            doc=candidate;
            return value;
        },s->render(0,s));
    }

    private <T> void run(String label,FilesActivity.Task<T> task,Consumer<T> success){
        if(busy||closed)return;
        busy=true;status.setText(label);controls(false);
        work=io.submit(()->{
            try{
                T result=task.go();
                host.runOnUiThread(()->{
                    if(closed)return;
                    success.accept(result);busy=false;saving=false;
                    if(!closed)refresh();
                });
            }catch(Exception|OutOfMemoryError failure){
                host.runOnUiThread(()->{
                    if(closed)return;
                    boolean opening=initial==null;
                    busy=false;saving=false;
                    if(failure instanceof TextDocument.EncodingError&&opening){
                        status.setText("Выберите кодировку");pickEncoding(true);return;
                    }
                    if(opening)dispose();else refresh();
                    if(!root&&!opening&&failure instanceof TextDocument.Conflict){
                        offerCopy();return;
                    }
                    host.error(failure instanceof OutOfMemoryError
                        ?new IOException("Недостаточно памяти для этой вставки. Попробуйте меньший фрагмент."):failure);
                });
            }
        });
    }
    private void controls(boolean idle){
        text.setEnabled(idle);text.setFocusableInTouchMode(idle&&!viewOnly);
        text.setFocusable(idle&&!viewOnly);text.setCursorVisible(idle&&!viewOnly);
        encoding.setEnabled(idle);save.setEnabled(idle);back.setEnabled(idle||initial==null&&!saving);
        prev.setEnabled(idle&&page>0);next.setEnabled(idle&&page+1<doc.count);position.setEnabled(idle);
        for(TextView button:new TextView[]{prev,next,save,back})button.setAlpha(button.isEnabled()?1f:0.42f);
    }
    private void refresh(){
        controls(true);
        String state=viewOnly?"Просмотр":edited||doc.dirty()?"Есть изменения":restore?"Резервная копия":"Редактирование";
        status.setText(state);
        encoding.setText(doc.encoding+" ▾");
        encoding.setContentDescription("Кодировка "+doc.encoding+". Изменить кодировку чтения");
        pages.setVisibility(doc.count>1?View.VISIBLE:View.GONE);
        position.setText((page+1)+" / "+doc.count);
        position.setContentDescription("Страница "+(page+1)+" из "+doc.count+". Перейти к странице");
    }
    private void render(long index,String value){
        page=index;initial=value;edited=false;
        text.setText(value);text.setSelection(0);text.scrollTo(0,0);
    }
    private void go(long target){
        if(closed||busy||target<0||target>=doc.count||page==target)return;
        String value=edited?text.getText().toString():null;
        run("Открываем страницу…",()->{
            if(value!=null)doc.put(page,value);
            return doc.read(target);
        },s->render(target,s));
    }
    private void jump(){
        EditText input=host.field("Номер страницы",Long.toString(page+1));
        input.setInputType(InputType.TYPE_CLASS_NUMBER);input.selectAll();
        new ru.tools.FieldDialog(host).setTitle("Страница от 1 до "+doc.count).setView(input)
            .setNegativeButton("Отмена",null).setPositiveButton("Перейти",(d,id)->{
                try{
                    long target=Long.parseLong(input.getText().toString());
                    if(target>=1&&target<=doc.count){go(target-1);return;}
                }catch(NumberFormatException ignored){}
                host.toast("Нет такой страницы");
            }).show();
    }
    private void offerCopy(){
        host.confirm("Файл изменён в другом приложении","Внешняя версия сохранится. Можно записать все страницы редактора под другим именем.","Сохранить копию",()->
            host.ask("Имя отдельной копии","Копия-"+file.getName(),name->{
                if(closed||busy)return;
                saving=true;
                run("Запись копии…",()->{
                    doc.publish(Ops.child(file.getParentFile(),name),false);return true;
                },ok->finish());
            }));
    }
    private void save(){
        if(busy||closed)return;
        if(viewOnly){viewOnly=false;save.setText("Сохранить");refresh();text.requestFocus();return;}
        String value=edited?text.getText().toString():null;
        saving=true;
        run("Проверка изменений…",()->{
            if(value!=null)doc.put(page,value);
            if(!root){
                if(!create&&doc.dirty()){
                    doc.unchanged(file);
                    try{ru.atlas.one.AutoVersions.beforeEdit(host,file);}
                    catch(IOException error){return "Не удалось сохранить версию. Проверьте свободное место и лимит автокопий.";}
                }
                if(create)doc.save();else if(doc.dirty())doc.publish(file,true);return "";
            }
            if(!restore&&!doc.dirty())return null;
            long sample=doc.dirty()?doc.firstEdit():0;
            String old;
            if(restore){
                try(TextDocument before=new TextDocument(snapshot,host.getCacheDir(),false,doc.encoding)){
                    old=before.read(0);
                }catch(TextDocument.EncodingError unavailable){
                    old="Исходник в другой кодировке. Показана только копия.";
                }
            }else old=doc.original(sample);
            return (restore?"Восстановление из копии":"Изменено страниц: "+doc.changedPages())+
                "\nФрагмент страницы "+(sample+1)+"\n"+Analysis.diff(old,doc.read(sample));
        },summary->{
            if(!root){
                if(summary.isEmpty()){finish();return;}
                host.confirm("Сохранить без версии?",summary+" Изменения заменят прежний текст.","Сохранить",()->{
                    if(closed||busy)return;
                    saving=true;
                    run("Проверка изменений…",()->{doc.publish(file,true);return true;},ok->finish());
                });
                return;
            }
            if(summary==null){host.toast("Нет изменений");return;}
            AlertDialog confirm=new ru.tools.FieldDialog(host).setTitle("Записать файл с root?")
                .setMessage(file+"\n\n"+summary+"\n\nОшибка в системном файле может нарушить работу Android. Текущее содержимое заменит предыдущую резервную копию.")
                .setNegativeButton("Отмена",null).setPositiveButton("Записать",(d,id)->{
                    if(closed)return;
                    saving=true;
                    run("Запись с проверкой…",()->{RootText.save(file,host.getNoBackupFilesDir(),snapshot,doc);return true;},ok->finish());
                }).create();
            confirm.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            confirm.show();
        });
    }
    private void finish(){
        dispose();host.toast("Сохранено");
        if(!root)host.go(host.dir);
    }
    private void leave(){
        if(closed||saving)return;
        if(busy){if(initial==null)dispose();return;}
        if(doc.dirty()||edited&&!initial.contentEquals(text.getText()))
            host.confirm("Закрыть без сохранения?","Несохранённые правки на всех страницах будут потеряны.","Закрыть",this::dispose);
        else dispose();
    }
    void dispose(){
        if(closed)return;
        closed=true;
        if(text!=null)text.removeCallbacks(updateHints);
        if(!saving&&work!=null)work.cancel(true);
        if(dialog.isShowing())dialog.dismiss();
        host.textEditor=null;
        io.execute(()->{
            try{if(doc!=null)doc.close();}
            catch(IOException e){android.util.Log.w("Atlas","Не удалось закрыть черновик",e);}
            finally{if(snapshot!=null)snapshot.delete();}
        });
        io.shutdown();
    }
}
