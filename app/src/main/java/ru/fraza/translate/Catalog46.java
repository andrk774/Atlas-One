package ru.fraza.translate;

import org.json.*;
import java.util.*;
import java.util.regex.Pattern;

/** The built-in inventory is a starting point. A successful provider response
 * replaces its whole inventory, including directional and pair restrictions. */
final class Catalog46 {
    // Google NMT, https://docs.cloud.google.com/translate/docs/languages
    static final String GOOGLE="ab ace ach af sq alz am ar hy as awa ay az ban bm ba eu btx bts bbc be bem bn bew bho bik bs br bg bua yue ca ceb ny zh-CN zh-TW cv co crh hr cs da din dv doi dov nl dz en eo et ee fj fil fi fr fr-FR fr-CA fy ff gaa gl lg ka de el gn gu ht cnh ha haw he hil hi hmn hu hrx is ig ilo id ga it ja jv kn pam kk km cgg rw ktu gom ko kri ku ckb ky lo ltg la lv lij li ln lt lmo luo lb mk mai mak mg ms ms-Arab ml mt mi mr chm mni-Mtei min lus mn my nr new ne nso no nus oc or om pag pap ps fa pl pt pt-PT pt-BR pa pa-Arab qu rom ro rn ru sm sg sa gd sr st crs shn sn scn szl sd si sk sl so es su sw ss sv tg ta tt te tet th ti ts tn tr tk ak uk ur ug uz vi cy xh yi yo yua zu";
    // https://api.cognitive.microsofttranslator.com/languages?api-version=3.0&scope=translation
    static final String MICROSOFT="af am ar as awa az ba be bg bho bn bo brx bs ca ce ceb cs cv cy da de doi dsb dv dz el en es es-MX et eu fa fi fil fj fo fr fr-CA ga gl gom gu ha haw he hi hne hr hsb ht hu hy id ig ikt is it iu iu-Latn ja jv ka kha kk km kmr kn ko ks ku ky la lb ln lo lt lug luo lus lv lzh mag mai mg mi mk ml mn-Cyrl mn-Mong mni mr ms mt mww my nb ne nl nso nya oc or otq pa pl prs ps pt pt-PT ro ru run rw sa sat sd si sk sl sm sn so sq sr-Cyrl sr-Latn st su sv sw ta te tet tg th ti tk tlh-Latn tlh-Piqd tn to tr tt ty ug uk ur uz vi xh yo yua yue zh-Hans zh-Hant zu";
    // Conservative defaults until the user refreshes the catalog with their credentials.
    static final String YANDEX="af am ar az ba be bg bn bs ca ceb cs cy da de el en eo es et eu fa fi fr ga gd gl gu he hi hr ht hu hy id is it ja jv ka kk km kn ko ky la lo lt lv mg mi mk ml mn mr ms mt my ne nl no pa pl pt ro ru sk sl sq sr su sv sw ta te th tl tr tt uk ur uz vi zh";
    static final String DEEPL="ar bg cs da de el en es et fi fr hu id it ja ko lt lv nb nl pl pt ro ru sk sl sv tr uk zh";
    static final Pattern TAG=Pattern.compile("(?i)[a-z]{2,3}(?:-[a-z0-9]{2,8}){0,4}");
    private final Map<String,String> sources=new LinkedHashMap<>();
    private final Map<String,String> targets=new LinkedHashMap<>();
    private final Map<String,Set<String>> bySource=new HashMap<>();

    static String canonical(String raw){
        if(raw==null||raw.length()>36)return "";
        String code=raw.trim().replace('_','-');
        if(!TAG.matcher(code).matches()||code.equalsIgnoreCase("und")||code.equalsIgnoreCase("mul"))return "";
        String[] parts=code.toLowerCase(Locale.ROOT).split("-");
        switch(parts[0]){
            case "iw": parts[0]="he"; break;
            case "ji": parts[0]="yi"; break;
            case "in": parts[0]="id"; break;
            case "jw": parts[0]="jv"; break;
        }
        for(int i=1;i<parts.length;i++){
            String part=parts[i];
            if(part.length()==2)parts[i]=part.toUpperCase(Locale.ROOT);
            if(part.length()==4)parts[i]=Character.toUpperCase(part.charAt(0))+part.substring(1);
        }
        return String.join("-",parts);
    }
    static String requireCode(String raw){
        String code=canonical(raw);
        if(code.isEmpty())throw new IllegalArgumentException("Некорректный код языка");
        return code;
    }
    private void add(String raw,boolean from,boolean to){
        String canonical=requireCode(raw);
        if(from)sources.put(canonical,raw);
        if(to)targets.put(canonical,raw);
    }
    private Catalog46 validate(){
        if(sources.isEmpty()||targets.isEmpty()||all().size()<2||all().size()>1024)
            throw new IllegalArgumentException("Нужны хотя бы два языка");
        if(!bySource.isEmpty()){
            for(Map.Entry<String,Set<String>> item:bySource.entrySet())
                for(String code:item.getValue())if(!item.getKey().equals(code))return this;
            throw new IllegalArgumentException("Сервис не вернул доступные направления перевода");
        }
        return this;
    }
    Set<String> all(){
        Set<String> codes=new LinkedHashSet<>(sources.keySet());codes.addAll(targets.keySet());
        return Collections.unmodifiableSet(codes);
    }
    boolean supports(String from,String to){
        String a=canonical(from),b=canonical(to);
        if(a.equals(b)||!sources.containsKey(a)||!targets.containsKey(b))return false;
        Set<String> subset=bySource.get(a);
        return subset==null||subset.contains(b);
    }
    String source(String code){return sources.get(canonical(code));}
    String target(String code){return targets.get(canonical(code));}

