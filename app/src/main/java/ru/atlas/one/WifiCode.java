package ru.atlas.one;

import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.net.*;
import android.net.wifi.WifiNetworkSuggestion;
import android.provider.Settings;
import com.google.zxing.*;
import com.google.zxing.qrcode.*;
import com.google.zxing.common.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Only handles a WLAN supplied by its owner, via explicit form input or a chosen QR. */
final class WifiCode {
    final String ssid,security;
    final boolean hidden;
    private final String passphrase;

    WifiCode(String name,String type,String secret,boolean hide){
        if(name==null||name.trim().isEmpty()||name.getBytes(StandardCharsets.UTF_8).length>32
            ||name.matches("(?s).*\\p{Cntrl}.*"))throw new IllegalArgumentException("Название сети должно содержать от 1 до 32 байт.");
        if(!Arrays.asList("WPA","SAE","nopass").contains(type))
            throw new IllegalArgumentException("Поддерживаются WPA/WPA2 Personal, WPA3 Personal и открытые сети.");
        if(type.equals("nopass")){
            if(secret!=null&&!secret.isEmpty())throw new IllegalArgumentException("Открытая сеть не должна содержать пароль.");
            secret="";
        }else if(secret==null||secret.length()<8||secret.length()>63||secret.matches("(?s).*\\p{Cntrl}.*")){
            throw new IllegalArgumentException("Для защищённой сети введите от 8 до 63 символов.");
        }
        ssid=name;security=type;passphrase=secret;hidden=hide;
    }

    String description(){return security.equals("WPA")?"WPA / WPA2":security.equals("SAE")?"WPA3":"Открытая сеть";}
    private static String escape(String s){
        StringBuilder b=new StringBuilder();
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);if("\\;,:\"".indexOf(c)>=0)b.append('\\');b.append(c);
        }
        return b.toString();
    }
    private String payload(){
        return "WIFI:T:"+security+";S:"+escape(ssid)+";"+(security.equals("nopass")?"":"P:"+escape(passphrase)+";")+
            (hidden?"H:true;":"")+";";
    }
    static WifiCode parse(String raw){
        if(raw==null||raw.length()>2048||!raw.startsWith("WIFI:"))throw invalid();
        Map<String,String> fields=new HashMap<>();
        StringBuilder field=new StringBuilder();
        boolean escaped=false;
        for(int i=5;i<raw.length();i++){
            char ch=raw.charAt(i);
            if(escaped){field.append(ch);escaped=false;continue;}
            if(ch=='\\'){escaped=true;continue;}
            if(ch!=';'){field.append(ch);continue;}
            if(field.length()==0)continue;
            int k=field.indexOf(":");if(k<=0)throw invalid();
            String key=field.substring(0,k),value=field.substring(k+1);field.setLength(0);
            if(!Arrays.asList("T","S","P","H").contains(key)||fields.put(key,value)!=null)throw invalid();
        }
        if(escaped||field.length()!=0||!fields.containsKey("S"))throw invalid();
        String type=fields.getOrDefault("T","nopass");
        if(type.isEmpty()||type.equalsIgnoreCase("nopass"))type="nopass";
        if(type.equalsIgnoreCase("WPA2"))type="WPA";
        if(type.equalsIgnoreCase("WPA3"))type="SAE";
        String hidden=fields.getOrDefault("H","false");
        if(!hidden.equalsIgnoreCase("true")&&!hidden.equalsIgnoreCase("false"))throw invalid();
        return new WifiCode(fields.get("S"),type,fields.get("P"),Boolean.parseBoolean(hidden));
    }
    static IllegalArgumentException invalid(){return new IllegalArgumentException("Нужен QR-код Wi-Fi для домашней сети.");}
    Bitmap bitmap()throws WriterException{
        Map<EncodeHintType,Object> hints=new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET,"UTF-8");hints.put(EncodeHintType.MARGIN,4);
        BitMatrix code=new QRCodeWriter().encode(payload(),BarcodeFormat.QR_CODE,640,640,hints);
        int n=code.getWidth();int[] row=new int[n];
        Bitmap out=Bitmap.createBitmap(n,n,Bitmap.Config.RGB_565);
        for(int y=0;y<n;y++){
            for(int x=0;x<n;x++)row[x]=code.get(x,y)?Color.BLACK:Color.WHITE;
            out.setPixels(row,0,n,0,y,n,1);
        }
        return out;
    }
    static WifiCode decode(LuminanceSource source)throws ReaderException{
        BinaryBitmap bits=new BinaryBitmap(new HybridBinarizer(source));
        return parse(new QRCodeReader().decode(bits).getText());
    }
    static WifiCode decode(Bitmap bmp)throws ReaderException{
        int w=bmp.getWidth(),h=bmp.getHeight();
        int[] colors=new int[w*h];bmp.getPixels(colors,0,w,0,0,w,h);
        return decode(new RGBLuminanceSource(w,h,colors));
    }
    static WifiCode read(ContentResolver resolver,Uri uri)throws IOException,ReaderException{
        if(uri==null||!"content".equals(uri.getScheme()))throw invalid();
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream in=resolver.openInputStream(uri)){BitmapFactory.decodeStream(in,null,opts);}
        int max=Math.max(opts.outWidth,opts.outHeight);
        if(max<=0||max>32768)throw invalid();
        opts.inSampleSize=1;while(max/opts.inSampleSize>1536)opts.inSampleSize*=2;
        opts.inJustDecodeBounds=false;
        try(InputStream in=resolver.openInputStream(uri)){
            Bitmap bmp=BitmapFactory.decodeStream(in,null,opts);if(bmp==null)throw invalid();
            try{return decode(bmp);}finally{bmp.recycle();}
        }
    }

    // Keep API 30 types out of the activity's class signature on Android 8 and 9.
    static final class Android11 {
        static Intent add(Context context,WifiCode code){
            PackageManager pm=context.getPackageManager();
            Intent action=new Intent(Settings.ACTION_WIFI_ADD_NETWORKS);
            ResolveInfo target=pm.resolveActivity(action,PackageManager.MATCH_DEFAULT_ONLY|PackageManager.MATCH_SYSTEM_ONLY);
            if(target==null||target.activityInfo==null||
                (target.activityInfo.applicationInfo.flags&ApplicationInfo.FLAG_SYSTEM)==0)
                throw new ActivityNotFoundException();
            action.setComponent(new ComponentName(target.activityInfo.packageName,target.activityInfo.name));
            WifiNetworkSuggestion.Builder b=new WifiNetworkSuggestion.Builder().setSsid(code.ssid).setIsHiddenSsid(code.hidden);
            if("WPA".equals(code.security))b.setWpa2Passphrase(code.passphrase);
            if("SAE".equals(code.security))b.setWpa3Passphrase(code.passphrase);
            ArrayList<WifiNetworkSuggestion> suggestions=new ArrayList<>();
            suggestions.add(b.build());
            return action.putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST,suggestions);
        }
    }
}
