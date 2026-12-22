package ru.fraza;
import android.content.*;
import android.net.Uri;
import java.util.*;
import org.json.*;
public class Main extends Desk {
    Uri clip;
    private String relink="";
    private boolean relinkBook;
    private volatile int generation;
    private void completeLocally(Uri file){
        ask("Два слова или начало фразы","Как пройти",text->{
            int request=++generation;
            work(()->{
                try(java.io.InputStream in=file==null?getAssets().open("language/travel.tsv"):getContentResolver().openInputStream(file)){
                    java.util.function.BooleanSupplier stop=()->generation!=request||Thread.currentThread().isInterrupted();
                    Runtime vm=Runtime.getRuntime();
                    long spare=vm.maxMemory()-vm.totalMemory()+vm.freeMemory();
                    if(spare<20L*1024*1024)return "Недостаточно памяти для загрузки. Откройте поиск по карточкам.";
                    return LocalLanguage.read(in,stop).generate(text,new Random(),stop);
                }catch(java.io.InterruptedIOException cancelled){return "";}
                catch(OutOfMemoryError limit){return "Не хватает памяти. Используйте меньшую модель или поиск по карточкам.";}
            },result->{if(request==generation)show("Локальное продолжение",result);});
        });
    }
    @Override protected void onDestroy(){generation++;super.onDestroy();}
    static String[] ids(SharedPreferences p,boolean due){
        return p.getAll().keySet().stream().filter(k->k.startsWith("card")&&(!due||p.getLong("at"+k,0)<=System.currentTimeMillis())).sorted().toArray(String[]::new);
    }
    static String check(SharedPreferences p){int n=ids(p,true).length;return n==0?"":"Карточек для повторения • "+n;}
    void init(){
        info.setText("Запоминайте фразы из фильмов. После ответа карточка вернётся через 1, 3, 7, 14 или 30 дней.");
        key(ru.atlas.one.R.drawable.bt_clock,"Повторить сегодня",()->cards(true));key(ru.atlas.one.R.drawable.atlas_phrase,"Все карточки",()->cards(false));
        key(ru.atlas.one.R.drawable.wifi_history,"Вернуть последнюю удалённую карточку",()->{
            String id=get("undoId");
            if(id.isEmpty()||prefs.contains(id)){say("Нет удалённой карточки");return;}
            prefs.edit().putString(id,get("undoCard")).putInt("lvl"+id,prefs.getInt("undoLevel",0))
                .putLong("at"+id,prefs.getLong("undoTime",0)).remove("undoId").remove("undoCard").remove("undoTime").remove("undoLevel").apply();
            say("Карточка восстановлена");
        });
        key(ru.atlas.one.R.drawable.drop_launch,"Продолжить фразу офлайн",()->menu("Триграммы · без сети",new String[]{
            "Пример из путешествий","Загрузить свою модель TSV","Как подготовить модель"},which->{
            if(which==0)completeLocally(null);
            if(which==1)pick("*/*",27);
            if(which==2)show("Модель слов","Четыре столбца TSV в UTF-8 · первое слово, второе слово, следующее слово и частота. Пример в файле\nкак\tпройти\tк\t3\nпройти\tк\tмузею?\t1\nДо 1 МиБ и 20 000 строк.");
        }));
        key(ru.atlas.one.R.drawable.one_clear,"Отменить генерацию",()->{generation++;say("Генерация остановлена");});
        key(ru.atlas.one.R.drawable.one_search,"Локальный подбор • похожие фразы",()->ask("Поиск по карточкам без сети","",query->
            work(()->Neighbors.search(query,prefs.getAll()),result->show("Пять ближайших совпадений",result))));
        key(ru.atlas.one.R.drawable.bt_add,"Добавить фразу",()->add("",0,null));
        key(ru.atlas.one.R.drawable.drop_download,"Словарь • импорт TSV",()->confirm("Выберите UTF-8 файл с двумя столбцами через табуляцию. Заменится только импортированный словарь. Карточки сохранятся.",()->pick("*/*",3)));
        key(ru.atlas.one.R.drawable.atlas_book,"Словарь • найти",()->ask("Слово или выражение","",s->work(()->lookup(s),t->show(s,t.isEmpty()?"Совпадений нет":t))));
        key(ru.atlas.one.R.drawable.atlas_play,"Добавить из видео",()->pick("video/*",1));
        key(ru.atlas.one.R.drawable.bt_clock,"Напоминания • вкл / выкл",()->Reminder.schedule(this,false));
        key(ru.atlas.one.R.drawable.atlas_car,"В дороге • аудиоуроки",()->ru.drive.DriveActivity.launch(this));
        Intent i=getIntent();if("ru.fraza.ADD".equals(i.getAction())){
            Uri u=i.getData();if(u!=null&&!"content".equals(u.getScheme()))u=null;
            if(u!=null)persist(u);
            String book=i.getStringExtra("book");
            add(i.getStringExtra("phrase"),Math.max(0,i.getLongExtra("ms",0)),u,book==null?"":book,i.getIntExtra("paragraph",0),i.getIntExtra("chapter",0));
        }
    }
    @Override protected void onSaveInstanceState(android.os.Bundle out){
        out.putString("relink",relink);out.putBoolean("bookLink",relinkBook);super.onSaveInstanceState(out);
    }
    @Override protected void onRestoreInstanceState(android.os.Bundle saved){
        super.onRestoreInstanceState(saved);relink=saved.getString("relink","");relinkBook=saved.getBoolean("bookLink");
    }
    protected void onActivityResult(int c,int r,Intent i){
        if(c==36){
            String old=relink;boolean book=relinkBook;relink="";
            if(!old.isEmpty()&&r==RESULT_OK&&i!=null&&i.getData()!=null){
                Uri selected=i.getData();
                say("Сверяем источник со связанными карточками…");
                work(()->SourceLinks.prepare(this,old,book,selected),change->change.confirm(this,()->{}));
            }
            return;
        }
        if(c==27&&r==RESULT_OK&&i!=null&&i.getData()!=null){completeLocally(i.getData());return;}
        if(c==3&&r==RESULT_OK&&i!=null&&i.getData()!=null){
            work(()->{
                String raw=text(getContentResolver().openInputStream(i.getData()));
                Map<String,String> parsed=dictionary(raw);
                if(parsed.isEmpty())throw new java.io.IOException("Нет пар «слово и перевод»");
                android.util.AtomicFile file=new android.util.AtomicFile(new java.io.File(getFilesDir(),"lexicon.tsv"));
                synchronized(Main.class){
                    java.io.FileOutputStream out=file.startWrite();
                    try{out.write(raw.getBytes("UTF-8"));file.finishWrite(out);}
                    catch(Exception e){file.failWrite(out);throw e;}
                }
                return parsed.size();
            },n->say("Импортировано слов • "+n));return;
        }
        if(c==1&&r==RESULT_OK&&i!=null&&i.getData()!=null){
            clip=i.getData();persist(clip);
            ask("Позиция в секундах","0",t->add("",Math.multiplyExact(Math.max(0L,Long.parseLong(t)),1000L),clip));
        }
    }
    static String norm(String s){return s.trim().toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{P}]+"," ").trim();}
    static Map<String,String> dictionary(String raw)throws Exception{
        Map<String,String> m=new LinkedHashMap<>();
        java.io.BufferedReader in=new java.io.BufferedReader(new java.io.StringReader(raw));
        String row;while((row=in.readLine())!=null){
            int i=row.indexOf('\t');if(i<1||row.length()>4096)continue;
            String k=norm(row.substring(0,i).replace("\ufeff","")),v=row.substring(i+1).trim();
            if(!k.isEmpty()&&!v.isEmpty())m.put(k,v);
            if(m.size()>30000)throw new java.io.IOException("Разделите словарь на части до 30 000 строк");
        }return m;
    }
    String lookup(String input)throws Exception{
        String k=norm(input);
        synchronized(Main.class){
            java.io.File f=new java.io.File(getFilesDir(),"lexicon.tsv");
            if(f.isFile()){
                String hit=dictionary(text(new android.util.AtomicFile(f).openRead())).get(k);
                if(hit!=null)return hit;
            }
        }
        return dictionary("hello\tпривет\nthank you\tспасибо\ngood morning\tдоброе утро\nsee you\tдо встречи\nyes\tда\nno\tнет\nsorry\tпростите\nplease\tпожалуйста").getOrDefault(k,"");
    }
    void add(String src,long ms,Uri u){add(src,ms,u,"",0,0);}
    void add(String src,long ms,Uri u,String book,int paragraph,int chapter){
        ask("Фраза",src==null?"":src,f->{
            if(f.trim().isEmpty())return;
            ArrayList<String> similar=new ArrayList<>(),labels=new ArrayList<>();
            work(()->{
                String k=norm(f);
                for(String id:ids(prefs,false)){
                    try{
                        String existing=new JSONArray(get(id)).getString(0),n=norm(existing);
                        boolean exact=n.equals(k);
                        if(exact||(!n.isEmpty()&&!k.isEmpty()&&(k.contains(n)||n.contains(k))&&similar.size()<8)){
                            similar.add(0,id);labels.add(0,(exact?"Совпадение • ":"Похоже • ")+existing);
                            if(exact)break;
                        }
                    }catch(JSONException ignored){}
                }
                try{return lookup(f);}catch(Exception e){return "";}
            },hint->{
                Runnable create=()->ask("Перевод",hint,t->{
                    if(t.isEmpty())return;
                    String id="card"+System.currentTimeMillis()+"-"+UUID.randomUUID();
                    JSONArray row=new JSONArray().put(f).put(t).put(ms).put(u==null?"":u.toString()).put(book).put(paragraph).put(chapter);
                    put(id,row.toString());
                    Uri source=book.startsWith("content://")?Uri.parse(book):u;
                    if(source==null){say("Карточка сохранена");return;}
                    say("Карточка сохранена. Проверяем источник…");
                    SourceLinks.fingerprint(this,id,source,row.toString());
                });
                if(similar.isEmpty()){create.run();return;}
                labels.add("Создать новую карточку");
                menu("Изменить перевод, сохранив позицию и повторения?",labels.toArray(new String[0]),n->{
                    if(n==similar.size()){create.run();return;}
                    String id=similar.get(n),snapshot=get(id);
                    try{
                        JSONArray row=new JSONArray(snapshot);
                        ask("Дополнить перевод",row.getString(1),t->{
                            if(!snapshot.equals(get(id))||t.isEmpty())return;
                            try{row.put(1,t);put(id,row.toString());say("Обновлено");}catch(JSONException e){error(e);}
                        });
                    }catch(Exception e){error(e);}
                });
            });
        });
    }
    void cards(boolean due){
        String[] all=ids(prefs,due);
        if(due&&all.length==0){say("На сегодня повторений больше нет");return;}
        if(due){review(all[0]);return;}
        menu("Словарь",Arrays.stream(all).map(k->{try{return new JSONArray(get(k)).getString(0);}catch(Exception e){return "—";}}).toArray(String[]::new),n->review(all[n]));
    }
    void review(String k){
        JSONArray row;try{row=new JSONArray(get(k));}catch(Exception e){say("Эту карточку не удалось прочитать");return;}
        boolean book=row.optString(4).startsWith("content://");
        String source=row.optString(book?4:3);
        List<String> choices=new ArrayList<>(Arrays.asList("Показать ответ",book?"Книга • "+(row.optInt(6)>0?"глава "+row.optInt(6)+" • ":"")+"абзац "+(row.optInt(5)+1):"Открыть фрагмент • "+row.optLong(2)/1000+" с","Удалить"));
        if(source.startsWith("content://"))choices.add(book?"Найти перемещённую книгу":"Найти перемещённое видео");
        menu(row.optString(0),choices.toArray(new String[0]),i->{
            if(i==3){
                relink=source;relinkBook=book;pick(book?"*/*":"video/*",36);return;
            }
            if(i==0)menu(row.optString(1),new String[]{"Ещё раз через 10 минут","Помню"},j->{
                int level=j==0?0:Math.min(4,Math.max(0,prefs.getInt("lvl"+k,0)))+1;
                prefs.edit().putInt("lvl"+k,level).putLong("at"+k,System.currentTimeMillis()+60000L*new int[]{10,1440,4320,10080,20160,43200}[level]).apply();cards(true);
            });
            if(i==1){
                if(row.optString(4).startsWith("content://")){
                    open(new Intent(this,ru.reader.Main.class).putExtra("book",row.optString(4)).putExtra("paragraph",row.optInt(5)));return;
                }
                if(row.optString(3).isEmpty()){say("Видео не прикреплено");return;}
                open(new Intent("ru.volna.FRAGMENT").setClassName("ru.atlas.one","ru.volna.Home").setData(Uri.parse(row.optString(3))).addFlags(1).putExtra("ms",row.optLong(2)));
            }
            if(i==2)confirm("Удалить карточку? До следующего удаления её можно восстановить.",()->prefs.edit().putString("undoId",k).putString("undoCard",get(k)).putInt("undoLevel",prefs.getInt("lvl"+k,0)).putLong("undoTime",prefs.getLong("at"+k,0)).remove(k).remove("lvl"+k).remove("at"+k).apply());
        });
    }
}
