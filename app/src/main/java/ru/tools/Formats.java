package ru.tools;
import java.util.*;
public final class Formats {
    private static final Map<String,String> types=new HashMap<>();
    private static void add(String mime,String extensions){
        for(String s:extensions.split(" "))if(types.put(s,mime)!=null)throw new IllegalStateException(s);
    }
    static {
        add("audio/mpeg","mp3 mp2 mp1 mpa mpga mp2a mp3pro");
        add("audio/mp4","m4a m4b m4p m4r alac f4a f4b");
        add("audio/aac","aac adts adif loas latm");
        add("audio/flac","flac fla");
        add("audio/wav","wav wave bwf rf64 w64");
        add("audio/ogg","ogg oga spx");
        add("audio/opus","opus");
        add("audio/webm","weba");
        add("audio/x-matroska","mka");
        add("audio/x-ms-wma","wma");
        add("audio/amr","amr");
        add("audio/amr-wb","awb");
        add("audio/3gpp","3ga");
        add("audio/midi","mid midi kar rmi");
        add("audio/x-aiff","aiff aif aifc");
        add("audio/basic","au snd");
        add("audio/x-ape","ape mac");
        add("audio/x-wavpack","wv");
        add("audio/x-musepack","mpc mpp mpplus");
        add("audio/x-tta","tta");
        add("audio/x-tak","tak");
        add("audio/ac3","ac3 a52");
        add("audio/eac3","eac3 ec3");
        add("audio/vnd.dts","dts");
        add("audio/vnd.dts.hd","dtshd");
        add("audio/true-hd","thd truehd mlp");
        add("audio/x-dsd","dsf dff");
        add("audio/x-pn-realaudio","ra ram");
        add("audio/x-mod","mod xm it s3m mtm stm 669 med far okt amf ult umx");
        add("audio/x-caf","caf");
        add("audio/x-voc","voc");
        add("audio/x-shorten","shn");
        add("audio/x-atrac","aa3 oma at3");
        add("audio/x-adpcm","adpcm");
        add("video/mp4","mp4 m4v mp4v f4v ismv");
        add("video/quicktime","mov qt");
        add("video/x-matroska","mkv mk3d");
        add("video/webm","webm");
        add("video/x-msvideo","avi divx xvid");
        add("video/mp2t","ts mts m2ts m2t m2t2 trp tp tts tod");
        add("video/mpeg","mpeg mpg mpe m1v m2v mpv mpv2 mp2v vob vro evo");
        add("video/3gpp","3gp 3gpp");
        add("video/3gpp2","3g2 3gpp2");
        add("video/x-ms-wmv","wmv");
        add("video/x-ms-asf","asf");
        add("video/x-flv","flv");
        add("video/ogg","ogv ogm ogx");
        add("video/vnd.rn-realvideo","rm rmvb rv");
        add("video/x-mxf","mxf");
        add("video/dv","dv dif");
        add("video/h264","h264 264 avc");
        add("video/h265","h265 265 hevc");
        add("video/av1","av1 obu");
        add("video/x-motion-jpeg","mjpg mjpeg");
        add("video/x-ivf","ivf");
        add("video/x-yuv4mpeg","y4m");
        add("video/x-nut","nut");
        add("video/x-bink","bik bk2");
        add("video/x-ms-wtv","wtv dvr-ms");
        add("image/jpeg","jpg jpeg jpe jfif jif jfi mpo");
        add("image/png","png");
        add("image/apng","apng");
        add("image/webp","webp");
        add("image/gif","gif");
        add("image/bmp","bmp dib");
        add("image/heic","heic heics");
        add("image/heif","heif heifs hif");
        add("image/avif","avif avifs");
        add("image/jxl","jxl");
        add("image/tiff","tif tiff");
        add("image/svg+xml","svg");
        add("image/x-icon","ico cur");
        add("image/x-tga","tga targa");
        add("image/jp2","jp2 j2k j2c jpf jpx jpc");
        add("image/vnd.adobe.photoshop","psd psb");
        add("image/x-pcx","pcx");
        add("image/x-exr","exr");
        add("image/vnd.radiance","hdr rgbe");
        add("image/vnd-ms.dds","dds");
        add("image/x-portable-anymap","pnm pbm pgm ppm pam pfm");
        add("image/x-xbitmap","xbm");
        add("image/x-xpixmap","xpm");
        add("image/x-adobe-dng","dng");
        add("image/x-canon-cr2","cr2");
        add("image/x-canon-cr3","cr3");
        add("image/x-nikon-nef","nef");
        add("image/x-sony-arw","arw");
        add("image/x-raw","raw crw nrw sr2 srf orf rw2 raf pef ptx srw 3fr fff iiq rwl erf kdc dcr mrw x3f");
    }
    public static String ext(String name){
        int i=name.lastIndexOf('.');
        return i<0?"":name.substring(i+1).toLowerCase(Locale.ROOT);
    }
    public static String mime(String name){return types.getOrDefault(ext(name),"");}
    public static String category(String name){
        String t=mime(name);
        return t.startsWith("image/")?"Фото":t.startsWith("audio/")?"Музыка":t.startsWith("video/")?"Видео":null;
    }
}
