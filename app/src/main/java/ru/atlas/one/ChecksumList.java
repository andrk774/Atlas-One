package ru.atlas.one;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
final class ChecksumList {
    static Map<String,String> read(InputStream in)throws IOException{
        if(in==null)throw new IOException("Нет доступа к списку");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        byte[] block=new byte[8192];
        for(int n;(n=in.read(block))!=-1;){
            if(n+buf.size()>4*1024*1024)throw new IOException("Список больше 4 МиБ");
            buf.write(block,0,n);
        }
        String text=new String(buf.toByteArray(),StandardCharsets.UTF_8).replaceFirst("^\uFEFF","");
        Map<String,String> result=new TreeMap<>();
        for(String row:text.split("\\r?\\n")){
            if(row.isEmpty()||row.startsWith("#"))continue;
            if(row.length()<67||!row.substring(0,64).matches("[A-Fa-f0-9]{64}")||
                    row.charAt(64)!=' '||" *".indexOf(row.charAt(65))<0)throw new IOException("Ожидается формат SHA256SUMS");
            String name=row.substring(66);
            if(name.startsWith("./"))name=name.substring(2);
            for(String piece:name.split("/",-1))DocumentsPage.valid(piece);
            if(name.indexOf('\uFFFD')>=0||name.matches("^[a-zA-Z]:.*")||result.size()>=10000||
                result.put(name,row.substring(0,64).toLowerCase(Locale.ROOT))!=null)
                throw new IOException("Повтор имени, неверный путь или слишком длинный список");
        }
        if(result.isEmpty())throw new IOException("Список пуст");
        return result;
    }
}
