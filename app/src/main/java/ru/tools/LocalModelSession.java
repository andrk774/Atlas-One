package ru.tools;

import okhttp3.*;
import org.json.*;
import java.util.Locale;
import static ru.tools.AiNet.require;

/** Owns this screen's call only; the external llama-server owns its model/process. */
final class LocalModelSession {
    private Call active;
    synchronized void cancel(){if(active!=null){active.cancel();active=null;}}
    synchronized Call begin(OkHttpClient client,Request request){cancel();active=client.newCall(request);return active;}
    synchronized void finish(Call call){if(active==call)active=null;}
    static String base(String port)throws Exception{
        require(port.matches("[0-9]{1,5}")&&Integer.parseInt(port)>=1024&&Integer.parseInt(port)<=65535,"Порт от 1024 до 65535");
        return "http://127.0.0.1:"+port;
    }
    String health(String port)throws Exception{
        Call call=begin(KnowledgeNet.LOCAL,new Request.Builder().url(base(port)+"/health").get().build());
        try(Response response=call.execute()){
            if(response.code()==503)return "Модель загружается. Повторите проверку позже.";
            require(response.isSuccessful(),"llama-server вернул HTTP "+response.code());
            return "llama-server готов. Моделью и её выгрузкой управляет внешний процесс. Backend и объём контекста здесь не подтверждены.";
        }finally{finish(call);}
    }
    String answer(String port,String prompt)throws Exception{
        JSONObject body=new JSONObject().put("model","local").put("stream",false).put("max_tokens",512)
            .put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",prompt)));
        Call call=begin(KnowledgeNet.LOCAL,new Request.Builder().url(base(port)+"/v1/chat/completions")
            .post(RequestBody.create(MediaType.parse("application/json"),body.toString())).build());
        long start=System.nanoTime();
        try(Response response=call.execute()){
            require(response.isSuccessful(),"Локальная модель вернула HTTP "+response.code());
            JSONObject data=new JSONObject(AiNet.body(response));
            return AiMemory.clip(AiReply.chat(data),10000)+"\n\n"+metrics(data,(System.nanoTime()-start)/1000000L);
        }finally{finish(call);}
    }
    String streamedAnswer(String port,String prompt)throws Exception {
        JSONObject body=new JSONObject().put("model","local").put("stream",true).put("max_tokens",512)
            .put("stream_options",new JSONObject().put("include_usage",true))
            .put("messages",new JSONArray().put(new JSONObject().put("role","user").put("content",prompt)));
        Call call=begin(KnowledgeNet.LOCAL,new Request.Builder().url(base(port)+"/v1/chat/completions")
            .post(RequestBody.create(MediaType.parse("application/json"),body.toString())).build());
        long start=System.nanoTime(),first=-1;StringBuilder text=new StringBuilder();JSONObject reported=new JSONObject();
        try(Response response=call.execute()) {
            require(response.isSuccessful()&&response.body()!=null,"llama-server HTTP "+response.code());
            okio.BufferedSource source=response.body().source();int bytes=0;
            while(!source.exhausted()) {
                String line=source.readUtf8LineStrict(65536);bytes+=line.length();
                require(bytes<=1048576,"Ответ превышает ограничение");
                if(!line.startsWith("data:"))continue;
                String raw=line.substring(5).trim();if(raw.equals("[DONE]"))break;if(raw.isEmpty())continue;
                JSONObject chunk=new JSONObject(raw);String content=delta(chunk);
                if(!content.isEmpty()){if(first<0)first=(System.nanoTime()-start)/1000000L;text.append(content);}
                for(String key:new String[]{"usage","timings"})if(chunk.has(key))reported.put(key,chunk.get(key));
            }
            return AiMemory.clip(text.toString(),10000)+"\n\n"+metrics(reported,(System.nanoTime()-start)/1000000L).replace("ответ получен целиком", "native-метрики не переданы сервером")
                +"\nПервый фрагмент текста (stream): "+(first<0?"не получен":first+" мс")
                +"\nBackend / контекст / память внешнего процесса: неизвестны.";
        } finally {finish(call);}
    }
    static String delta(JSONObject chunk) {
        JSONArray choices=chunk.optJSONArray("choices");
        JSONObject first=choices==null||choices.length()==0?null:choices.optJSONObject(0);
        JSONObject delta=first==null?null:first.optJSONObject("delta");
        return delta==null||delta.isNull("content")?"":delta.optString("content","");
    }
    static String metrics(JSONObject data,long elapsed){
        JSONObject usage=data.optJSONObject("usage"),timings=data.optJSONObject("timings");
        double rate=timings==null?Double.NaN:timings.optDouble("predicted_per_second",Double.NaN);
        return "Весь запрос: "+elapsed+" мс · входных токенов: "+tokens(usage,"prompt_tokens")+
            " · выходных токенов: "+tokens(usage,"completion_tokens")+
            "\nСкорость backend: "+(Double.isFinite(rate)&&rate>=0?String.format(Locale.ROOT,"%.1f ток/с",rate):"не сообщена")+
            "\nTTFT, холодный старт и память не измерены: ответ получен целиком. Скорость не оценивает качество.";
    }
    private static String tokens(JSONObject usage,String key){int n=usage==null?-1:usage.optInt(key,-1);return n>=0?Integer.toString(n):"неизвестно";}
}
