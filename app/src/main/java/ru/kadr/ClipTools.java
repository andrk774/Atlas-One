package ru.kadr;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.media.*;
import android.os.Build;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONArray;

final class ClipTools {
    final Main a;
    ClipTools(Main owner){a=owner;}
    static File result(Main a,File tmp)throws IOException{
        File out=new File(Video.dir(a),"Kadr-"+System.currentTimeMillis()+".mp4");
        if(tmp.length()==0||!tmp.renameTo(out))throw new IOException("Не удалось сохранить копию");
        return out;
    }
    void chapters(File file){
        List<Long> times=new ArrayList<>();
        for(String s:a.getSharedPreferences("moments",0).getStringSet(file.getName(),Collections.emptySet()))
            try{times.add(Long.parseLong(s));}catch(NumberFormatException ignored){}
        Collections.sort(times);
        if(times.isEmpty()){a.toast("Сначала отметьте моменты при записи");return;}
        LinearLayout form=a.box(false);
        List<EditText> fields=new ArrayList<>();
        for(long ms:times){
            EditText name=new EditText(a);name.setSingleLine();
            ru.tools.Fields.label(name,Studio.stamp(ms));name.setText("Глава "+(fields.size()+1));
            fields.add(name);form.addView(name);
        }
        new ru.tools.FieldDialog(a).setTitle("Названия глав").setView(form).setNegativeButton("Отмена",null)
            .setPositiveButton("Копия MP4 и список",(d,n)->{
                List<String> names=new ArrayList<>();
                for(EditText field:fields)names.add(field.getText().toString().replaceAll("[\\p{Cntrl}]"," ").trim());
                a.job(()->{
                    long length=RecordingCheck.videoDuration(file)/1000;
                    StringBuilder metadata=new StringBuilder(";FFMETADATA1\n"),list=new StringBuilder();
                    for(int i=0;i<times.size();i++){
                        long start=times.get(i),end=i+1<times.size()?times.get(i+1):length;
                        if(start<0||start>=end||end>length||names.get(i).isEmpty())throw new IOException("Проверьте моменты и имена");
                        list.append(Studio.stamp(start)).append(" ").append(names.get(i)).append('\n');
                        metadata.append("[CHAPTER]\nTIMEBASE=1/1000\nSTART=").append(start).append("\nEND=").append(end)
                            .append("\ntitle=").append(names.get(i).replace("\\","\\\\").replace("#","\\#").replace(";","\\;").replace("=","\\=")).append('\n');
                    }
                    File tmp=File.createTempFile("chapters-",".mp4",a.getCacheDir());
                    File info=File.createTempFile("chapters-",".txt",a.getCacheDir());
                    try{
                        Files.write(info.toPath(),metadata.toString().getBytes(StandardCharsets.UTF_8));
                        Studio.ff("-i",file.getPath(),"-f","ffmetadata","-i",info.getPath(),"-map","0:v","-map","0:a?",
                            "-map_chapters","1","-codec","copy",tmp.getPath());
                        File out=result(a,tmp);
                        File text=new File(out.getParentFile(),out.getName()+".txt");
                        Files.write(text.toPath(),list.toString().getBytes(StandardCharsets.UTF_8));return text;
                    }finally{info.delete();tmp.delete();}
                },text->{
                    a.refresh();a.exporting=text;
                    a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("text/plain").putExtra(Intent.EXTRA_TITLE,text.getName()),9);
                });
            }).show();
    }
    List<String> clips(){
        List<String> names=new ArrayList<>();
        try{
            JSONArray saved=new JSONArray(a.settings.getString("project","[]"));
            for(int i=0;i<saved.length();i++)if(saved.getString(i).matches("Kadr-[0-9]+[.]mp4"))names.add(saved.getString(i));
        }catch(Exception ignored){}
        return names;
    }
    void save(List<String> names){
        a.settings.edit().putString("project",new JSONArray(names).toString()).apply();project();
    }
    void project(){
        List<String> names=clips(),labels=new ArrayList<>(names);
        labels.add("Добавить клип");labels.add("Создать копию • одинаковые форматы");
        a.menu("Монтаж • сохраняется автоматически",labels.toArray(new String[0]),i->{
            if(i<names.size()){
                a.menu(names.get(i),new String[]{"Выше","Ниже","Исключить из монтажа"},n->{
                    if(n==0&&i>0)Collections.swap(names,i,i-1);
                    if(n==1&&i+1<names.size())Collections.swap(names,i,i+1);
                    if(n==2)names.remove(i);
                    save(names);
                });return;
            }
            if(i==names.size()){
                a.studio.pick(f->{names.add(f.getName());save(names);});return;
            }
            if(names.size()<2){a.toast("Добавьте хотя бы два клипа");return;}
            a.job(()->{
                StringBuilder list=new StringBuilder();
                for(String name:names){
                    File clip=new File(Video.dir(a),name);
                    if(!clip.isFile())throw new IOException("Клип недоступен • "+name);
                    list.append("file '").append(clip.getPath()).append("'\n");
                }
                File tmp=File.createTempFile("project-",".mp4",a.getCacheDir());
                File manifest=File.createTempFile("project-",".txt",a.getCacheDir());
                try{
                    Files.write(manifest.toPath(),list.toString().getBytes(StandardCharsets.UTF_8));
                    Studio.ff("-f","concat","-safe","0","-i",manifest.getPath(),"-c","copy",tmp.getPath());
                    return result(a,tmp);
                }finally{tmp.delete();manifest.delete();}
            },out->{a.refresh();a.open(out,0);});
        });
    }
    static long[] frames(File file)throws Exception{
        MediaExtractor e=new MediaExtractor();
        try{
            e.setDataSource(file.getPath());
            for(int i=0;i<e.getTrackCount();i++){
                MediaFormat f=e.getTrackFormat(i);
                if(!f.getString(MediaFormat.KEY_MIME).startsWith("video/"))continue;
                e.selectTrack(i);
                long[] values=new long[1024];int count=0;
                while(e.getSampleTime()>=0){
                    if(count>=1000000)throw new IOException("Обрежьте ролик перед покадровым монтажом");
                    if(count==values.length)values=Arrays.copyOf(values,count*2);
                    values[count++]=e.getSampleTime();
                    if(!e.advance())break;
                }
                if(count==0)break;
                long[] times=Arrays.copyOf(values,count+1);times[count]=f.getLong(MediaFormat.KEY_DURATION);
                Arrays.sort(times);return times;
            }
            throw new IOException("Нет видеокадров");
        }finally{e.release();}
    }
    static String seconds(long us){return String.format(Locale.ROOT,"%.6f",us/1000000d);}
    void trim(File file){
        a.job(()->frames(file),times->{
            int[] bounds={0,times.length-1};
            LinearLayout panel=a.box(false);ImageView preview=new ImageView(a);panel.addView(preview,-1,a.dp(165));
            TextView label=a.label("",14,a.dim);panel.addView(label);
            int[] rev={0};
            java.util.function.IntConsumer update=which->{
                int token=++rev[0];
                long time=times[which==0?bounds[0]:bounds[1]-1];
                label.setText(seconds(times[bounds[0]])+" — "+seconds(times[bounds[1]])+" с");
                a.job(()->{
                    MediaMetadataRetriever r=new MediaMetadataRetriever();
                    try{
                        r.setDataSource(file.getPath());
                        return Build.VERSION.SDK_INT>=27?r.getScaledFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST,500,300)
                            :r.getFrameAtTime(time,MediaMetadataRetriever.OPTION_CLOSEST);
                    }finally{r.release();}
                },bmp->{if(token==rev[0])preview.setImageBitmap(bmp);else if(bmp!=null)bmp.recycle();});
            };
            for(int i=0;i<2;i++){
                int side=i;LinearLayout row=a.box(true);
                for(int delta:new int[]{-1,1})a.flex(row,a.button((side==0?"Начало ":"Конец ")+(delta>0?"+1":"−1"),false,()->{
                    int next=bounds[side]+delta;
                    if(next>=0&&next<times.length&&(side==0?next<bounds[1]:next>bounds[0]))bounds[side]=next;
                    update.accept(side);
                }));
                panel.addView(row);
            }
            update.accept(0);
            new ru.tools.FieldDialog(a).setTitle("Обрезка по кадрам").setView(panel)
                .setPositiveButton("Создать копию",(d,n)->a.studio.edit(file,0,
                    seconds(times[bounds[0]])+" "+seconds(times[bounds[1]]-times[bounds[0]]),null))
                .setNegativeButton("Отмена",null).show();
        });
    }
}
