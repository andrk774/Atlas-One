package ru.atlas.one;

import java.util.*;
import org.json.*;

/** Normalized coordinates always refer to the complete, upright photograph. */
final class VisionData {
    int width,height;
    String error="",name="",warning="",digest="";
    final List<Hit> hits=new ArrayList<>();
    static final class Hit{
        final int category;
        final String label;
        final float score,left,top,right,bottom;
        String edit="";
        boolean rejected;
        Hit(int id,String label,float score,float l,float t,float r,float b){
            category=id;this.label=label;this.score=score;left=l;top=t;right=r;bottom=b;
        }
        String title(){return edit.isEmpty()?label:edit;}
        String location(){
            int col=Math.min(2,(int)((left+right)*1.5f)),row=Math.min(2,(int)((top+bottom)*1.5f));
            return new String[]{"вверху слева","вверху по центру","вверху справа","слева","в центре","справа","внизу слева","внизу по центру","внизу справа"}[row*3+col];
        }
        String description(){
            return label+" • "+Math.round(score*100)+" % • "+location()+
                (edit.isEmpty()?"":" • подпись пользователя «"+edit+"»")+(rejected?" • отклонено пользователем":"");
        }
        JSONArray json()throws JSONException{
            return new JSONArray().put(category).put(label).put(score).put(left).put(top).put(right).put(bottom).put(edit).put(rejected);
        }
        static Hit read(JSONArray a)throws JSONException{
            Hit h=new Hit(a.getInt(0),a.getString(1),(float)a.getDouble(2),(float)a.getDouble(3),(float)a.getDouble(4),(float)a.getDouble(5),(float)a.getDouble(6));
            h.edit=a.getString(7);h.rejected=a.getBoolean(8);return h;
        }
    }
    static String label(List<String> labels,int id){
        return id>0&&id<labels.size()&&!"???".equals(labels.get(id))?labels.get(id):"Класс №"+id;
    }
    static float clamp(float value){return Math.max(0,Math.min(1,value));}
    static Hit project(int id,String label,float score,float[] box,int x,int y,int w,int h,int fullW,int fullH){
        return new Hit(id,label,score,(x+clamp(box[1])*w)/fullW,(y+clamp(box[0])*h)/fullH,
            (x+clamp(box[3])*w)/fullW,(y+clamp(box[2])*h)/fullH);
    }
    List<Hit> visible(int threshold){
        List<Hit> selected=new ArrayList<>();
        for(Hit hit:hits)if(!hit.rejected&&hit.score>=threshold/100f)selected.add(hit);
        return selected;
    }
    String description(int threshold,boolean review){
        if(!error.isEmpty())return error;
        StringBuilder s=new StringBuilder(warning);
        for(Hit hit:hits)if(hit.score>=threshold/100f&&(review||!hit.rejected)){
            if(s.length()>0)s.append('\n');s.append(hit.description());
        }
        if(visible(threshold).isEmpty())s.append(s.length()==0?"":"\n").append("Нет объектов с оценкой от ").append(threshold).append(" %");
        return s.toString();
    }
    String save()throws JSONException{
        JSONArray a=new JSONArray();
        for(Hit hit:hits)a.put(hit.json());
        return new JSONArray().put(width).put(height).put(name).put(error).put(warning).put(a).put(digest).toString();
    }
    static VisionData read(String saved)throws JSONException{
        JSONArray a=new JSONArray(saved),results=a.getJSONArray(5);VisionData data=new VisionData();
        data.width=a.getInt(0);data.height=a.getInt(1);data.name=a.getString(2);data.error=a.getString(3);data.warning=a.getString(4);data.digest=a.optString(6,"");
        for(int i=0;i<results.length();i++)data.hits.add(Hit.read(results.getJSONArray(i)));
        return data;
    }
    static final class Group{
        final Set<Integer> photos=new LinkedHashSet<>();
        int count;
    }
    static Map<String,Group> groups(List<VisionData> photos,int threshold){
        Map<String,Group> result=new TreeMap<>();
        for(int i=0;i<photos.size();i++)for(Hit hit:photos.get(i).visible(threshold)){
            Group group=result.computeIfAbsent(hit.title(),k->new Group());group.photos.add(i);group.count++;
        }
        return result;
    }
    static String filename(String raw,int number){
        String name=raw==null?"":raw.substring(Math.max(raw.lastIndexOf('/'),raw.lastIndexOf('\\'))+1);
        return name.isEmpty()||name.equals(".")||name.equals("..")?"photo-"+number+".jpg":name;
    }
    static String coco(List<VisionData> photos,int threshold)throws JSONException{
        JSONArray images=new JSONArray(),annotations=new JSONArray(),categories=new JSONArray();
        Map<String,Integer> ids=new LinkedHashMap<>();
        int annotation=0;
        for(int i=0;i<photos.size();i++){
            VisionData photo=photos.get(i);if(!photo.error.isEmpty())continue;
            int w=photo.width,h=photo.height;
            images.put(new JSONObject().put("id",i+1).put("file_name",filename(photo.name,i+1)).put("width",w).put("height",h));
            for(Hit hit:photo.visible(threshold)){
                String title=hit.title();
                if(!ids.containsKey(title)){
                    int id=ids.size()+1;ids.put(title,id);
                    categories.put(new JSONObject().put("id",id).put("name",title));
                }
                double width=(hit.right-hit.left)*w,height=(hit.bottom-hit.top)*h;
                JSONArray box=new JSONArray().put(hit.left*w).put(hit.top*h).put(width).put(height);
                annotations.put(new JSONObject().put("id",++annotation).put("image_id",i+1).put("category_id",ids.get(title))
                    .put("bbox",box).put("area",width*height).put("iscrowd",0).put("segmentation",new JSONArray())
                    .put("score",hit.score).put("model_label",hit.label).put("model_category_id",hit.category).put("user_label",hit.edit));
            }
        }
        return new JSONObject().put("images",images).put("categories",categories).put("annotations",annotations).toString();
    }
}
