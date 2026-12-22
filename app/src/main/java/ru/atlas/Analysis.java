package ru.atlas;
import android.app.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.security.*;
final class Analysis {
    static String diff(String a,String b){
        String[] x=a.split("\n",-1),y=b.split("\n",-1);
        StringBuilder out=new StringBuilder();int count=0;
        for(int i=0;i<Math.max(x.length,y.length);i++){
            String old=i<x.length?x[i]:null,next=i<y.length?y[i]:null;
            if(Objects.equals(old,next))continue;
            int changed=FileHistory.commonPrefix(old,next);
            if(++count<=6)out.append("Строка ").append(i+1).append("\n− ").append(FileHistory.fragment(old,changed,120)).append("\n+ ").append(FileHistory.fragment(next,changed,120)).append("\n");
        }
        return out+"Различий по номерам строк • "+count;
    }
    static String shorten(String s){return s==null?"∅":s.length()>120?s.substring(0,120)+"…":s;}
    final Map<Long,List<File>> sizes=new HashMap<>();
    final Map<String,Long> folders=new HashMap<>(),types=new HashMap<>();
    final List<List<File>> groups=new ArrayList<>();
    int skipped,items;long total;
    void walk(File f,String top,int depth,boolean dup)throws IOException{
        Ops.check();
        if(depth>90||!f.canRead()||Files.isSymbolicLink(f.toPath())||f.getName().equals(".AtlasTrash")){skipped++;return;}
        if(++items>100000)throw new IOException("Более 100 000 объектов. Выберите меньшую папку.");
        if(f.isDirectory()){
            File[] children=f.listFiles();if(children==null){skipped++;return;}
            for(File child:children)walk(child,depth==0?(child.isDirectory()?child.getName():"• Файлы"):top,depth+1,dup);
        }else if(f.isFile()){
            long n=f.length();total+=n;
            if(dup){if(n!=0)sizes.computeIfAbsent(n,k->new ArrayList<>()).add(f);return;}
            String name=f.getName();int dot=name.lastIndexOf('.');
            String type=dot<1?"Без расширения":name.substring(dot).toLowerCase(Locale.ROOT);
            folders.merge(top,n,Long::sum);types.merge(type,n,Long::sum);
        }
    }
    void find(FilesActivity h)throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[65536];
        for(List<File> files:sizes.values())if(files.size()>1){
            Map<String,List<File>> byHash=new HashMap<>();
            for(File f:files){
                h.progress(f.getName());md.reset();
                try(InputStream in=new FileInputStream(f)){
                    int n;while((n=in.read(buf))!=-1){Ops.check();md.update(buf,0,n);}
                }
                byHash.computeIfAbsent(Arrays.toString(md.digest()),k->new ArrayList<>()).add(f);
            }
            for(List<File> g:byHash.values())if(g.size()>1)groups.add(g);
        }
        groups.sort((a,b)->Long.compare(b.get(0).length(),a.get(0).length()));
    }
    static void scan(FilesActivity h,boolean duplicate){
        Analysis a=new Analysis();
        h.task("Анализ папки",()->{a.walk(h.dir,"",0,duplicate);if(duplicate)a.find(h);return true;},v->{
            if(!duplicate){a.chart(h);return;}
            if(a.groups.isEmpty()){h.toast("Совпадений нет • пропущено "+a.skipped);return;}
            List<String> labels=new ArrayList<>();
            for(List<File> g:a.groups)labels.add(g.size()+" × "+Ops.size(g.get(0).length())+"   "+g.get(0).getName());
            h.choose("Дубликаты • SHA-256",labels.toArray(new String[0]),i->{
                List<File> g=a.groups.get(i);boolean[] picks=new boolean[g.size()];String[] paths=new String[g.size()];
                for(int j=0;j<paths.length;j++)paths[j]=g.get(j).getPath();
                new ru.tools.FieldDialog(h).setTitle("Выберите копии для корзины").setMultiChoiceItems(paths,picks,(d,k,on)->picks[k]=on)
                    .setNegativeButton("Отмена",null).setPositiveButton("Далее",(d,k)->{
                        List<File> chosen=new ArrayList<>();for(int j=0;j<picks.length;j++)if(picks[j])chosen.add(g.get(j));
                        if(chosen.size()==g.size()||chosen.isEmpty())h.toast("Выберите копии и оставьте оригинал");else h.trash(chosen,g.stream().filter(f->!chosen.contains(f)).findFirst().get());
                    }).show();
            });
        });
    }
    void chart(FilesActivity h){
        LinearLayout body=h.box(false);body.setPadding(h.dp(20),0,h.dp(20),0);
        for(Map<String,Long> m:Arrays.asList(folders,types)){
            body.addView(h.text(m==folders?"По папкам":"По расширениям",18,h.ACCENT));
            List<String> keys=new ArrayList<>(m.keySet());keys.sort((a,b)->Long.compare(m.get(b),m.get(a)));
            for(String k:keys.subList(0,Math.min(30,keys.size()))){
                body.addView(h.text(k+"   ·   "+Ops.size(m.get(k)),14,h.WHITE));
                ProgressBar bar=new ProgressBar(h,null,android.R.attr.progressBarStyleHorizontal);
                bar.setProgress((int)(100.0*m.get(k)/Math.max(1,total)));body.addView(bar,-1,h.dp(18));
            }
        }
        body.addView(h.text("До 30 крупнейших групп • пропущено "+skipped,13,h.DIM));
        ScrollView v=new ScrollView(h);v.addView(body);
        new ru.tools.FieldDialog(h).setTitle("Занято • "+Ops.size(total)).setView(v).setPositiveButton("Готово",null).show();
    }
}
