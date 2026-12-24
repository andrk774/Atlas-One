package ru.kadr;

import android.util.Base64;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import static ru.kadr.Folio.*;

/** The bearer token is sent only to the API, never to the temporary result URL. */
final class RunwayDesk {
    static final String[] LABELS={"Текст → изображение","Фото → изображение","Текст → видео","Фото → видео","Видео → видео"};
    static final String[] PATHS={"text_to_image","text_to_image","text_to_video","image_to_video","video_to_video"};
    static final String[] MODELS={"gen4_image","gen4_image","gen4.5","gen4.5","aleph2"};
    static final String HOST="https://api.dev.runwayml.com/v1/";
    static boolean needsFile(int mode){return mode==1||mode==3||mode==4;}
    static JSONObject body(int mode,String prompt,String data,boolean portrait)throws Exception{
        if(prompt.trim().isEmpty()||prompt.length()>950)throw new IOException("Введите описание до 950 знаков");
        if(needsFile(mode)&&data==null)throw new IOException("Сначала выберите файл");
        JSONObject json=obj("promptText",prompt.trim(),"model",MODELS[mode]);
        if(mode<2){
            json.put("ratio",portrait?"1080:1920":"1920:1080");
            if(mode==1){
                json.put("promptText","@source "+prompt.trim());
                json.put("referenceImages",new JSONArray().put(obj("uri",data,"tag","source")));
            }
        }else if(mode<4){
            json.put("ratio",portrait?"720:1280":"1280:720");json.put("duration",5);
            if(mode==3)json.put("promptImage",data);
        }else json.put("videoUri",data);
        return json;
    }
    static String uri(File file,int mode)throws IOException{
        if(file==null||!file.isFile()||file.length()>3600000)throw new IOException("Загрузите файл до 3,6 МБ");
        try(InputStream in=new FileInputStream(file);ByteArrayOutputStream data=new ByteArrayOutputStream()){
            Base.copy(in,data,3600000);
            return "data:"+(mode==4?"video/mp4":"image/jpeg")+";base64,"+Base64.encodeToString(data.toByteArray(),Base64.NO_WRAP);
        }
    }
    static URL secure(String path)throws IOException{
        URL u=new URL(path);
        if(!"https".equals(u.getProtocol())||u.getUserInfo()!=null||u.getHost().isEmpty()||u.getPort()!=-1&&u.getPort()!=443)
            throw new IOException("Неподходящий адрес результата");
        return u;
    }
    static HttpsURLConnection open(String address)throws IOException{
        HttpsURLConnection con=(HttpsURLConnection)secure(address).openConnection();
        con.setUseCaches(false);con.setInstanceFollowRedirects(false);
        con.setConnectTimeout(15000);con.setReadTimeout(60000);
        return con;
    }
    static JSONObject call(String path,String key,JSONObject request)throws Exception{
        if(!key.matches("[!-~]{8,512}"))throw new IOException("Проверьте API-ключ Runway");
        HttpsURLConnection con=open(HOST+path);
        try{
            con.setRequestProperty("Authorization","Bearer "+key);con.setRequestProperty("X-Runway-Version","2024-11-06");
            if(request!=null){
                byte[] payload=request.toString().getBytes(StandardCharsets.UTF_8);
                con.setDoOutput(true);con.setRequestMethod("POST");con.setFixedLengthStreamingMode(payload.length);
                con.setRequestProperty("Content-Type","application/json");
                try(OutputStream out=con.getOutputStream()){out.write(payload);}
            }
            int code=con.getResponseCode();
            if(code<200||code>299)throw new IOException("Runway • HTTP "+code+(code==401?" • проверьте ключ":code==429?" • повторите позже":code==402?" • проверьте баланс":""));
            try(InputStream in=con.getInputStream();ByteArrayOutputStream data=new ByteArrayOutputStream()){
                Base.copy(in,data,1024*1024);return new JSONObject(data.toString("UTF-8"));
            }
        }finally{con.disconnect();}
    }
    static String id(String value)throws IOException{
        if(!value.matches("[a-zA-Z0-9_-]{1,128}"))throw new IOException("Не удалось проверить идентификатор задания");
        return value;
    }
    static String start(int mode,String prompt,boolean portrait,File input,String key)throws Exception{
        JSONObject data=body(mode,prompt,needsFile(mode)?uri(input,mode):null,portrait);
        return id(call(PATHS[mode],key,data).getString("id"));
    }
    static Folio receive(int mode,String task,String key,File root)throws Exception{
        JSONObject data=call("tasks/"+id(task),key,null);
        String status=data.optString("status");
        if("FAILED".equals(status)||"CANCELLED".equals(status))throw new IOException("Задание остановлено сервисом. Уберите его из списка.");
        if(!"SUCCEEDED".equals(status))return null;
        String address=data.getJSONArray("output").getString(0);
        Folio result=create(root,mode<2?PHOTO:MOVIE,"Runway · "+task.substring(0,Math.min(8,task.length())));
        boolean done=false;
        try{
            File target=mode<2?new File(result.dir,"incoming"):result.asset("mp4");
            HttpsURLConnection con=open(address);
            try{
                if(con.getResponseCode()!=200)throw new IOException("Результат недоступен или ссылка устарела");
                try(InputStream in=con.getInputStream();OutputStream out=new FileOutputStream(target)){
                    Base.copy(in,out,Math.min(mode<2?32L<<20:256L<<20,root.getUsableSpace()-(24L<<20)));
                }
            }finally{con.disconnect();}
            if(mode<2){CanvasLab.importPhoto(result,target,true);target.delete();}
            else Montage.add(result,target,0);
            result.save("Результат Runway");done=true;return result;
        }finally{if(!done)erase(result.dir);}
    }
}
