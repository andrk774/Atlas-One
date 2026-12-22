package ru.reliz;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
public final class Assets extends ContentProvider {
    public boolean onCreate(){return true;}
    public String getType(Uri u){return "application/vnd.android.package-archive";}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    static final long TTL=86400000L;
    File file(Uri u){
        List<String> p=u.getPathSegments();
        if(p.size()!=2||!p.get(0).matches("[a-f0-9-]{36}"))throw new IllegalArgumentException();
        File f=new File(getContext().getCacheDir(),p.get(0)+".apk");
        if(!f.isFile()||System.currentTimeMillis()-f.lastModified()>TTL)throw new IllegalArgumentException("Истёк срок копии");
        return f;
    }
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] projection,String s,String[] a,String order){
        File f=file(u);MatrixCursor c=new MatrixCursor(new String[]{"_display_name","_size"});
        c.addRow(new Object[]{u.getLastPathSegment(),f.length()});return c;
    }
    static boolean allowed(URL u){
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)
            &&(h.equals("github.com")||h.equals("gitlab.com")||h.endsWith(".githubusercontent.com"));
    }
    static Uri download(Context c,String url,String sha,long size,String name)throws Exception{
        URL endpoint=new URL(url);
        // Never retain a signed redirect or a URL carrying login parameters for history.
        ru.tools.Downloads.Retry retry=allowed(endpoint)&&endpoint.getQuery()==null&&endpoint.getRef()==null?
            host->ru.tools.Downloads.repeat(host,()->download(host.getApplicationContext(),url,sha,size,name)):null;
        return ru.tools.Downloads.run("HTTPS","Кэш релизов / "+name,url,size,retry,()->fetch(c,url,sha,size,name));
    }
    private static Uri fetch(Context c,String url,String sha,long size,String name)throws Exception{
        File dir=c.getCacheDir();File[] stale=dir.listFiles();
        if(stale!=null)for(File f:stale)if(f.getName().matches("[a-f0-9-]{36}\\.(apk|part)")&&System.currentTimeMillis()-f.lastModified()>TTL)f.delete();
        String id=UUID.randomUUID().toString();File part=new File(dir,id+".part"),target=new File(dir,id+".apk");
        URL dest=new URL(url);
        for(int i=0;i<6;i++){
            if(!allowed(dest))throw new IOException("Внешний источник недоступен для встроенной загрузки");
            HttpURLConnection h=(HttpURLConnection)dest.openConnection();
            h.setInstanceFollowRedirects(false);h.setConnectTimeout(9000);h.setReadTimeout(20000);h.setRequestProperty("Accept-Encoding","identity");
            try{
                int status=h.getResponseCode();
                if(status>=300&&status<400){dest=new URL(dest,h.getHeaderField("Location"));continue;}
                if(status!=200)throw new IOException("HTTP "+status);
                long total=0,len=h.getContentLengthLong(),max=Math.min(1L<<30,dir.getUsableSpace()/2-16777216L);
                if(len>max||size>max)throw new IOException("Мало места или APK больше 1 ГиБ");
                if(len<0&&size<0&&sha.isEmpty())throw new IOException("Неизвестны размер и сумма файла");
                ru.tools.Downloads.progress(0,len>=0?len:size);
                MessageDigest digest=MessageDigest.getInstance("SHA-256");
                try(InputStream in=ru.tools.Downloads.track(h.getInputStream());OutputStream out=new FileOutputStream(part)){
                    byte[] buf=new byte[65536];int n;
                    while((n=in.read(buf))>=0){
                        if((total+=n)>max)throw new IOException("Недостаточно места");
                        digest.update(buf,0,n);out.write(buf,0,n);
                    }
                }
                if(total==0||(size>=0&&size!=total)||(len>=0&&len!=total))throw new IOException("Неполная загрузка");
                StringBuilder actual=new StringBuilder();for(byte b:digest.digest())actual.append(String.format(Locale.ROOT,"%02x",b&255));
                if(!sha.isEmpty()&&!sha.equalsIgnoreCase(actual.toString()))throw new IOException("SHA-256 не совпадает");
                ru.tools.Downloads.commitFile();
                if(!part.renameTo(target))throw new IOException("Ошибка записи");
                try{ApkCompatibility.validate(target,c);}catch(Exception ex){target.delete();throw ex;}
                return Uri.parse("content://ru.atlas.one.assets").buildUpon().appendPath(id).appendPath(name).build();
            }finally{h.disconnect();if(part.exists())part.delete();}
        }
        throw new IOException("Слишком много перенаправлений");
    }
}