    static Catalog46 seed(String id,String userLanguages){
        String raw;
        switch(id){
            case "google":raw=GOOGLE;break;
            case "microsoft":raw=MICROSOFT;break;
            case "yandex":raw=YANDEX;break;
            case "deepl":raw=DEEPL;break;
            case "model":raw=userLanguages;break;
            default:return new Catalog46(); // LibreTranslate pairs must come from the server.
        }
        if(raw.length()>16384)throw new IllegalArgumentException("Слишком длинный список языков");
        Catalog46 c=new Catalog46();
        for(String s:raw.trim().split("[,;\\s]+"))c.add(requireCode(s),true,true);
        if(id.equals("deepl"))for(String s:new String[]{"en-US","en-GB","pt-PT","pt-BR","zh-Hans","zh-Hant"})
            c.add(s,false,true);
        return c.validate();
    }
    static Catalog46 parse(String id,String json)throws JSONException{
        Catalog46 c=new Catalog46();
        if(id.equals("microsoft")){
            JSONObject translations=new JSONObject(json).getJSONObject("translation");
            for(Iterator<String> keys=translations.keys();keys.hasNext();){
                String code=keys.next();
                if(!canonical(code).isEmpty())c.add(code,true,true);
            }
        }else{
            JSONArray list;
            switch(id){
                case "yandex":list=new JSONObject(json).getJSONArray("languages");break;
                case "google":list=new JSONObject(json).getJSONObject("data").getJSONArray("languages");break;
                case "deepl":case "libre":list=new JSONArray(json);break;
                default:throw new JSONException("Список языков задаётся вручную");
            }
            if(list.length()>1200)throw new JSONException("Список слишком большой");
            for(int n=0;n<list.length();n++){
                JSONObject row=list.getJSONObject(n);
                String raw=row.getString(id.equals("google")?"language":id.equals("deepl")?"lang":"code");
                if(canonical(raw).isEmpty())continue;
                if(id.equals("deepl")){
                    c.add(raw,row.getBoolean("usable_as_source"),row.getBoolean("usable_as_target"));
                }else if(id.equals("libre")){
                    c.add(raw,true,true);
                    // Older servers enumerate languages but omit targets. Do not infer
                    // arbitrary pairs for those servers unless the owner supplies them.
                    JSONArray options=row.getJSONArray("targets");
                    if(options.length()>1024)throw new JSONException("Список слишком большой");
                    Set<String> direction=new LinkedHashSet<>();
                    for(int index=0;index<options.length();index++){
                        String to=options.getString(index);
                        if(canonical(to).isEmpty())continue;
                        c.add(to,false,true);direction.add(canonical(to));
                    }
                    c.bySource.put(canonical(raw),direction);
                }else c.add(raw,true,true);
            }
        }
        return c.validate();
    }

    /** Store only language codes and their roles, never an untrusted response body. */
    String encode(String id)throws JSONException{
        JSONArray rows=new JSONArray();
        JSONObject ms=new JSONObject();
        for(String code:all()){
            String raw=sources.containsKey(code)?source(code):target(code);
            JSONObject row=new JSONObject();
            switch(id){
                case "google":row.put("language",raw);break;
                case "microsoft":ms.put(raw,true);continue;
                case "yandex":row.put("code",raw);break;
                case "deepl":row.put("lang",raw).put("usable_as_source",sources.containsKey(code))
                        .put("usable_as_target",targets.containsKey(code));break;
                case "libre":
                    if(!sources.containsKey(code))continue;
                    JSONArray allowed=new JSONArray();
                    for(String dest:bySource.get(code))allowed.put(target(dest));
                    row.put("code",raw).put("targets",allowed);break;
                default:throw new JSONException("Неизвестный сервис");
            }
            rows.put(row);
        }
        switch(id){
            case "google":return new JSONObject().put("data",new JSONObject().put("languages",rows)).toString();
            case "yandex":return new JSONObject().put("languages",rows).toString();
            case "microsoft":return new JSONObject().put("translation",ms).toString();
            default:return rows.toString();
        }
    }
}
