package ru.reader;
import android.content.*;
import android.net.Uri;
import android.speech.tts.*;
import android.widget.*;
import java.util.*;
public class Main extends Desk {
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
        key(ru.atlas.one.R.drawable.bt_paper,"Абзацы",()->paragraphs(pos));
        key(ru.atlas.one.R.drawable.one_search,"Найти в книге",()->ask("Поиск со следующего абзаца","",value->{
            String word=value.trim().toLowerCase(Locale.ROOT);
            if(word.isEmpty())return;
            for(int i=1;i<=rows.length;i++){
                int at=(pos+i)%rows.length;
                if(rows[at].toLowerCase(Locale.ROOT).contains(word)){stop();pos=at;render();return;}
            }
            say("Совпадений нет");
        }));
        key(ru.atlas.one.R.drawable.one_star,"Закладки и заметки",this::bookmarks);
        key(ru.atlas.one.R.drawable.wifi_speed,"Скорость",()->menu("Темп",new String[]{"0,75×","1×","1,25×","1,5×"},n->{prefs.edit().putFloat("rate",.75f+n*.25f).apply();if(playing)speak();}));
        key(ru.atlas.one.R.drawable.atlas_car,"В дороге • Android Auto",()->{stop();ru.drive.DriveActivity.launch(this);});
        content=label("",21,new ru.atlas.one.OnePalette(this).ink);content.setTextIsSelectable(true);
        content.setCustomSelectionActionModeCallback(new android.view.ActionMode.Callback(){
            public boolean onCreateActionMode(android.view.ActionMode mode,android.view.Menu m){m.add(0,7732,0,"Во Фразу");return true;}
            public boolean onPrepareActionMode(android.view.ActionMode mode,android.view.Menu m){return false;}
            public void onDestroyActionMode(android.view.ActionMode mode){}
            public boolean onActionItemClicked(android.view.ActionMode mode,android.view.MenuItem item){
                if(item.getItemId()!=7732)return false;
                int a=content.getSelectionStart(),b=content.getSelectionEnd();String s=content.getText().toString();
                if(a<0||b<0||a==b)return false;
                String selection=s.substring(Math.min(a,b),Math.max(a,b));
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
            public void onDone(String id){runOnUiThread(()->{if(!isDestroyed()&&!isFinishing()&&playing&&(""+epoch).equals(id)){if(pos+1<rows.length){pos++;render();speak();}else stop();}});}
        });
        String source=getIntent().getStringExtra("book");
        if(source!=null&&source.startsWith("content://")){
            getIntent().removeExtra("book");load(Uri.parse(source),getIntent().getIntExtra("paragraph",0));
        }else if(!get("doc").isEmpty())load(Uri.parse(get("doc")));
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
        String key="marks."+get("doc")+".";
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
        NavigableMap<Integer,Integer> starts=new TreeMap<>();
        String s=Epub.read(context.getCacheDir(),context.getContentResolver().openInputStream(u),starts);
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
                parts.add(part);
            }
        }
        return parts.toArray(new String[0]);
    }
    String loaded="",relink="";
    int request;
    void load(Uri u){load(u,-1);}
    void load(Uri u,int target){
        stop();int id=++request;Map<Integer,Integer> sections=new HashMap<>();
        work(()->paragraphs(this,u,sections),next->{
            if(id!=request)return;
            if(next.length==0){say("Документ пуст");return;}
            stop();chapters=sections;loaded=u.toString();put("doc",loaded);rows=next;pos=Math.max(0,Math.min(rows.length-1,target>=0?target:prefs.getInt(get("doc"),0)));render();
        });
    }
    void render(){if(rows.length==0)return;prefs.edit().putInt(loaded,pos).apply();info.setText((chapters.containsKey(pos)?"Глава "+chapters.get(pos)+" · ":"")+(playing?"Читаю":"Абзац")+" • "+(pos+1)+" из "+rows.length);content.setText(rows[pos]);}
    void stop(){epoch++;playing=false;if(voice!=null)voice.stop();render();}
    protected void onResume(){
        super.onResume();
        if(!playing&&rows.length>0){
            if(!loaded.equals(get("doc"))&&!get("doc").isEmpty()){load(Uri.parse(get("doc")));return;}
            pos=Math.max(0,Math.min(rows.length-1,prefs.getInt(loaded,pos)));render();
        }
    }
    void speak(){
        if(!ready||rows.length==0){say("Проверьте голос и откройте книгу");return;}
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
        if(c==1){persist(selected);load(selected);}
        if(c==36&&!relink.isEmpty()){
            String from=relink;relink="";
            say("Проверяем книгу и связанные карточки…");
            work(()->ru.fraza.SourceLinks.prepare(this,from,true,selected),change->change.confirm(this,()->load(selected)));
        }
    }
    protected void onDestroy(){request++;ready=false;if(voice!=null){if(playing)stop();voice.shutdown();}super.onDestroy();}
    void copyExcerpt(String s){getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Фрагмент",s));}
}
