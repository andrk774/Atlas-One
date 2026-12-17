package ru.atlas;
import android.app.*;
import android.widget.*;
import android.view.*;
import java.io.*;
import java.util.*;
import java.nio.file.Files;

final class Panes {
    final FilesActivity h;
    final File[] dirs,roots;
    final LinearLayout[] panels=new LinearLayout[2];
    AlertDialog dialog;
    Panes(FilesActivity h){this.h=h;dirs=new File[]{h.dir,h.local};roots=new File[]{h.base,h.local};}
    void show(){
        LinearLayout body=h.box(true);
        for(int j=0;j<2;j++){
            panels[j]=h.box(false);
            body.addView(panels[j],new LinearLayout.LayoutParams(0,-1,1));
        }
        dialog=new ru.tools.FieldDialog(h).setTitle("Две панели").setView(body).setNegativeButton("Закрыть",null).create();
        dialog.setOnDismissListener(d->h.go(h.dir));dialog.show();
        dialog.getWindow().setLayout(-1,(int)(h.getResources().getDisplayMetrics().heightPixels*.88));
        render(0);
    }
    void render(int j){
        LinearLayout panel=panels[j];panel.removeAllViews();
        panel.addView(h.button("Хранилище",false,()->{
            List<File> places=h.granted()?h.volumes():Collections.singletonList(h.local);
            String[] names=new String[places.size()];for(int i=0;i<names.length;i++)names[i]=i==0?"Мои файлы":places.get(i).getPath();
            h.choose("Открыть",names,i->{roots[j]=dirs[j]=places.get(i);render(j);});
        }));
        TextView path=h.text(dirs[j].getPath(),12,ru.tools.Fields.BLUE);path.setMaxLines(2);panel.addView(path);
        panel.addView(h.button("↑  Вверх",false,()->{if(!dirs[j].equals(roots[j]))dirs[j]=dirs[j].getParentFile();render(j);}));
        ListView list=new ListView(h);panel.addView(list,-1,-1);
        h.task("Чтение папок",()->{
            List<File> items=new ArrayList<>(Arrays.asList(Ops.list(dirs[j])));
            items.removeIf(f->Files.isSymbolicLink(f.toPath())||(!h.hidden&&f.getName().startsWith(".")));
            h.sort(items,false,Collections.emptySet());return items;
        },items->{
            if(!dialog.isShowing())return;
            List<String> rows=new ArrayList<>();for(File f:items)rows.add((f.isDirectory()?"▸  ":"")+f.getName());
            list.setAdapter(new ArrayAdapter<>(ru.tools.Fields.light(h),android.R.layout.simple_list_item_1,rows));
            list.setOnItemClickListener((a,v,i,id)->{
                File f=items.get(i);if(f.isDirectory()){dirs[j]=f;render(j);}else transfer(j,f);
            });
            list.setOnItemLongClickListener((a,v,i,id)->{transfer(j,items.get(i));return true;});
            if(j==0&&panels[1].getChildCount()==0)render(1);
        });
    }
    void transfer(int j,File f){
        String arrow=j==0?" →":" ←";
        h.choose(f.getName(),new String[]{"Копировать"+arrow,"Переместить"+arrow},i->{
            h.queue(Collections.singletonList(f),dirs[1-j],i==1,()->{
                panels[1].removeAllViews();render(0);
            });
        });
    }
}
