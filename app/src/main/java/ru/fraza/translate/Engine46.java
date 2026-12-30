package ru.fraza.translate;

import android.content.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.*;
import com.google.mlkit.nl.languageid.*;
import com.google.mlkit.nl.translate.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import java.util.function.Consumer;
import org.json.*;

/** One explicit plan per request. A failed invocation can never switch providers. */
final class Engine46 {
    static final String AUTO="auto",LOCAL="device",TERMS="lexicon";
    static final Locale RU=Locale.forLanguageTag("ru");
    static String code(String s){return Catalog46.canonical(s);}
    static String name(String code){
        if(code.equals(AUTO))return "Определить";
        String built=Offline47.label(code);
        if(built!=null)return built;
        String s=Locale.forLanguageTag(code).getDisplayName(RU);
        return s.isEmpty()?code:Character.toUpperCase(s.charAt(0))+s.substring(1);
    }
    static String title(String id){
        if(AUTO.equals(id))return "Автовыбор";
        if(Neural48.ID.equals(id))return "Нейроперевод офлайн";
        if(Offline47.ID.equals(id))return "Встроенный словарь";
        if(LOCAL.equals(id))return "На устройстве";
        if(TERMS.equals(id))return "Мой глоссарий";
        return Cloud46.label(id);
    }
    static Map<String,String> local(){
        Map<String,String> tags=new LinkedHashMap<>();
        for(String s:TranslateLanguage.getAllLanguages())tags.put(code(s),s);
        return tags;
    }
    static List<String> languages(Context c){
        Set<String> set=new TreeSet<>(local().keySet());
        set.addAll(Offline47.languages(c).keySet());
        set.addAll(Cloud46.allLanguages(c));
        set.remove("");set.remove("und");
        List<String> names=new ArrayList<>(set);
        names.sort(Comparator.comparing(Engine46::name));
        return names;
    }
    static Map<String,Long> sizes(Context c){
        Map<String,Long> sizes=new HashMap<>();
        try(BufferedReader in=new BufferedReader(new InputStreamReader(c.getAssets().open("language/models46.tsv"),"UTF-8"))){
            String s;
            while((s=in.readLine())!=null){
                String[] p=s.split("\t");sizes.put(code(p[0]),Long.parseLong(p[1]));
            }
        }catch(Exception ignored){}
        return sizes;
    }
    static Set<String> installed()throws Exception{
        Set<String> found=new HashSet<>();found.add("en");
        for(TranslateRemoteModel model:Tasks.await(RemoteModelManager.getInstance().getDownloadedModels(
                TranslateRemoteModel.class),15,TimeUnit.SECONDS))found.add(code(model.getLanguage()));
        return found;
    }
    static TranslateRemoteModel model(String tag){
        String language=local().get(tag);
        if(language==null||tag.equals("en"))throw new IllegalArgumentException("Для этого языка нет отдельного пакета");
        return new TranslateRemoteModel.Builder(language).build();
    }
    static final class Failure extends Exception{
        Failure(String hint){super(hint);}
    }
    static String confident(String text,String lang){
        if(text.codePoints().filter(Character::isLetter).limit(4).count()<4||lang==null||lang.equals("und"))return "";
        return code(lang);
    }
    static String detect(String sample)throws Exception{
        try(LanguageIdentifier id=LanguageIdentification.getClient(
                new LanguageIdentificationOptions.Builder().setConfidenceThreshold(.70f).build())){
            return confident(sample,Tasks.await(id.identifyLanguage(sample),20,TimeUnit.SECONDS));
        }
    }
    static boolean validRows(List<String> rows){
        if(rows==null||rows.isEmpty()||rows.size()>100)return false;
        int n=0;
        for(String s:rows){
            if(s==null||s.trim().isEmpty()||s.length()>3500)return false;
            if((n+=s.length())>16000)return false;
        }
        return true;
    }
    static String pick(String requested,boolean allTerms,boolean ready,List<String> candidates){
        if(allTerms)return TERMS;
        if(LOCAL.equals(requested))return ready?LOCAL:"";
        if(!AUTO.equals(requested))return candidates.contains(requested)?requested:"";
        if(ready)return LOCAL;
        return candidates.isEmpty()?"":candidates.get(0);
    }
    static final class Plan {
        final String from,to,engine,revision,destination,user;
        final ArrayList<String> rows,send;
        final Glossary glossary;
        final String pairMode;
        final Bilingual495.Usage usage=new Bilingual495.Usage();
        int missing,spans;
        final int corrected;
        boolean literal;
        Plan(Context c,String f,String t,String id,List<String> raw,Glossary dict) throws Failure{
            from=f;to=t;engine=id;glossary=dict;user=ru.atlas.one.LocalUsers.session(c);
            pairMode=Neural48.ID.equals(id)&&Bilingual495.index(f,t)>=0?
                    prefs(c).getString(Bilingual495.KEY,Bilingual495.AUTO):null;
            rows=new ArrayList<>(raw);send=new ArrayList<>();
            int fixed=0;
            for(String s:rows){
                if(dict.exact(s)==null)send.add(dict.mask(s));
                else if(!dict.entries.containsKey(s.trim()))fixed++;
            }
            corrected=fixed;
            if(!dict.owner.equals(user))throw new Failure("Сменился пользователь. Повторите перевод.");
            if(remote()){
                revision=Cloud46.revision(c,id);destination=Cloud46.destination(c,id);
                if(destination.isEmpty()||!revision.equals(Cloud46.revision(c,id)))throw new Failure("Проверьте настройки сервиса");
            }else{revision="";destination="";}
        }
        void checkUser(Context c)throws Failure{
            if(!user.equals(ru.atlas.one.LocalUsers.active(c))||!user.equals(ru.atlas.one.LocalUsers.session(c)))
                throw new Failure("Сменился пользователь. Повторите перевод.");
        }
        boolean remote(){return !Neural48.ID.equals(engine)&&!LOCAL.equals(engine)&&!TERMS.equals(engine)&&!Offline47.ID.equals(engine);}
        String description(){
            if(corrected==rows.size())return "Мои исправления · офлайн";
            if(corrected>0&&TERMS.equals(engine))return "Мой глоссарий + исправления · офлайн";
            return baseDescription()+(corrected>0?" · мои исправления ("+corrected+")":"");
        }
        private String baseDescription(){
            if(pairMode!=null)return usage.name(pairMode);
            if(Neural48.ID.equals(engine))return Neural48.label(from,to);
            if(!Offline47.ID.equals(engine))return LOCAL.equals(engine)?"Google ML Kit · на устройстве":title(engine);
            if(!literal)return "Офлайн · готовые фразы и слова";
            return "Офлайн · дословно, без согласования"+(missing==0?"":" · пропущено "+missing);
        }
    }
    static Plan plan(Context c,List<String> rows,String source,String target,String preference)throws Exception{
        return plan(c,rows,source,target,preference,true);
    }
    static Plan plan(Context c,List<String> rows,String source,String target,String preference,boolean useCorrections)throws Exception{
        if(!validRows(rows))throw new Failure("До 100 фрагментов, 3 500 знаков в строке и 16 000 всего");
        String from=source;
        if(AUTO.equals(source)){
            from=detect(String.join(" ",rows));
            if(from.isEmpty())throw new Failure("Язык не определён уверенно. Выберите исходный язык вручную.");
        }
        if(from.equals(target))throw new Failure("Выберите другой язык перевода");
        Glossary dict=new Glossary(c,from,target,useCorrections&&AUTO.equals(preference));
        boolean covered=true;for(String row:rows)if(dict.exact(row)==null){covered=false;break;}
        if(covered)return new Plan(c,from,target,TERMS,rows,dict);
        boolean possible=local().keySet().containsAll(Arrays.asList(from,target));
        boolean bundled=Offline47.available(c,from,target);
        if(Neural48.ID.equals(preference)||AUTO.equals(preference)){
            if(AUTO.equals(preference)&&bundled&&Neural48.manual(c,from,target))
                return new Plan(c,from,target,Offline47.ID,rows,dict);
            boolean available=Neural48.available(c,from,target);
            boolean opus=Neural48.opus(c,from,target);
            if(AUTO.equals(preference)&&bundled&&(available||opus)
                    &&rows.stream().allMatch(row->dict.exact(row)!=null||
                            (opus?row.length()<=128:Offline47.shortTerm(row)))){
                // Check only untranslated rows, after protecting the user's terms.
                Plan candidate=new Plan(c,from,target,Offline47.ID,rows,dict);
                try{
                    Offline47.Pair pair=Offline47.load(c,from,target);
                    if(candidate.send.stream().allMatch(s->pair.preferred(s,opus)))return candidate;
                }catch(Failure noSharedTable){
                    // A pair of dictionaries can have no shared entries. Try the offline model.
                }
            }
            if(available)return new Plan(c,from,target,Neural48.ID,rows,dict);
            if(Neural48.ID.equals(preference))throw new Failure(Neural48.unavailable(c,from,target));
        }
        if(Offline47.ID.equals(preference)){
            if(!bundled)throw new Failure("Для этой пары нет встроенного словаря.");
            return new Plan(c,from,target,Offline47.ID,rows,dict);
        }
        boolean ready=false;
        if(possible&&(AUTO.equals(preference)||LOCAL.equals(preference))){
            try{ready=installed().containsAll(Arrays.asList(from,target));}
            catch(ExecutionException|TimeoutException|RuntimeException|LinkageError e){
                if(!bundled)throw new Failure("Не удалось проверить локальные пакеты.");
                return new Plan(c,from,target,Offline47.ID,rows,dict);
            }
        }
        List<String> candidates=new ArrayList<>();
        if(!ready&&!LOCAL.equals(preference))for(String id:Cloud46.providers(c)){
            if(Cloud46.supports(c,id,from,target))candidates.add(id);
        }
        if(bundled&&!ready&&(AUTO.equals(preference)||LOCAL.equals(preference))){
            if(candidates.isEmpty())return new Plan(c,from,target,Offline47.ID,rows,dict);
            Offline47.Pair pair=Offline47.load(c,from,target);
            if(rows.stream().allMatch(r->dict.exact(r)!=null||pair.contains(r)))
                return new Plan(c,from,target,Offline47.ID,rows,dict);
        }
        String chosen=pick(preference,covered,ready,candidates);
        if(chosen.isEmpty()){
            if(possible&&(AUTO.equals(preference)||LOCAL.equals(preference)))
                throw new Failure("Скачайте пакеты для "+from+" → "+target+" в разделе «Языки офлайн»");
            throw new Failure("Нет доступного движка для "+from+" → "+target+". Проверьте выбор и каталог сервисов.");
        }
        return new Plan(c,from,target,chosen,rows,dict);
    }
    static ArrayList<String> run(Context c,Plan plan,boolean approved,Consumer<Integer> progress)throws Exception{
        plan.checkUser(c);
        if(plan.remote()&&!approved)throw new Failure("Требуется подтверждение передачи");
        Translator device=null;
        Offline47.Pair pair=Offline47.ID.equals(plan.engine)?Offline47.load(c,plan.from,plan.to):null;
        plan.spans=plan.missing=0;plan.literal=false;
        try{
            if(LOCAL.equals(plan.engine)){
                Map<String,String> map=local();
                device=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(map.get(plan.from))
                        .setTargetLanguage(map.get(plan.to)).build());
            }
            ArrayList<String> out=new ArrayList<>();
            int pos=0;
            for(String raw:plan.rows){
                plan.checkUser(c);
                if(Thread.currentThread().isInterrupted())throw new InterruptedException();
                String result=plan.glossary.exact(raw);
                if(result==null){
                    String input=plan.send.get(pos++);
                    if(pair!=null){
                        Offline47.Result offline=pair.translate(input);
                        plan.literal|=!offline.exact;
                        // Masking a real term counts as a match. Literal ATX46 text does not.
                        plan.spans+=offline.matches+(input.equals(raw)?0:1);
                        plan.missing+=offline.unknown;
                        result=offline.text;
                    }
                    else if(Neural48.ID.equals(plan.engine))result=Neural48.translate(c,plan.from,plan.to,input,plan.pairMode,plan.usage);
                    else if(device!=null)result=Tasks.await(device.translate(input),60,TimeUnit.SECONDS);
                    else if(plan.remote()){
                        try{result=Cloud46.translate(c,plan.engine,plan.from,plan.to,input,plan.revision);}
                        catch(IOException controlled){throw new Failure(title(plan.engine)+" · "+controlled.getMessage());}
                    }
                    else throw new Failure("Записи больше нет");
                    if(result==null||result.trim().isEmpty())throw new Failure("Сервис вернул пустой результат");
                    result=plan.glossary.restore(input,result);
                }
                if(result.length()>14000)throw new Failure("Слишком длинный ответ");
                plan.checkUser(c);
                out.add(result);progress.accept(out.size());
            }
            if(pair!=null&&plan.spans==0&&plan.send.size()==plan.rows.size())
                throw new Failure("Совпадений нет. Откройте «Языки офлайн» и выберите пример для этой пары.");
            return out;
        }finally{if(device!=null)device.close();}
    }
    static SharedPreferences prefs(Context c){return ru.atlas.one.LocalUsers.prefs(c,"translate46");}
    static final class Glossary {
        private static final Pattern MARKER=Pattern.compile("ATX46(?:[0-9]+ZX)?");
        final LinkedHashMap<String,String> entries=new LinkedHashMap<>();
        final String key,owner;
        private final Map<String,String> corrections;
        Glossary(Context c,String from,String to){this(c,from,to,false);}
        Glossary(Context c,String from,String to,boolean includeCorrections){
            owner=ru.atlas.one.LocalUsers.session(c);
            corrections=includeCorrections?Corrections496.forPair(c,from,to):Collections.emptyMap();
            key="terms."+from+"."+to;
            try{
                JSONArray rows=new JSONArray(prefs(c).getString(key,"[]"));
                for(int i=0;i<rows.length();i++){
                    JSONArray row=rows.getJSONArray(i);
                    if(!row.getString(0).isEmpty())entries.put(row.getString(0),row.getString(1));
                }
            }catch(JSONException ignored){}
        }
        void store(Context c){
            JSONArray rows=new JSONArray();
            for(Map.Entry<String,String> e:entries.entrySet())rows.put(new JSONArray().put(e.getKey()).put(e.getValue()));
            prefs(c).edit().putString(key,rows.toString()).apply();
        }
        String exact(String raw){
            String term=entries.get(raw.trim());
            return term!=null?term:corrections.get(raw);
        }
        private List<String> terms(){
            List<String> list=new ArrayList<>(entries.keySet());
            list.sort((a,b)->Integer.compare(b.length(),a.length()));return list;
        }
        String mask(String raw)throws Failure{
            if(entries.isEmpty())return raw;
            if(raw.contains("ATX46"))throw new Failure("Текст содержит зарезервированную метку ATX46");
            StringBuilder exp=new StringBuilder();
            List<String> terms=terms();
            for(String s:terms){if(exp.length()>0)exp.append('|');exp.append(Pattern.quote(s));}
            String word="\\p{L}\\p{M}\\p{N}\\p{Pc}\u200C\u200D";
            String join="'’‐‑-";
            // Consume and restore the left separator. A lookbehind can miss a surrogate
            // pair before a hyphen. An apostrophe joins letters but may also quote a term.
            String before="(^|[^"+word+join+"]|(?:^|[^"+word+"])["+join+"])";
            String after="(?!["+join+"]?["+word+"])";
            Matcher m=Pattern.compile(before+"("+exp+")"+after).matcher(raw);
            StringBuffer b=new StringBuffer();
            Matcher links=Offline47.LINK.matcher(raw);
            boolean linked=links.find();
            while(m.find()){
                while(linked&&links.end()<=m.start(2))linked=links.find();
                if(linked&&links.start()<m.end())continue;
                m.appendReplacement(b,Matcher.quoteReplacement(m.group(1))+"ATX46"+terms.indexOf(m.group(2))+"ZX");
            }
            m.appendTail(b);
            if(b.length()>9000)throw new Failure("Сократите фрагмент для глоссария");
            return b.toString();
        }
        String restore(String input,String result)throws Failure{
            if(!input.contains("ATX46")&&!result.contains("ATX46"))return result;
            if(!markers(input).equals(markers(result)))
                throw new Failure("Движок изменил метку глоссария. Разделите фразу или измените правило.");
            int i=0;
            for(String term:terms()){
                String mark="ATX46"+i+++"ZX";
                result=result.replace(mark,entries.get(term));
            }
            return result;
        }
        private static Map<String,Integer> markers(String text){
            Map<String,Integer> counts=new HashMap<>();
            Matcher m=MARKER.matcher(text);
            while(m.find())counts.merge(m.group(),1,Integer::sum);
            return counts;
        }
    }
}
