package ru.atlas;

import android.app.Dialog;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.nio.file.Files;

/** Two independent folder cursors. All transfers use the regular verified copy queue. */
final class Panes {
    final FilesActivity h;
    final File[] dirs,roots;
    final LinearLayout[] panels=new LinearLayout[2];
    final List<Set<File>> picked=Arrays.asList(new LinkedHashSet<>(),new LinkedHashSet<>());
    Dialog dialog;
    boolean transferring,linked;
    ListView right;
    TextView match;
    final Map<String,Integer> positions=new HashMap<>();
    String activeName;
    private void align(String name){
        if(!linked||right==null||name.equals(activeName))return;
        activeName=name;
        Integer pos=positions.get(name);
        match.setText((pos==null?"Справа нет • ":"Совпадение • ")+name);
        if(pos!=null)right.setSelectionFromTop(pos,0);
        right.invalidateViews();
    }

    Panes(FilesActivity h){
        this.h=h;
        dirs=new File[]{h.dir,h.local};roots=new File[]{h.base,h.local};
        String recent=h.settings.getString("panes.right",null);
        if(recent!=null){
            File remembered=new File(recent);
            for(File root:volumes())if(allowed(root,remembered)){
                dirs[1]=remembered;roots[1]=root;break;
            }
        }
    }
    private List<File> volumes(){return h.granted()?h.volumes():Collections.singletonList(h.local);}
    static boolean allowed(File root,File folder){
        try{
            return folder.isDirectory()&&folder.canRead()&&!TrashStore.inTrash(folder)
                &&folder.getCanonicalFile().equals(folder.getAbsoluteFile())
                &&folder.toPath().startsWith(root.getCanonicalFile().toPath());
        }catch(IOException|SecurityException e){return false;}
    }
    void show(){
        if(h.worker!=null||h.root)return;
        transferring=false;
        dialog=new Dialog(h,android.R.style.Theme_Material_NoActionBar);
        LinearLayout body=h.box(false);
        body.setBackgroundColor(FilesActivity.BG);
        int pad=h.dp(8);body.setPadding(pad,pad,pad,pad);
        LinearLayout toolbar=h.box(true);
        h.flex(toolbar,h.button("Поменять местами",false,()->{
            if(h.worker!=null)return;
            Collections.swap(Arrays.asList(dirs),0,1);Collections.swap(Arrays.asList(roots),0,1);
            Collections.swap(picked,0,1);refresh();
        }));
        h.gap(toolbar,6);toolbar.addView(h.button("Закрыть",false,dialog::cancel));
        body.addView(toolbar);
        CheckBox sync=new CheckBox(h);sync.setText("Слева направо по имени");sync.setChecked(linked);
        match=h.text("Удерживайте строку для выбора",12,FilesActivity.DIM);match.setSingleLine();
        sync.setOnCheckedChangeListener((v,on)->{linked=on;activeName=null;match.setText(on?"Прокрутите левую панель":"Удерживайте строку для выбора");refresh();});
        body.addView(sync);body.addView(match);
        LinearLayout row=h.box(true);
        for(int j=0;j<2;j++){
            if(j>0)h.gap(row,6);
            panels[j]=h.box(false);
            row.addView(panels[j],new LinearLayout.LayoutParams(0,-1,1));
        }
        body.addView(row,new LinearLayout.LayoutParams(-1,0,1));
        dialog.setContentView(body);
        dialog.setOnDismissListener(d->{
            if(!transferring&&d==dialog&&!h.isFinishing()&&!h.isDestroyed())h.go(h.dir);
        });
        dialog.show();dialog.getWindow().setLayout(-1,-1);
        refresh();
    }

    private void refresh(){
        if(h.worker!=null||!dialog.isShowing())return;
        for(int j=0;j<2;j++){
            panels[j].removeAllViews();
            panels[j].addView(h.text("Чтение…",14,FilesActivity.DIM));
        }
        h.task("Чтение папок",()->{
            List<List<File>> both=new ArrayList<>();
            for(int i=0;i<2;i++){
                List<File> entries=new ArrayList<>();
                if(allowed(roots[i],dirs[i])){
                    File[] children=dirs[i].listFiles();
                    if(children!=null){
                        for(File f:children){
                            Ops.check();
                            if(!Files.isSymbolicLink(f.toPath())&&!".AtlasTrash".equalsIgnoreCase(f.getName())
                                &&(h.hidden||!f.getName().startsWith(".")))entries.add(f);
                        }
                        h.sort(entries,false,Collections.emptySet(),h.folderOrder(dirs[i]));
                        both.add(entries);continue;
                    }
                }
                both.add(null);
            }
            return both;
        },both->{
            if(!dialog.isShowing()){h.go(h.dir);return;}
            render(1,both.get(1));render(0,both.get(0));
            if(both.get(1)!=null)h.settings.edit().putString("panes.right",dirs[1].getPath()).apply();
        });
    }

