package ru.tools;

import java.util.*;
import org.json.*;
import org.jsoup.*;
import org.jsoup.nodes.*;
import org.jsoup.parser.Parser;
import okhttp3.HttpUrl;
import static ru.tools.AiMemory.clip;
import static ru.tools.AiNet.*;

final class AiAudit {
    final Map<String,String> checks=new LinkedHashMap<>();
    final LinkedHashSet<String> links=new LinkedHashSet<>();
    final StringBuilder changes=new StringBuilder();
    String title="",source="Вставленный HTML",network="Без сети · файлы сайта и ссылки не проверялись";
    void check(String name,boolean ok,String fix){checks.put(name,ok?"":fix);}
    static boolean schema(Object o,int depth)throws Exception{
        if(depth>8)return false;
        if(o instanceof JSONArray){
            JSONArray list=(JSONArray)o;
            for(int i=0;i<list.length();i++)if(schema(list.get(i),depth+1))return true;
        }
        if(!(o instanceof JSONObject))return false;
        JSONObject item=(JSONObject)o;
        return item.optString("@context").contains("schema.org")&&(item.has("@type")||item.optJSONArray("@graph")!=null);
    }
    static AiAudit inspect(String html,String base)throws Exception{
        require(!html.trim().isEmpty(),"Вставьте HTML или укажите адрес");
        AiAudit result=new AiAudit();
        Document d=Jsoup.parse(html,base);
        result.title=d.title();
        Element desc=d.selectFirst("meta[name=description]");
        result.check("Заголовок страницы",!d.title().isEmpty(),"Добавьте уникальный title");
        result.check("Описание",desc!=null&&!desc.attr("content").trim().isEmpty(),"Добавьте краткое описание");
        result.check("Канонический адрес",d.selectFirst("link[rel=canonical][href]")!=null,"Укажите основной URL");
        result.check("Основной заголовок",d.select("h1").size()==1,"Оставьте один заголовок H1");
        result.check("Мобильный экран",d.selectFirst("meta[name=viewport]")!=null,"Задайте ширину по устройству");
        result.check("Язык документа",!d.select("html").attr("lang").isEmpty(),"Укажите язык в html");
        int missing=d.select("img:not([alt])").size();
        result.check("Альтернативный текст",missing==0,"Изображений без alt · "+missing);
        int unlabeled=0;
        Set<String> labels=new HashSet<>();
        for(Element e:d.select("label[for]"))labels.add(e.attr("for"));
        for(Element e:d.select("input:not([type=hidden]),textarea,select")){
            if(e.closest("label")==null&&!labels.contains(e.id())&&e.attr("aria-label").isEmpty()&&!e.hasAttr("aria-labelledby"))unlabeled++;
        }
        result.check("Подписи полей",unlabeled==0,"Полей без явной подписи · "+unlabeled);
        boolean found=false;
        int malformed=0;
        for(Element e:d.select("script[type=application/ld+json]")){
            try{found|=schema(new JSONTokener(e.data()).nextValue(),0);}
            catch(JSONException|StackOverflowError error){malformed++;}
        }
        result.check("Schema.org в JSON-LD",found&&malformed==0,malformed>0?"Проверьте блоки JSON-LD · "+malformed:"Добавьте разметку для реального содержания");
        result.check("Автор или организация",d.selectFirst("[rel=author],meta[name=author],address,[itemprop=author]")!=null,"Укажите автора и контакты, если уместно");
        result.check("Дата материала",d.selectFirst("time[datetime],meta[property=article:published_time]")!=null,"Добавьте дату для актуальных публикаций");
        result.check("Вопросы и ответы",d.selectFirst("details, [itemtype*=FAQPage]")!=null||d.select("h2,h3").text().contains("?"),"Рассмотрите ответы на частые вопросы");
        result.check("Индексация",!d.select("meta[name=robots]").attr("content").toLowerCase(Locale.ROOT).contains("noindex"),"Уточните, нужен ли noindex");
        if(d.title().isEmpty()&&!d.select("h1").text().isEmpty())result.changes.append("<title>").append(new Element("span").text(clip(d.select("h1").text(),85)).html()).append("</title>\n");
        if((desc==null||desc.attr("content").isEmpty())&&!d.select("p").text().isEmpty()){
            Element meta=new Element("meta").attr("name","description").attr("content",clip(d.select("p").text(),155));
            result.changes.append(meta.outerHtml()).append('\n');
        }
        if(d.selectFirst("meta[name=viewport]")==null)result.changes.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n");
        if(!base.isEmpty()){
            result.source=base;HttpUrl page=url(base);
            for(Element e:d.select("a[href]")){
                if(e.attr("href").startsWith("#"))continue;
                HttpUrl next=page.resolve(e.absUrl("href"));
                if(next==null||!page.host().equals(next.host())||next.query()!=null)continue;
                try{result.links.add(url(next.toString()).toString());}catch(Problem ignored){}
                if(result.links.size()==5)break;
            }
        }
        return result;
    }
    static AiAudit online(String src,boolean checkLinks)throws Exception{
        Page main=load(src,"");
        AiAudit audit=inspect(main.text,main.url);
        String root=url(main.url).newBuilder().encodedPath("/").query(null).build().toString();
        StringBuilder b=new StringBuilder("HTML · "+main.ms+" мс с загрузкой ответа, без отрисовки и скриптов\n");
        for(String path:new String[]{"robots.txt","sitemap.xml"}){
            b.append(path).append(" · ");
            try{
                Page p=get(root+path,"",false,true);
                b.append("HTTP ").append(p.code);
                if(p.code==200){
                    if(path.startsWith("robots")){
                        String lower=p.text.toLowerCase(Locale.ROOT);
                        b.append(lower.contains("user-agent:")?" · правила найдены":" · проверьте формат");
                        if(lower.matches("(?s).*disallow:\\s*/[ \\t]*(\\r?\\n.*|$)"))b.append(" · есть запрет для /, проверьте группу");
                    }else{
                        Document map=Jsoup.parse(p.text,p.url,Parser.xmlParser());
                        b.append(map.selectFirst("urlset,sitemapindex")!=null?" · записей "+map.select("loc").size():" · проверьте формат XML");
                    }
                }
            }catch(Exception e){b.append("нет данных");}
            b.append('\n');
        }
        if(checkLinks){
            b.append("\nВнутренние ссылки · HEAD, до 5 адресов\n");
            if(audit.links.isEmpty())b.append("Нет подходящих ссылок\n");
            for(String link:audit.links){
                if(Thread.interrupted())throw new InterruptedException();
                try{
                    int status=get(link,"",true,true).code;
                    b.append(status).append(status==404||status==410?" · отсутствует":status>=400?" · проверить вручную":"");
                }catch(Exception e){b.append("нет данных");}
                b.append("  ").append(link).append('\n');
            }
        }else b.append("Ссылки пропущены по настройке");
        audit.network=b.toString();
        return audit;
    }
    String diff(AiAudit prev){
        StringBuilder s=new StringBuilder("Изменения относительно предыдущей проверки\n");
        int n=0;
        for(Map.Entry<String,String> entry:checks.entrySet()){
            String name=entry.getKey();
            if(!Objects.equals(entry.getValue(),prev.checks.get(name))){
                s.append(entry.getValue().isEmpty()?"+ Исправлено · ":"! Проверить · ").append(name).append('\n');n++;
            }
        }
        return s.append(n==0?"Без изменений\n":"").toString();
    }
    String report(AiAudit prev){
        StringBuilder b=new StringBuilder();
        int pass=0;
        for(String value:checks.values())if(value.isEmpty())pass++;
        b.append("Пройдено ").append(pass).append(" из ").append(checks.size()).append(" проверок разметки\n")
            .append(clip(title,160)).append("\n").append(source).append("\n\n");
        if(prev!=null&&prev.source.equals(source))b.append(diff(prev)).append('\n');
        for(Map.Entry<String,String> entry:checks.entrySet())b.append(entry.getValue().isEmpty()?"✓ ":"• ").append(entry.getKey())
            .append(entry.getValue().isEmpty()?"":" — "+entry.getValue()).append('\n');
        b.append("\n").append(network);
        if(changes.length()>0)b.append("\n\nЧерновик для head · проверьте и заполните до применения\n").append(changes);
        return b.append("\n\nПодсказки по структуре страницы. Видимость в ответах ИИ и соответствие WCAG требуют отдельной проверки.").toString();
    }
}
