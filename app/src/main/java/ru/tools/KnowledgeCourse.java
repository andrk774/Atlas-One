package ru.tools;

import org.json.*;
import static ru.tools.AiNet.require;

final class KnowledgeCourse {
    final String title;
    final JSONArray lessons;
    KnowledgeCourse(String json)throws Exception{
        require(json.length()<=KnowledgeStore.MAX_TEXT,"Курс слишком велик");
        JSONObject obj=new JSONObject(json);
        title=field(obj,"title",180);lessons=obj.getJSONArray("lessons");
        require(lessons.length()>0&&lessons.length()<=100,"Допустимо от 1 до 100 уроков");
        for(int i=0;i<lessons.length();i++){
            JSONObject item=lessons.getJSONObject(i);
            field(item,"title",160);field(item,"text",10000);field(item,"question",600);
            JSONArray options=item.getJSONArray("options");
            require(options.length()>=2&&options.length()<=6&&item.get("correct") instanceof Integer&&
                item.getInt("correct")>=0&&item.getInt("correct")<options.length(),"Проверьте варианты ответа в уроке "+(i+1));
            for(int j=0;j<options.length();j++)require(options.get(j) instanceof String&&
                !options.getString(j).trim().isEmpty()&&options.getString(j).length()<=300,"Проверьте ответ");
        }
    }
    static String field(JSONObject obj,String name,int max)throws Exception{
        require(obj.get(name) instanceof String&&!obj.getString(name).trim().isEmpty()&&obj.getString(name).length()<=max,"Некорректное поле "+name);
        return obj.getString(name);
    }
}
