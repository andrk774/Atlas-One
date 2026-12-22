package ru.nositel;
import android.os.*;
import android.os.storage.*;
import android.content.*;
import android.hardware.usb.*;
import java.io.*;
import java.security.*;
import java.util.*;
public class Main extends Desk {
    String imageName="",hash="";long length;volatile int generation;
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
    String compare(long cap){return length==0?"Сначала выберите образ":(cap>=length?"По объёму помещается":"Объёма недостаточно")+" • разница "+(cap-length)+" байт";}
    void devices(){
        StringBuilder msg=new StringBuilder();
        UsbManager usb=getSystemService(UsbManager.class);if(usb!=null)for(UsbDevice d:usb.getDeviceList().values())msg.append("USB • "+d.getVendorId()+" / "+d.getProductId()+"\n");
        for(StorageVolume v:getSystemService(StorageManager.class).getStorageVolumes())if(v.isRemovable()){
            msg.append(v.getDescription(this)+" • "+v.getState()+"\n");
            File f=Build.VERSION.SDK_INT>=30?v.getDirectory():null;
            if(f!=null&&f.getTotalSpace()>0)msg.append("Том "+f.getTotalSpace()+" байт, свободно "+f.getUsableSpace()+"\n"+compare(f.getTotalSpace())+"\n");
            else msg.append("Размер скрыт системой. Используйте ручной ввод.\n");
        }
        show("Обнаружено",msg.length()==0?"Подключите накопитель через OTG":msg.toString());
    }
    @Override void onQueueFull(){info.setText("Чтение не началось. Повторите выбор образа позже.");}
    protected void onActivityResult(int c,int r,Intent data){
        if(r!=RESULT_OK||data==null||data.getData()==null)return;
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
            MessageDigest digest=MessageDigest.getInstance("SHA-256");long count=0;
            try(InputStream in=getContentResolver().openInputStream(data.getData())){
                if(in==null)throw new IOException("Нет доступа к файлу");
                int n;byte[] b=new byte[131072];
                while((n=in.read(b))!=-1){if(job!=generation||isDestroyed()||isFinishing())return null;count+=n;digest.update(b,0,n);}
            }
            if(count==0)throw new IOException("Файл образа пуст");
            StringBuilder s=new StringBuilder();for(byte b:digest.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));String name="";
            try(android.database.Cursor cursor=getContentResolver().query(data.getData(),new String[]{"_display_name"},null,null,null)){
                if(cursor!=null&&cursor.moveToFirst())name=cursor.getString(0);
            }catch(Exception ignored){}
            return new String[]{s.toString(),""+count,name==null?"":name};
            }catch(Exception e){
                return new String[]{"",e.getMessage()==null?"Файл недоступен":e.getMessage()};
            }
        },x->{if(job!=generation||x==null)return;
            if(x[0].isEmpty()){info.setText("Не удалось прочитать образ • "+x[1]);return;}
            imageName=x[2];hash=x[0];length=Long.parseLong(x[1]);info.setText(length+" байт\n"+hash);info.setTextIsSelectable(true);});
    }
    static List<String> sums(String raw,String name)throws Exception{
        java.util.regex.Pattern gnu=java.util.regex.Pattern.compile("^([a-fA-F0-9]{64})(?:[ \\t]+\\*?(.+))?$");
        java.util.regex.Pattern bsd=java.util.regex.Pattern.compile("^SHA256 \\((.+)\\) = ([A-Fa-f0-9]{64})$");
        BufferedReader in=new BufferedReader(new StringReader(raw.replaceFirst("^\ufeff","")));
        List<String> found=new ArrayList<>();String line;int n=0;
        while((line=in.readLine())!=null){
            n++;if(line.length()>4096)continue;
            java.util.regex.Matcher a=gnu.matcher(line.trim()),b=bsd.matcher(line.trim());String value,file;
            if(a.matches()){value=a.group(1);file=a.group(2);}
            else if(b.matches()){value=b.group(2);file=b.group(1);}else continue;
            if(file==null||file.equals(name)||file.equals("./"+name))found.add(value+" • строка "+n+" • "+(file==null?"имя не указано":file));
            if(found.size()>100)throw new IOException("Слишком много совпадений");
        }return found;
    }
}
