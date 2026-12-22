package ru.volna;

import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;
import static ru.volna.Playlist.Item;

/** Resolve relative paths by display names inside one explicitly granted SAF tree. */
final class LocalPlaylist {
    final Home h;
    final Uri tree;
    final int profile;
    final Map<String,Map<String,String>> cache=new HashMap<>();
    LocalPlaylist(Home h,Uri tree){this.h=h;this.tree=tree;profile=h.profile;}
    Uri document(String id){return DocumentsContract.buildDocumentUriUsingTree(tree,id);}
    Map<String,String> children(String dir)throws IOException{
        if(cache.containsKey(dir))return cache.get(dir);
        if(cache.size()>=512)throw new IOException();
        Map<String,String> rows=new LinkedHashMap<>();
        Uri query=DocumentsContract.buildChildDocumentsUriUsingTree(tree,dir);
        try(Cursor c=h.getContentResolver().query(query,new String[]{"_display_name","document_id"},null,null,null)){
            if(c==null)throw new IOException();
            while(c.moveToNext()){
                if(rows.size()>50000)throw new IOException();
                if(!c.isNull(0)&&!c.isNull(1))rows.put(c.getString(0),c.getString(1));
            }
        }
        cache.put(dir,rows);return rows;
    }
    static List<String> parts(String raw){
        List<String> parts=new ArrayList<>();
        String path=raw.replace('\\','/');
        if(path.startsWith("/")||path.contains(":"))return Collections.emptyList();
        for(String token:path.split("/")){
            if(token.isEmpty()||token.equals("."))continue;
            if(token.equals("..")){
                if(parts.isEmpty())return Collections.emptyList();
                parts.remove(parts.size()-1);
            }else parts.add(token);
        }
        return parts;
    }
    boolean current(){return !h.isDestroyed()&&!h.isFinishing()&&h.profile==profile&&!h.kids();}
    void browse(){
        new Thread(()->{
            try{
                Map<String,String> top=children(DocumentsContract.getTreeDocumentId(tree));
                String[] names=top.keySet().stream().filter(s->s.toLowerCase(Locale.ROOT).matches(".*[.]m3u8?")).toArray(String[]::new);
                h.runOnUiThread(()->{
                    if(!current())return;
                    if(names.length==0){h.hint("Выберите папку, где лежит M3U");return;}
                    h.choose("Плейлист из папки",names,i->open(top.get(names[i])));
                });
            }catch(Exception bad){error();}
        }).start();
    }
    void error(){h.runOnUiThread(()->{if(current())h.hint("Не удалось прочитать папку и плейлист");});}
    void open(String id){
        new Thread(()->{
            try(InputStream in=h.getContentResolver().openInputStream(document(id))){
                String data=new String(Library.bytes(in,5000000),"UTF-8");
                List<Item> items=new ArrayList<>();
                for(String line:data.split("\n")){
                    String path=line.replace("\ufeff","").trim();
                    if(path.isEmpty()||path.startsWith("#"))continue;
                    List<String> parts=parts(path);
                    if(parts.isEmpty())continue;
                    String dir=DocumentsContract.getTreeDocumentId(tree);
                    for(String part:parts){
                        Map<String,String> children=children(dir);
                        dir=children.get(part);
                        if(dir==null)dir=children.get(Uri.decode(part));
                        if(dir==null)break;
                    }
                    if(dir!=null)items.add(new Item(parts.get(parts.size()-1),document(dir).toString(),"Плейлист"));
                    if(items.size()==5000)break;
                }
                h.runOnUiThread(()->{
                    if(!current())return;
                    if(items.isEmpty()){h.hint("Нет доступных относительных путей");return;}
                    h.choose("Треки • "+items.size(),items.stream().map(x->x.title).toArray(String[]::new),i->h.launch(items.get(i),items,false));
                });
            }catch(Exception bad){error();}
        }).start();
    }
}