    private void enter(int j,File root,File folder){
        if(h.worker!=null)return;
        if(!allowed(root,folder)){h.toast("Папка недоступна");return;}
        picked.get(j).clear();dirs[j]=folder;roots[j]=root;
        refresh();
    }
    void render(int j,List<File> items){
        LinearLayout panel=panels[j];panel.removeAllViews();
        if(j==1){right=null;positions.clear();activeName=null;}
        LinearLayout nav=h.box(true);
        h.flex(nav,h.button(j==0?"Слева ▾":"Справа ▾",false,()->{
            List<File> places=volumes();
            List<String> names=new ArrayList<>();
            for(File place:places)names.add(place.equals(h.local)?"Мои файлы":place.getPath());
            names.add("Текущая папка · "+h.dir.getName());
            h.choose("Хранилище",names.toArray(new String[0]),i->{
                if(i==places.size())enter(j,h.base,h.dir);else enter(j,places.get(i),places.get(i));
            });
        }));
        TextView up=h.button("↑",false,()->{
            if(!dirs[j].equals(roots[j])&&dirs[j].getParentFile()!=null)enter(j,roots[j],dirs[j].getParentFile());
        });
        up.setContentDescription("Вверх");nav.addView(up);panel.addView(nav);
        TextView path=h.text(dirs[j].equals(h.local)?"Мои файлы":dirs[j].getPath(),13,FilesActivity.ACCENT);
        path.setLines(2);path.setEllipsize(TextUtils.TruncateAt.START);panel.addView(path);
        if(items==null||items.isEmpty()){
            picked.get(j).clear();
            panel.addView(h.text(items==null?"Папка недоступна":"Пусто",14,FilesActivity.DIM));
            return;
        }
        Set<File> chosen=picked.get(j);chosen.retainAll(new HashSet<>(items));
        ListView list=new ListView(h);
        if(j==1){
            right=list;
            for(int pos=0;pos<items.size();pos++)positions.put(items.get(pos).getName(),pos);
        }
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        TextView transfer=h.button("",true,()->{
            if(chosen.isEmpty()){chosen.addAll(items);render(j,items);}
            else options(j,new ArrayList<>(chosen));
        });
        Runnable count=()->transfer.setText(chosen.isEmpty()?"Выбрать все":("Выбрано "+chosen.size()+(j==0?" →":" ←")));
        list.setAdapter(new BaseAdapter(){
            public int getCount(){return items.size();}
            public File getItem(int i){return items.get(i);}
            public long getItemId(int i){return i;}
            public View getView(int i,View old,ViewGroup parent){
                File f=getItem(i);
                TextView label=old==null?h.text("",15,FilesActivity.WHITE):(TextView)old;
                label.setPadding(h.dp(6),h.dp(6),h.dp(6),h.dp(6));
                label.setMinHeight(h.dp(48));label.setMaxLines(3);label.setEllipsize(TextUtils.TruncateAt.MIDDLE);
                label.setText((chosen.contains(f)?"✓  ":"")+(f.isDirectory()?"▸  ":"")+f.getName());
                boolean aligned=j==1&&linked&&f.getName().equals(activeName);
                label.setTextColor(aligned?FilesActivity.ACCENT:FilesActivity.WHITE);
                label.setBackgroundColor(chosen.contains(f)||aligned?FilesActivity.GLOW:FilesActivity.BG);
                return label;
            }
        });
        if(j==0)list.setOnScrollListener(new AbsListView.OnScrollListener(){
            public void onScrollStateChanged(AbsListView v,int state){}
            public void onScroll(AbsListView v,int first,int visible,int count){
                if(visible>0&&first<items.size())align(items.get(first).getName());
            }
        });
        java.util.function.Consumer<File> toggle=f->{
            if(!chosen.add(f))chosen.remove(f);
            count.run();list.invalidateViews();
        };
        list.setOnItemClickListener((a,v,i,id)->{
            File f=items.get(i);
            if(!chosen.isEmpty())toggle.accept(f);
            else if(f.isDirectory())enter(j,roots[j],f);
            else options(j,Collections.singletonList(f));
        });
        list.setOnItemLongClickListener((a,v,i,id)->{toggle.accept(items.get(i));return true;});
        count.run();panel.addView(transfer,-1,-2);
    }

    private void options(int j,List<File> files){
        String arrow=j==0?" →":" ←";
        File target=dirs[1-j];
        h.choose((files.size()==1?files.get(0).getName():files.size()+" объектов")+arrow+" "+target,
            new String[]{"Копировать"+arrow,"Переместить"+arrow,"Снять выделение"},i->{
                if(i==2){picked.get(j).clear();refresh();return;}
                Runnable submit=()->{
                    if(h.worker!=null||!dialog.isShowing())return;
                    if(!allowed(roots[1-j],target)||!allowed(roots[j],dirs[j])){h.toast("Путь изменён");return;}
                    transferring=true;dialog.dismiss();
                    h.queue(files,target,i==1,()->{
                        picked.get(j).clear();
                        h.toast("Готово · "+files.size());show();
                    });
                };
                if(i==1)h.confirm("Переместить "+files.size()+" объектов?",dirs[j]+"\n→ "+target+"\nБез перезаписи.","Переместить",submit);
                else submit.run();
            });
    }
}
