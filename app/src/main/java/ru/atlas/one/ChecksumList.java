package ru.atlas.one;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class ChecksumList {
    static String valid(String name)throws IOException{
        if(name.indexOf('\uFFFD')>=0||name.matches("^[a-zA-Z]:.*"))throw new IOException("Неверный путь");
        for(String piece:name.split("/",-1))
            if(piece.trim().isEmpty()||piece.equals(".")||piece.equals("..")||piece.matches("(?s).*[\\\\/\\p{Cntrl}].*"))
                throw new IOException("Недопустимое имя");
        return name;
    }
    static Map<String,String> read(InputStream in)throws IOException{
        if(in==null)throw new IOException("Нет доступа к списку");
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        byte[] block=new byte[8192];
        for(int n;(n=in.read(block))!=-1;){
            if(n+buf.size()>4*1024*1024)throw new IOException("Список больше 4 МиБ");
            buf.write(block,0,n);
        }
        BufferedReader lines=new BufferedReader(new StringReader(new String(buf.toByteArray(),StandardCharsets.UTF_8).replaceFirst("^\uFEFF","")));
        Map<String,String> result=new TreeMap<>();
        Map<String,Integer> first=new HashMap<>();
        String row;int line=0;
        while((row=lines.readLine())!=null){
            line++;
            if(row.trim().isEmpty()||row.trim().startsWith("#"))continue;
            try{
                if(row.length()<67||!row.substring(0,64).matches("[A-Fa-f0-9]{64}")||
                        row.charAt(64)!=' '||" *".indexOf(row.charAt(65))<0)throw new IOException("Ожидается формат SHA256SUMS");
                String name=valid(row.substring(row.startsWith("./",66)?68:66));
                String digest=row.substring(0,64).toLowerCase(Locale.ROOT);
                if(first.containsKey(name)){
                    String problem=digest.equals(result.get(name))?"Повтор имени":"Конфликт SHA-256";
                    throw new IOException(problem+" • "+name+" • первая строка "+first.get(name));
                }
                if(result.size()>=10000)throw new IOException("Более 10 000 файлов");
                first.put(name,line);result.put(name,digest);
            }catch(IOException bad){
                throw new IOException("Строка "+line+" • принято "+result.size()+" • "+bad.getMessage(),bad);
            }
        }
        if(result.isEmpty())throw new IOException("Список пуст");
        return result;
    }
    static byte[] export(Map<String,String> snapshot)throws IOException{
        if(snapshot.isEmpty())throw new IOException("Нет файлов для ведомости");
        StringBuilder rows=new StringBuilder();
        for(Map.Entry<String,String> e:snapshot.entrySet()){
            String value=e.getValue();
            String digest=value.substring(value.lastIndexOf(' ')+1);
            if(!digest.matches("[a-fA-F0-9]{64}"))throw new IOException("Нет суммы • "+e.getKey());
            rows.append(digest.toLowerCase(Locale.ROOT)).append("  ").append(valid(e.getKey())).append('\n');
        }
        byte[] body=rows.toString().getBytes(StandardCharsets.UTF_8);
        if(body.length>4*1024*1024)throw new IOException("Список больше 4 МиБ");
        return body;
    }
}
