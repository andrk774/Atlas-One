package ru.nositel;
import android.os.*;
import android.net.Uri;
import android.util.AtomicFile;
import android.os.storage.*;
import android.content.*;
import android.hardware.usb.*;
import java.io.*;
import java.security.*;
import java.util.*;
public class Main extends Desk {
    String imageName="",hash="";long length;volatile int generation;
    android.app.AlertDialog volumeInfo;
    private Uri first;
    private boolean watching;
    final BroadcastReceiver media=new BroadcastReceiver(){
        public void onReceive(Context context,Intent intent){invalidateVolumes();}
    };
    void invalidateVolumes(){
        if(volumeInfo!=null){volumeInfo.dismiss();volumeInfo=null;}
    }
    @Override protected void onStart(){
        super.onStart();
        IntentFilter changes=new IntentFilter();changes.addDataScheme("file");
        for(String a:new String[]{Intent.ACTION_MEDIA_EJECT,Intent.ACTION_MEDIA_UNMOUNTED,Intent.ACTION_MEDIA_REMOVED,Intent.ACTION_MEDIA_BAD_REMOVAL,Intent.ACTION_MEDIA_MOUNTED})changes.addAction(a);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(media,changes,Context.RECEIVER_EXPORTED);
        else registerReceiver(media,changes);
        watching=true;
    }
    @Override protected void onStop(){
        invalidateVolumes();
        if(watching){unregisterReceiver(media);watching=false;}
        super.onStop();
    }
    void init(){
        key(ru.atlas.one.R.drawable.drop_layers,"Снимки папок и сравнение",()->startActivity(new Intent(this,ru.atlas.one.FolderAudit.class)));
        info.setText("Проверка только для чтения. Образ и содержимое носителя не изменяются.");
        key(ru.atlas.one.R.drawable.drop_shield,"Несколько файлов • SHA-256",()->startActivity(new android.content.Intent(this,ru.atlas.one.DocumentsPage.class).putExtra("task","hash")));
        key(ru.atlas.one.R.drawable.atlas_disk,"Выбрать образ и вычислить SHA-256",()->pick("*/*",1));
        key(ru.atlas.one.R.drawable.drop_layers,"Сравнить с эталоном",()->{
            if(hash.isEmpty()){say("Выберите образ");return;}
            ask("SHA-256 от издателя","",s->say(hash.equalsIgnoreCase(s.trim())?"Суммы совпадают":"Суммы различаются"));
        });
        key(ru.atlas.one.R.drawable.bt_done,"Сверить с файлом .sha256 / SHA256SUMS",()->{if(hash.isEmpty())say("Сначала выберите образ");else pick("*/*",2);});
        key(ru.atlas.one.R.drawable.drop_shield,"Групповое чтение • режим и объём",()->menu("Буфер чтения",new String[]{"Экономный • 64 КиБ, по одному файлу","Быстрый • 1 МиБ, по одному файлу"},i->
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true),10+i)));
        key(ru.atlas.one.R.drawable.drop_layers,"Карта SHA-256 • блоки по 4 МиБ",()->menu("Локальная карта образа",new String[]{"Создать или заменить карту","Сверить с картой","Удалить карту"},i->{
            if(i==0)confirm("Заменить карту после успешного чтения?",()->pick("*/*",3));
            if(i==1)pick("*/*",4);
            if(i==2)confirm("Удалить карту?",()->map().delete());
        }));
        key(ru.atlas.one.R.drawable.atlas_disk,"Скорость чтения • до 512 МиБ",()->pick("*/*",5));
        key(ru.atlas.one.R.drawable.drop_layers,"Побайтовое сравнение двух образов",()->pick("*/*",6));
        key(ru.atlas.one.R.drawable.atlas_disk,"Вместимость резервной копии",()->{
            if(hash.isEmpty()){say("Сначала выберите образ");return;}
            long bytes=length;
            ask("Свободно байт • данные "+bytes,"",free->ask("Оставить в резерве, байт","0",reserve->
                show("Расчёт копии",ImageReader.budget(bytes,Long.parseLong(free),Long.parseLong(reserve)))));
        });
        key(ru.atlas.one.R.drawable.bt_server,"USB и съёмные тома",this::devices);
        key(ru.atlas.one.R.drawable.atlas_edit,"Ввести ёмкость вручную",()->ask("Объём в ГБ по маркировке","",v->show("Оценка",compare(capacity(v)))));
        key(ru.atlas.one.R.drawable.one_info,"Памятка",()->show("Перед записью","Проверьте SHA-256 по публикации издателя. Для сжатого файла сравнивайте объём после распаковки. Проверьте архитектуру компьютера и поддержку UEFI. Сохраните резервную копию USB. Некоторые ISO требуют специальной подготовки."));
    }
    static long capacity(String raw){
        String number=raw.trim().replace(',','.');
        if(number.matches("[0-9]{1,10}([.][0-9]{1,9})?")){
            try{
                long n=new java.math.BigDecimal(number).movePointRight(9).longValueExact();
                if(n>0)return n;
            }catch(ArithmeticException overflow){ /* show validation below */ }
        }
        throw new IllegalArgumentException("Укажите положительный объём в ГБ, например 16 или 1,5");
    }
    String compare(long cap){return String.format(Locale.getDefault(),"%d байт ≈ %.2f ГиБ\n",cap,cap/1073741824d)+(hash.isEmpty()?"Сначала выберите образ":(cap>=length?"По объёму помещается":"Объёма недостаточно")+" • разница "+(cap-length)+" байт");}
    void devices(){
        invalidateVolumes();
        StringBuilder msg=new StringBuilder();
        UsbManager usb=getSystemService(UsbManager.class);if(usb!=null)for(UsbDevice d:usb.getDeviceList().values())msg.append("USB • "+d.getVendorId()+" / "+d.getProductId()+"\n");
        for(StorageVolume v:getSystemService(StorageManager.class).getStorageVolumes())if(v.isRemovable()){
            msg.append(v.getDescription(this)+" • "+v.getState()+"\n");
            File f=Build.VERSION.SDK_INT>=30?v.getDirectory():null;
            msg.append("Серийный номер • Нет данных\nФайловая система • Нет данных\n");
            boolean mounted=Environment.MEDIA_MOUNTED.equals(v.getState())||Environment.MEDIA_MOUNTED_READ_ONLY.equals(v.getState());
            long total=mounted&&f!=null?f.getTotalSpace():0;
            if(total>0){
                long free=f.getFreeSpace(),usable=f.getUsableSpace();
                msg.append("Том • ").append(total).append(" байт\n");
                if(total>=free&&free>=usable)msg.append("Занято • ").append(total-free).append(" байт\nРезерв системы • ").append(free-usable).append(" байт\n");
                msg.append("Доступно • ").append(compare(usable)).append("\n");
            }else msg.append("Размер • Нет данных. Используйте ручной ввод.\n");
        }
        volumeInfo=show("Обнаружено",msg.length()==0?"Подключите накопитель через OTG":msg.toString());
    }
    AtomicFile map(){return new AtomicFile(new File(getNoBackupFilesDir(),"sha256-4m.map"));}
    boolean stopped(){return isFinishing()||isDestroyed();}
    String diagnose(int code,Uri uri,Uri previous)throws Exception{
        try(InputStream in=getContentResolver().openInputStream(uri)){
            if(code==5)return ImageReader.speed(in,this::stopped);
            if(code==7)try(InputStream a=getContentResolver().openInputStream(previous)){
                return ImageReader.compare(a,in,this::stopped);
            }
            AtomicFile file=map();
            synchronized(Main.class){
                if(code==4)try(DataInputStream prior=new DataInputStream(new BufferedInputStream(file.openRead()))){
                    return ImageReader.blocks(in,null,prior,this::stopped);
                }
                FileOutputStream raw=file.startWrite();
                try{
                    String result=ImageReader.blocks(in,new DataOutputStream(new BufferedOutputStream(raw)),null,this::stopped);
                    ImageReader.check(this::stopped);
                    file.finishWrite(raw);return result;
                }catch(Exception failure){file.failWrite(raw);throw failure;}
            }
        }
    }
    String batch(List<Uri> docs,int buffer)throws Exception{
        StringBuilder result=new StringBuilder();int read=0,unknown=0;
        for(Uri uri:docs){
            String name=uri.getLastPathSegment();long size=-1;
            try(android.database.Cursor c=getContentResolver().query(uri,new String[]{"_display_name","_size"},null,null,null)){
                if(c!=null&&c.moveToFirst()){name=c.getString(0);if(!c.isNull(1))size=c.getLong(1);}
            }catch(RuntimeException ignored){}
            if(size<0)unknown++;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                ImageReader.Result value=ImageReader.digest(in,buffer,this::stopped);
                result.append("\n").append(name).append(" • ").append(value.length).append(" байт\n").append(value.sha).append("\n");
                read++;
            }
            String progress="Прочитано "+read+" из "+docs.size()+" • без размера "+unknown;
            runOnUiThread(()->{if(!stopped())info.setText(progress);});
        }
        return "Прочитано "+read+" из "+docs.size()+" • без размера "+unknown+"\n"+result;
    }
    @Override void onQueueFull(){info.setText("Чтение не началось. Повторите выбор образа позже.");}
    protected void onActivityResult(int c,int r,Intent data){
        super.onActivityResult(c,r,data);
        if(r!=RESULT_OK||data==null)return;
        if(c==10||c==11){
            List<Uri> docs=new ArrayList<>();ClipData clip=data.getClipData();
            if(clip!=null)for(int i=0;i<clip.getItemCount();i++)docs.add(clip.getItemAt(i).getUri());
            else if(data.getData()!=null)docs.add(data.getData());
            if(!docs.isEmpty())work(()->batch(docs,c==10?65536:1048576),value->show("SHA-256",value));
            return;
        }
        Uri uri=data.getData();if(uri==null)return;
        if(c==6){first=uri;say("Выберите второй образ");pick("*/*",7);return;}
        if(c>=3&&c<=7){
            Uri previous=first;
            if(c==7&&previous==null){say("Выберите оба образа заново");return;}
            work(()->diagnose(c,uri,previous),result->show("Чтение образа",result));return;
        }
        if(c==2){
            String expected=hash,name=imageName;int id=generation;
            if(expected.isEmpty())return;
            work(()->sums(text(getContentResolver().openInputStream(data.getData())),name),matches->{
                if(id!=generation)return;
                if(matches.isEmpty()){show("Нет точного совпадения",name+"\nПроверьте формат списка и имя файла.");return;}
                menu("Сравнить с "+name,matches.toArray(new String[0]),n->{
                    if(id!=generation)return;
                    String entry=matches.get(n);
                    show(expected.equalsIgnoreCase(entry.substring(0,64))?"Суммы совпадают":"Суммы различаются",entry+"\n\nОбраз • "+expected);
                });
            });return;
        }
        int job=++generation;
        info.setText("Читаю образ…");hash="";length=0;
        info.setTextIsSelectable(false);
        work(()->{
            try{
            ImageReader.Result value;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                value=ImageReader.digest(in,131072,()->job!=generation||stopped());
            }
            String name="";
            try(android.database.Cursor cursor=getContentResolver().query(data.getData(),new String[]{"_display_name"},null,null,null)){
                if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
            }catch(Exception ignored){}
            return new String[]{value.sha,""+value.length,name==null?"":name};
            }catch(Exception e){
                return new String[]{"",e.getMessage()==null?"Файл недоступен":e.getMessage()};
            }
        },x->{if(job!=generation||x==null)return;
            if(x[0].isEmpty()){info.setText("Не удалось прочитать образ • "+x[1]);return;}
            imageName=x[2];hash=x[0];length=Long.parseLong(x[1]);info.setText(length+" байт\n"+hash);info.setTextIsSelectable(true);});
    }
    static List<String> sums(String raw,String name)throws Exception{
        // GNU uses a space followed by a text/binary marker. Further spaces and '*' belong to the name.
        java.util.regex.Pattern gnu=java.util.regex.Pattern.compile("^[ \\t]*([a-fA-F0-9]{64})(?:[ \\t]*|(?: [ *]|[ \\t])(.+))$");
        java.util.regex.Pattern bsd=java.util.regex.Pattern.compile("^SHA256 \\((.+)\\) = ([A-Fa-f0-9]{64})$");
        BufferedReader in=new BufferedReader(new StringReader(raw.replaceFirst("^\ufeff","")));
        List<String> found=new ArrayList<>();String line;int n=0;
        String prior=null;int first=0;
        while((line=in.readLine())!=null){
            n++;if(line.length()>4096)continue;
            java.util.regex.Matcher a=gnu.matcher(line),b=bsd.matcher(line.trim());String value,file;
            if(a.matches()){value=a.group(1);file=a.group(2);}
            else if(b.matches()){value=b.group(2);file=b.group(1);}else continue;
            if(file==null||file.equals(name)||file.equals("./"+name)){
                if(prior!=null&&!prior.equalsIgnoreCase(value))throw new IOException("Конфликт SHA-256 • строки "+first+" и "+n+" • "+name);
                if(prior==null){prior=value;first=n;}
                found.add(value+" • строка "+n+" • "+(file==null?"имя не указано":file));
            }
            if(found.size()>100)throw new IOException("Слишком много совпадений");
        }return found;
    }
}
