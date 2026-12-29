package ru.tools;

import java.io.*;
import java.util.*;
import okhttp3.*;
import org.json.*;
import static ru.tools.AiNet.require;
import static ru.tools.AiMemory.*;

final class StudioGit {
    private final OkHttpClient http;
    private final HttpUrl repo;
    final String branch,workflow;
    StudioGit(OkHttpClient client,String slug,String ref,String file)throws Exception{
        require(slug.matches("[a-zA-Z0-9-]{1,39}/[a-zA-Z0-9_][a-zA-Z0-9._-]{0,99}")&&!slug.contains(".."),"Репозиторий в формате владелец/проект");
        require(ref.matches("[a-zA-Z0-9_][a-zA-Z0-9_./-]{0,119}")&&!ref.contains("..")&&!ref.contains("//")&&!ref.endsWith("/"),"Проверьте ветку");
        require(file.matches("[a-zA-Z0-9_-][a-zA-Z0-9_.-]{0,94}\\.ya?ml"),"Нужно имя файла workflow с расширением .yml или .yaml");
        repo=AiNet.url("https://api.github.com/repos/"+slug);branch=ref;workflow=file;
        http=client.newBuilder().followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build();
    }
    HttpUrl actions(){
        return repo.newBuilder().addPathSegments("actions/workflows").addPathSegment(workflow).build();
    }
    String send(HttpUrl url,String key,boolean dispatch)throws Exception{
        Request.Builder req=new Request.Builder().url(url).header("User-Agent","AtlasOne/0.49.1").header("Accept","application/vnd.github+json");
        if(!key.isEmpty())req.header("Authorization","Bearer "+key);
        if(dispatch){
            require(!key.isEmpty(),"Укажите разовый токен GitHub");
            req.post(RequestBody.create(MediaType.parse("application/json"),new JSONObject().put("ref",branch).toString()));
        }
        try(Response res=http.newCall(req.build()).execute()){
            require(res.isSuccessful(),"GitHub · HTTP "+res.code()+" · проверьте права, ветку и имя workflow");
            return AiNet.body(res);
        }
    }
    String dispatch(String token)throws Exception{
        send(actions().newBuilder().addPathSegment("dispatches").build(),token,true);
        return "GitHub принял запрос. Обновите список запусков для проверки результата. Сборка использует файлы ветки "+branch+".";
    }
    String runs(String key)throws Exception{
        String response=send(actions().newBuilder().addPathSegment("runs").addQueryParameter("branch",branch).addQueryParameter("per_page","5").build(),key,false);
        JSONArray runs=new JSONObject(response).getJSONArray("workflow_runs");
        if(runs.length()==0)return "Запусков для этой ветки пока нет";
        StringBuilder s=new StringBuilder();
        for(int i=0;i<runs.length();i++){
            JSONObject r=runs.getJSONObject(i);
            s.append('#').append(r.getLong("run_number")).append(" · ").append(r.optString("created_at")).append('\n')
             .append(r.isNull("conclusion")?r.optString("status"):r.optString("conclusion")).append(" · ").append(clip(r.optString("head_sha"),10))
             .append('\n').append("https://github.com/").append(repo.encodedPath().substring(7)).append("/actions/runs/").append(r.getLong("id")).append("\n\n");
        }
        return s.toString();
    }
    String readFile(String path,String token)throws Exception{
        StudioProject.validatePath(path);
        require(AiDeveloper.SOURCE.matcher(path).matches(),"Нужен текстовый исходник");
        HttpUrl.Builder address=repo.newBuilder().addPathSegment("contents");
        for(String part:path.split("/"))address.addPathSegment(part);
        JSONObject obj=new JSONObject(send(address.addQueryParameter("ref",branch).build(),token,false));
        require("file".equals(obj.optString("type"))&&"base64".equals(obj.optString("encoding")),"Нужен отдельный текстовый файл");
        byte[] data=Base64.getDecoder().decode(obj.getString("content").replace("\n","").replace("\r",""));
        require(data.length<=AiDeveloper.MAX_FILE,"Файл больше 512 КиБ");
        return AiDeveloper.utf8(data);
    }
}
