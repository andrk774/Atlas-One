package ru.tools;

import java.net.HttpURLConnection;
import org.json.*;

final class PanelAi {
    static final String[] NAMES={"OpenRouter","OpenAI","immers.cloud","Gemini","Claude"};
    static final String[] BASES={"https://openrouter.ai/api/v1/chat/completions","https://api.openai.com/v1/chat/completions",
        "https://chat.immers.cloud/v1/endpoints/generate/chat/completions",
        "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions","https://api.anthropic.com/v1/messages"};
    static final String[] MODELS={"openai/gpt-4o-mini","gpt-4o-mini","qwen4-35b-a3b","gemini-2.5-flash","claude-sonnet-4-6"};
    static JSONObject request(int i,HttpURLConnection c,String token,String model,String prompt)throws Exception{
        c.setRequestProperty("Content-Type","application/json");
        if(i==4){c.setRequestProperty("x-api-key",token);c.setRequestProperty("anthropic-version","2023-06-01");}
        else c.setRequestProperty("Authorization","Bearer "+token);
        JSONObject req=new JSONObject().put("model",model).put("messages",new JSONArray().put(
            new JSONObject().put("role","user").put("content",prompt)));
        if(i==4)req.put("max_tokens",2048);
        return req;
    }
    static String reply(int i,JSONObject reply)throws Exception{
        return i==4?AiReply.blocks(reply,false):AiReply.chat(reply);
    }
}
