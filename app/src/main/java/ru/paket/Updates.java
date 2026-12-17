package ru.paket;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.widget.*;
import java.io.*;
import java.util.*;

final class Updates {
    final Main h;
    final List<Row> rows=new ArrayList<>();
    static final class Row {
        String pkg="",file,source,detail,status;
        long version;
        Row(String name,String provider){file=name;source=provider;}
    }
    Updates(Main activity){h=activity;}
    static List<Row> select(List<Row> rows,String needle,boolean bySource){
        String q=needle.trim().toLowerCase(Locale.ROOT);
        List<Row> result=new ArrayList<>();
        for(Row r:rows)if((r.pkg+" "+r.file+" "+r.source).toLowerCase(Locale.ROOT).contains(q)) result.add(r);
        Comparator<Row> order=Comparator.comparing(r->r.pkg);
        if(bySource) order=Comparator.comparing((Row r)->r.source).thenComparing(order);
        result.sort(order.thenComparing((x,y)->Long.compare(y.version,x.version)).thenComparing(r->r.file));
        return result;
    }
    void load(Intent i){
        Set<Uri> sources=new LinkedHashSet<>();
        ClipData c=i.getClipData();
        if(c==null)sources.add(i.getData());
        else for(int j=0;j<c.getItemCount();j++)sources.add(c.getItemAt(j).getUri());
        if(sources.contains(null)||sources.isEmpty()||sources.size()>25){h.toast("Выберите до 25 файлов APK");return;}
        h.toast("Сравниваю версии и проверяю подписи");
        h.job(()->{for(Uri u:sources)rows.add(inspect(u));return rows;},list->show());
    }
    Row inspect(Uri u){
        Row r=new Row("Без имени",String.valueOf(u.getAuthority()));
        File temp=null;
        try{
            if(!"content".equals(u.getScheme()))throw new IOException("Выберите локальный APK");
            try(Cursor c=h.getContentResolver().query(u,new String[]{"_display_name"},null,null,null)){
                if(c!=null&&c.moveToFirst()&&c.getString(0)!=null)r.file=c.getString(0);
            }
            temp=File.createTempFile("review-", ".apk",h.getCacheDir());
            try(InputStream in=h.getContentResolver().openInputStream(u);OutputStream out=new FileOutputStream(temp)){
                Main.copy(in,out,Math.min(1L<<30,h.getCacheDir().getUsableSpace()-16777216));
            }
            ApkPart part=new ApkPart(temp,r.file);r.pkg=part.pkg;r.version=part.version;
            Set<String> ids=part.certs(Build.VERSION.SDK_INT);
            r.detail=part.role()+"\n"+r.pkg+" • "+r.version+"\n\nПоставщик файла\n"+r.source+
                "\n\nSHA-256 файла\n"+Main.hex(part.hash)+"\n\nSHA-256 сертификата\n"+String.join("\n",ids);
            try{
                PackageInfo current=h.pm.getPackageInfo(r.pkg,h.flags()|Workbench.componentFlags());
                long code=Main.version(current);
                r.status=r.version>code?"Новее":r.version==code?"Та же версия":"Старее";
                Set<String> signers=new TreeSet<>();
                for(String id:Main.signers(current))signers.add(id.replace(":","").toLowerCase(Locale.ROOT));
                r.detail+="\n\nУстановлена версия "+code;
                r.status+=" • "+part.updateStatus(current,Build.VERSION.SDK_INT);
                if(part.split.isEmpty())try{
                    PackageInfo next=h.pm.getPackageArchiveInfo(temp.getPath(),h.flags()|Workbench.componentFlags());
                    if(next==null)throw new IOException();
                    if(current.splitNames!=null&&current.splitNames.length>0)r.detail+="\nСравнение неполное • у установки есть дополнительные APK.";
                    else r.detail+="\n\nИзменения в базовом APK\n"+Workbench.delta(Workbench.facts(current,new File(current.applicationInfo.sourceDir)),Workbench.facts(next,temp));
                }catch(Exception unavailable){r.detail+="\nСравнение компонентов или библиотек недоступно.";}
            }catch(PackageManager.NameNotFoundException missing){r.status="Установка не найдена";}
            if(!part.split.isEmpty())r.status="Часть комплекта • "+r.status;
        }catch(Exception e){
            r.status="Проверка не пройдена";
            r.detail=Objects.toString(e.getMessage(),"Файл недоступен");
        }finally{if(temp!=null)temp.delete();}
        return r;
    }
    void show(){
        LinearLayout box=h.box(false);
        int pad=h.dp(16);box.setPadding(pad,0,pad,0);
        EditText query=new EditText(h);query.setSingleLine();query.setHint("Пакет, файл или поставщик");
        Switch sort=new Switch(h);sort.setText("Группировать по поставщику файла");
        sort.setChecked(h.bench.hist.getBoolean("@providers",false));
        ListView list=new ListView(h);ru.tools.Fields.label(query,"Поиск");box.addView(query);box.addView(sort);box.addView(list,-1,h.dp(290));
        Runnable update=()->{
            List<Row> matches=select(rows,query.getText().toString(),sort.isChecked());
            ArrayList<String> labels=new ArrayList<>();
            for(Row r:matches)labels.add((sort.isChecked()?r.source+"\n":"")+r.file+"\n"+r.pkg+" • "+r.version+"\n"+r.status);
            if(labels.isEmpty())labels.add("Ничего не найдено");
            list.setAdapter(new ArrayAdapter<>(ru.tools.Fields.light(h),android.R.layout.simple_list_item_1,labels));
            list.setOnItemClickListener((v,w,k,id)->{
                if(k<matches.size()){
                    Row r=matches.get(k);h.report(r.file,r.status+"\n\n"+r.detail+"\n\nПоставщик файла не подтверждает его происхождение. Совместимость при установке проверяет Android.");
                }
            });
        };
        sort.setOnCheckedChangeListener((v,b)->{h.bench.hist.edit().putBoolean("@providers",b).apply();update.run();});
        query.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){update.run();}
        });
        update.run();
        new ru.tools.FieldDialog(h).setTitle("Архив обновлений • "+rows.size()).setView(box).setPositiveButton("Закрыть",null).show();
    }
}
