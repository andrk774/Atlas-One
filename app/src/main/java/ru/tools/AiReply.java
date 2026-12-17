package ru.tools;
import org.json.*;
import java.io.IOException;

public final class AiReply {
    private AiReply(){}
    private static String valid(Object text)throws IOException{
        if(!(text instanceof String)||((String)text).trim().isEmpty())
            throw new IOException("В ответе нет текста");
        return (String)text;
    }
    private static void complete(String reason,String normal)throws IOException{
        if(!reason.isEmpty()&&!normal.equals(reason))
            throw new IOException("Ответ не завершён, проверьте запрос и лимит ответа");
    }
    public static String chat(JSONObject result)throws IOException,JSONException{
        JSONObject item=result.getJSONArray("choices").getJSONObject(0);
        complete(item.optString("finish_reason"),"stop");
        JSONObject message=item.getJSONObject("message");
        if(!message.isNull("refusal")&&!message.optString("refusal").isEmpty())
            throw new IOException("Модель отказалась выполнить запрос");
        return valid(message.opt("content"));
    }
    public static String blocks(JSONObject result,boolean gemini)throws IOException,JSONException{
        JSONObject candidate=gemini?result.getJSONArray("candidates").getJSONObject(0):result;
        complete(candidate.optString(gemini?"finishReason":"stop_reason"),gemini?"STOP":"end_turn");
        JSONArray parts=gemini?candidate.getJSONObject("content").getJSONArray("parts"):candidate.getJSONArray("content");
        StringBuilder out=new StringBuilder();
        for(int i=0;i<parts.length();i++){
            JSONObject part=parts.getJSONObject(i);
            if(gemini?part.optBoolean("thought"):!"text".equals(part.optString("type","text")))continue;
            Object text=part.opt("text");
            if(text instanceof String)out.append((String)text);
        }
        return valid(out.toString());
    }
}
