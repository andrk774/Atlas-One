package ru.reader;
import android.content.*;
import android.net.Uri;
import android.speech.tts.*;
import android.widget.*;
import java.util.*;
public class Main extends Desk {
    final ReadingTools tools=new ReadingTools(this);
    Epub.Notes notes=new Epub.Notes();
    private Map<Integer,Integer> chapters=new HashMap<>();
    TextToSpeech voice;String[] rows={};int pos,epoch;boolean ready,playing;TextView content;
    void init(){
        info.setText("TXT, Markdown и EPUB без защиты. До 4 МБ текста. Позиция сохраняется.");
        key(ru.atlas.one.R.drawable.bt_folder,"Открыть TXT, Markdown или EPUB",()->pick("*/*",1));
        key(ru.atlas.one.R.drawable.atlas_phrase,"Найти перемещённую книгу для карточек",()->{
            relink=get("doc");
            if(relink.isEmpty()){say("Выберите книгу через связанную карточку во «Фразе».");return;}
            stop();pick("*/*",36);
        });
        key(ru.atlas.one.R.drawable.bt_play,"Воспроизведение / пауза",()->{if(playing)stop();else speak();});
        key(ru.atlas.one.R.drawable.bt_folder,"Полки, кодировка, голос и перевод",tools::menu);
        key(ru.atlas.one.R.drawable.atlas_phrase,"Перевести абзац",()->{
            if(rows.length==0){say("Откройте книгу");return;}
            translateRange(0,rows[pos].length(),false);
        });
        key(ru.atlas.one.R.drawable.bt_paper,"Абзацы",()->paragraphs(pos));
        key(ru.atlas.one.R.drawable.one_search,"Найти в книге",()->ask("Слово или фраза","",v->{
            String[] document=rows;
            if(v.trim().isEmpty())return;
            work(()->hits(document,v.trim()),found->{
                if(document!=rows)return;
                if(found.isEmpty())say("Совпадений нет");else matches(document,found,0);
            });
        }));
        key(ru.atlas.one.R.drawable.bt_clock,"Таймер чтения",()->menu("Когда остановить озвучивание?",
            new String[]{"В конце текущей главы","Отключить таймер"},n->{
                if(n==0&&!chapters.containsKey(pos)){say("В этом документе нет глав");return;}
                untilChapter=n==0; say(untilChapter?"Остановлюсь перед следующей главой":"Таймер выключен");
            }));
        key(ru.atlas.one.R.drawable.bt_paper,"Оформление текста",()->menu("Ширина строки и интервал",
            new String[]{"Во всю ширину · 1,0","Во всю ширину · 1,5","Узкая колонка · 1,0","Узкая колонка · 1,5"},n->{
                prefs.edit().putInt("typography",n).apply();formatText();
            }));
        key(ru.atlas.one.R.drawable.one_star,"Закладки и заметки",this::bookmarks);
        key(ru.atlas.one.R.drawable.wifi_speed,"Скорость",()->menu("Темп",new String[]{"0,75×","1×","1,25×","1,5×"},n->{prefs.edit().putFloat("rate",.75f+n*.25f).apply();if(playing)speak();}));
        key(ru.atlas.one.R.drawable.atlas_car,"В дороге • Android Auto",()->{stop();ru.drive.DriveActivity.launch(this);});
        content=label("",21,new ru.atlas.one.OnePalette(this).ink);content.setTextIsSelectable(true);formatText();
        content.setOnTouchListener((v,event)->{
            if(event.getAction()!=android.view.MotionEvent.ACTION_UP||!notes.paragraphs.containsKey(pos))return false;
            int index=content.getOffsetForPosition(event.getX(),event.getY());
            String raw=content.getText().toString();
            for(Map.Entry<String,String> entry:notes.paragraphs.get(pos).entrySet()){
                int begin=raw.indexOf(entry.getKey());
                if(begin>=0&&index>=begin&&index<begin+entry.getKey().length()){
                    show("Сноска "+entry.getKey(),entry.getValue());return true;
                }
            }
            return false;
        });
        content.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback(){
            public boolean onCreateActionMode(android.view.ActionMode mode,android.view.Menu m){m.add(0,7734,0,"Перевести");m.add(0,7732,1,"Во Фразу");m.add(0,7733,1,"Поделиться цитатой");return true;}
            public boolean onPrepareActionMode(android.view.ActionMode mode,android.view.Menu m){return false;}
            public void onDestroyActionMode(android.view.ActionMode mode){}
            public boolean onActionItemClicked(android.view.ActionMode mode,android.view.MenuItem item){
                if(item.getItemId()!=7732&&item.getItemId()!=7733&&item.getItemId()!=7734)return false;
                int a=content.getSelectionStart(),b=content.getSelectionEnd();String s=content.getText().toString();
                if(a<0||b<0||a==b)return false;
                if(item.getItemId()==7734){
                    mode.finish();translateRange(Math.min(a,b),Math.max(a,b),true);return true;
                }
                String selection=s.substring(Math.min(a,b),Math.max(a,b));
                if(item.getItemId()==7733){
                    final String chapter=chapters.containsKey(pos)?" · Глава "+chapters.get(pos):"";
                    final String doc=loaded;mode.finish();stop();
                    work(()->{
                        try(android.database.Cursor cursor=getContentResolver().query(Uri.parse(doc),new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){
                            if(cursor!=null&&cursor.moveToFirst()&&cursor.getString(0)!=null)
                                return new java.io.File(cursor.getString(0).replace('\\','/')).getName();
                        }catch(Exception ignored){}
                        return "Книга";
                    },title->{
                        String excerpt=selection+"\n\n— "+title+chapter;
                        confirm(excerpt,()->open(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,excerpt),"Поделиться цитатой")));
                    });return true;
                }
                java.text.BreakIterator sentences=java.text.BreakIterator.getSentenceInstance();
                sentences.setText(s);int start=sentences.preceding(Math.min(a,b)+1),end=sentences.following(Math.max(a,b)-1);
                int more=sentences.next();
                String context=s.substring(Math.max(0,start),more<0?(end<0?s.length():end):more);
                mode.finish();stop();
                menu("Во Фразу",new String[]{"Только выделенное","С контекстом • сначала просмотр","Копировать выделенное"},n->{
                    if(n==2){copyExcerpt(selection);return;}
                    String value=n==0?selection:context;
                    confirm("Отправить во Фразу?\n\n"+value,()->{
                        try{startActivity(new Intent("ru.fraza.ADD").setClassName("ru.atlas.one","ru.fraza.Main").putExtra("phrase",value).putExtra("book",get("doc")).putExtra("paragraph",pos).putExtra("chapter",chapters.getOrDefault(pos,0)));}
                        catch(ActivityNotFoundException|SecurityException e){confirm("Фраза недоступна. Скопировать текст?",()->copyExcerpt(value));}
                    });
                });return true;
            }
        });
        voice=new TextToSpeech(this,status->{if(isFinishing()||isDestroyed())return;ready=status==0;if(!ready)say("Движок озвучки недоступен");});
        voice.setOnUtteranceProgressListener(new UtteranceProgressListener(){
            public void onStart(String id){}
            @Override @SuppressWarnings("deprecation") // Abstract on older and current Android SDKs.
                    public void onError(String id){onError(id,TextToSpeech.ERROR);}
                    @Override public void onError(String id,int code){runOnUiThread(()->{if(!isFinishing()&&!isDestroyed()&&(""+epoch).equals(id)){stop();say("Установите голос для этого языка");}});}
            public void onDone(String id){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()&&playing&&(""+epoch).equals(id)){advance();}});}
        });
        String source=getIntent().getStringExtra("book");
        if(source!=null&&source.startsWith("content://")){
            getIntent().removeExtra("book");load(Uri.parse(source),getIntent().getIntExtra("paragraph",-1));
        }else if(!get("doc").isEmpty())load(Uri.parse(get("doc")));
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        if(content!=null)formatText();
    }
    private Runnable restoreExcerpt;
    void translateRange(int from,int to,boolean restoreSelection){
        if(pos<0||pos>=rows.length||from<0||to>rows[pos].length()||to<=from)return;
        if(to-from>3500){say("Выделите фрагмент до 3500 символов");return;}
        final int paragraph=pos;final String[] document=rows;
        android.view.ViewParent parent=content.getParent();
        while(parent!=null&&!(parent instanceof ScrollView))parent=parent.getParent();
        ScrollView scroll=(ScrollView)parent;
        int y=scroll==null?0:scroll.getScrollY();
        stop();
        restoreExcerpt=()->{
            if(isDestroyed()||isFinishing()||rows!=document||pos!=paragraph)return;
            if(restoreSelection&&content.getText() instanceof android.text.Spannable&&to<=content.length())
                android.text.Selection.setSelection((android.text.Spannable)content.getText(),from,to);
            if(scroll!=null)scroll.scrollTo(0,y);
        };
        try{
            ru.fraza.translate.TranslatorActivity.open(this,document[paragraph].substring(from,to),
                    "",0,loaded,paragraph,chapters.getOrDefault(paragraph,0));
        }catch(RuntimeException error){restoreExcerpt=null;say("Переводчик недоступен");}
    }
    boolean untilChapter;
    static String markKey(String uri){return "marks."+uri+".";}
    void advance(){
        if(pos+1>=rows.length){untilChapter=false;stop();return;}
        boolean end=untilChapter&&!Objects.equals(chapters.get(pos),chapters.get(pos+1));
        pos++;
        if(end){untilChapter=false;stop();say("Глава закончилась");}
        else speak();
    }
    void formatText(){
        int mode=prefs.getInt("typography",0), inset=mode>=2?getResources().getDisplayMetrics().widthPixels/9:0;
        content.setPadding(inset,content.getPaddingTop(),inset,content.getPaddingBottom());
        content.setLineSpacing(0,(mode&1)==1?1.5f:1);
        content.setTextDirection(android.view.View.TEXT_DIRECTION_FIRST_STRONG);
        content.setTextAlignment(android.view.View.TEXT_ALIGNMENT_TEXT_START);
    }
    static List<Long> hits(String[] book,String word)throws java.io.IOException{
        ArrayList<Long> result=new ArrayList<>();
        if(word.isEmpty())return result;
        java.util.regex.Pattern literal=java.util.regex.Pattern.compile(word,java.util.regex.Pattern.LITERAL|java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.UNICODE_CASE);
        for(int i=0;i<book.length;i++){
            java.util.regex.Matcher m=literal.matcher(book[i]);
            while(m.find()){
                if(result.size()==100000)throw new java.io.IOException("Больше 100 000 совпадений. Уточните запрос");
                result.add(((long)i<<32)|m.start());
            }
        }
        return result;
    }
    Runnable returnSearch;
    void matches(String[] doc,List<Long> results,int first){
        if(doc!=rows)return;
        int end=Math.min(first+80,results.size());
        List<String> labels=new ArrayList<>();
        if(first>0)labels.add("← Ранее");
        for(int n=first;n<end;n++){
            long x=results.get(n);
            int at=(int)(x>>>32), offset=(int)x;
            labels.add((at+1)+"  ·  "+doc[at].substring(Math.max(0,offset-24),Math.min(doc[at].length(),offset+48)));
        }
        if(end<results.size())labels.add("Далее →");
        menu("Совпадения · "+results.size(),labels.toArray(new String[0]),n->{
            if(doc!=rows)return;
            int index=first+n-(first>0?1:0);
            if(index<first){matches(doc,results,first-80);return;}
            if(index==end){matches(doc,results,end);return;}
            stop();pos=(int)(results.get(index)>>>32);render();
            returnSearch=()->matches(doc,results,first);
        });
    }
    @SuppressWarnings("deprecation")
    @Override public void onBackPressed(){
        Runnable search=returnSearch;returnSearch=null;
        if(search!=null){search.run();return;}
        super.onBackPressed();
    }
    void paragraphs(int index){
        if(rows.length==0){say("Откройте документ");return;}
        String[] document=rows;
        int start=index/150*150,end=Math.min(rows.length,start+150);
        ArrayList<String> labels=new ArrayList<>();
        if(start>0)labels.add("← Предыдущие");
        for(int i=start;i<end;i++)labels.add((i+1)+"  "+rows[i].substring(0,Math.min(48,rows[i].length())));
        if(end<rows.length)labels.add("Далее →");
        menu("Перейти",labels.toArray(new String[0]),n->{
            if(document!=rows)return;
            int i=start+n-(start>0?1:0);
            if(i<start||i==end){paragraphs(i);return;}
            stop();pos=i;render();
        });
    }
    void bookmarks(){
        if(rows.length==0){say("Откройте книгу");return;}
        final String[] book=rows;
        int current=pos;
        String key=markKey(loaded);
        List<Integer> marks=new ArrayList<>();
        for(String k:prefs.getAll().keySet())if(k.startsWith(key)){
            try{int j=Integer.parseInt(k.substring(key.length()));if(j>=0&&j<rows.length)marks.add(j);}
            catch(NumberFormatException ignored){}
        }
        Collections.sort(marks);
        List<String> labels=new ArrayList<>();labels.add("Добавить или изменить • "+(current+1));
        for(int j:marks)labels.add((j+1)+"  "+get(key+j));
        menu("Закладки",labels.toArray(new String[0]),i->{
            if(book!=rows)return;
            if(i==0){
                String value=get(key+current);
                if(value.isEmpty())value=book[current].substring(0,Math.min(60,book[current].length()));
                ask("Заметка к абзацу "+(current+1),value,t->{
                    if(t.trim().isEmpty()){say("Введите название");return;}
                    put(key+current,t.substring(0,Math.min(1000,t.length())));say("Закладка сохранена");
                });return;
            }
            int dest=marks.get(i-1);
            menu("Абзац "+(dest+1),new String[]{"Перейти к абзацу","Удалить закладку"},k->{
                if(book!=rows)return;
                if(k==0){stop();pos=dest;render();}
                else prefs.edit().remove(key+dest).apply();
            });
        });
    }
    public static String[] paragraphs(Context context,Uri u,Map<Integer,Integer> sections)throws Exception{
        return paragraphs(context,u,sections,null);
    }
    static String[] paragraphs(Context context,Uri u,Map<Integer,Integer> sections,Epub.Notes notes)throws Exception{
        String encoding=context.getSharedPreferences("data.reader",0).getString("encoding/"+u,"UTF-8");
        NavigableMap<Integer,Integer> starts=new TreeMap<>();
        String s=Epub.read(context.getCacheDir(),context.getContentResolver().openInputStream(u),starts,encoding,notes);
        if(s.startsWith("\uFEFF"))s=s.substring(1);
        ArrayList<String> parts=new ArrayList<>();
        for(int i=0;i<s.length();){
            char ch=s.charAt(i);
            if(ch=='\r'||ch=='\n'){i++;continue;}
            int from=i;
            while(i<s.length()&&i-from<3000&&s.charAt(i)!='\n'&&s.charAt(i)!='\r')i++;
            if(i<s.length()&&Character.isHighSurrogate(s.charAt(i-1))&&Character.isLowSurrogate(s.charAt(i)))i--;
            if(parts.size()>=100000)throw new java.io.IOException("Больше 100 000 абзацев. Разделите текст");
            String part=s.substring(from,i);
            if(!part.trim().isEmpty()){
                Map.Entry<Integer,Integer> chapter=starts.floorEntry(from);
                if(chapter!=null)sections.put(parts.size(),chapter.getValue());
                if(notes!=null)notes.paragraph(parts.size(),from,part);
                parts.add(part);
            }
        }
        return parts.toArray(new String[0]);
    }
    String loaded="",relink="",bookKey="";
    int request;
    void load(Uri u){load(u,-1);}
    void load(Uri u,int target){
        stop();untilChapter=false;int id=++request;Map<Integer,Integer> sections=new HashMap<>();
        Epub.Notes pending=new Epub.Notes();
        java.util.concurrent.atomic.AtomicReference<String> key=new java.util.concurrent.atomic.AtomicReference<>();
        work(()->{
            String[] paragraphs=paragraphs(this,u,sections,pending);
            key.set(BookPosition.key(paragraphs));
            return paragraphs;
        },next->{
            if(id!=request)return;
            if(next.length==0){say("Документ пуст");return;}
            returnSearch=null;stop();notes=pending;tools.clearParallel();chapters=sections;loaded=u.toString();put("doc",loaded);rows=next;
            bookKey=key.get();pos=BookPosition.read(prefs,loaded,bookKey,target,rows.length);render();tools.readParallel(get(tools.pairKey()));
        });
    }
    void render(){if(rows.length==0)return;BookPosition.save(prefs,loaded,bookKey,pos);info.setText((chapters.containsKey(pos)?"Глава "+chapters.get(pos)+" · ":"")+(playing?"Читаю":"Абзац")+" • "+(pos+1)+" из "+rows.length+tools.estimate(chapters));content.setText(rows[pos]);tools.showPair();}
    void stop(){epoch++;playing=false;if(voice!=null)voice.stop();render();}
    @Override protected void onPause(){tools.resumed=false;tools.saveTime();super.onPause();}
    protected void onResume(){
        super.onResume();tools.resumed=true;tools.startTime();
        if(!playing&&rows.length>0){
            if(!loaded.equals(get("doc"))&&!get("doc").isEmpty()){restoreExcerpt=null;load(Uri.parse(get("doc")));return;}
            pos=Math.max(0,Math.min(rows.length-1,prefs.getInt(loaded,pos)));render();
            if(restoreExcerpt!=null){content.post(restoreExcerpt);restoreExcerpt=null;}
        }
    }
    void speak(){
        if(!ready||rows.length==0){say("Проверьте голос и откройте книгу");return;}
        if(!playing&&!tools.useVoice())return;
        ru.drive.DriveService.stopLocal();
        voice.setSpeechRate(prefs.getFloat("rate",1));playing=true;render();
        if(voice.speak(rows[pos],TextToSpeech.QUEUE_FLUSH,null,""+(++epoch))<0)stop();
    }
    @Override protected void onSaveInstanceState(android.os.Bundle out){
        out.putString("relink",relink);super.onSaveInstanceState(out);
    }
    @Override protected void onRestoreInstanceState(android.os.Bundle saved){
        super.onRestoreInstanceState(saved);relink=saved.getString("relink","");
    }
    protected void onActivityResult(int c,int r,Intent i){
        if(r!=RESULT_OK||i==null||i.getData()==null)return;
        Uri selected=i.getData();
        if(c==1){persist(selected);tools.preview(selected,true);}
        if(c==77){persist(selected);tools.readParallel(selected.toString());}
        if(c==36&&!relink.isEmpty()){
            String from=relink;relink="";
            say("Проверяем книгу и связанные карточки…");
            work(()->ru.fraza.SourceLinks.prepare(this,from,true,selected),change->change.confirm(this,()->load(selected)));
        }
    }
    protected void onDestroy(){request++;ready=false;if(voice!=null){if(playing)stop();voice.shutdown();}super.onDestroy();}
    void copyExcerpt(String s){getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Фрагмент",s));}
}
