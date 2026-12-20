package ru.atlas;
import android.app.*;
import android.content.*;
import android.net.*;
import android.graphics.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.*;
class Lan {
    ServerSocket control,data;Socket client,transfer;
    volatile boolean closed;
    File src;InetAddress ip;
    String token=UUID.randomUUID().toString().replace("-","");
    static void start(FilesActivity h,File f,boolean ftp){
        h.confirm("Передать "+f.getName()+"?","Только доверенная Wi-Fi сеть. Передача без шифрования. Закрытие окна остановит сервер.","Открыть доступ",()->{
            Lan l=new Lan();l.src=f;
            try{
                ConnectivityManager cm=h.getSystemService(ConnectivityManager.class);
                for(android.net.Network n:ru.tools.Platform.snapshot(cm)){
                    NetworkCapabilities caps=cm.getNetworkCapabilities(n);LinkProperties props=cm.getLinkProperties(n);
                    if(caps!=null&&props!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                        for(LinkAddress a:props.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())l.ip=a.getAddress();
                }
                if(l.ip==null)throw new IOException("Подключитесь к Wi-Fi");
                l.control=new ServerSocket(0,2,l.ip);
                String address=l.ip.getHostAddress()+":"+l.control.getLocalPort();
                AlertDialog.Builder dialog=new ru.tools.FieldDialog(h).setTitle(f.getName()).setNegativeButton("Остановить",null);
                if(ftp)dialog.setMessage("ftp://"+address+"\nПассивный режим • логин atlas\nПароль "+l.token+"\nФайл download.bin");
                else{
                    String url="http://"+address+"/"+l.token;
                    com.google.zxing.common.BitMatrix m=new QRCodeWriter().encode(url,BarcodeFormat.QR_CODE,512,512);
                    Bitmap bitmap=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888);
                    for(int y=0;y<512;y++)for(int x=0;x<512;x++)bitmap.setPixel(x,y,m.get(x,y)?Color.BLACK:Color.WHITE);
                    ImageView view=new ImageView(h);view.setImageBitmap(bitmap);view.setAdjustViewBounds(true);dialog.setView(view).setMessage(url);
                }
                AlertDialog d=dialog.show();d.setOnDismissListener(v->l.stop());h.getWindow().getDecorView().postDelayed(()->{l.stop();if(d.isShowing())d.dismiss();},600000);
                new Thread(()->l.loop(ftp)).start();
            }catch(Exception e){l.stop();h.error(e);}
        });
    }
    void stop(){
        closed=true;for(Closeable c:new Closeable[]{control,client,data,transfer})if(c!=null)try{c.close();}catch(IOException ignored){}
    }
    void loop(boolean ftp){
        while(!closed)try(Socket s=control.accept()){
            client=s;if(closed)return;s.setSoTimeout(15000);
            BufferedReader r=new BufferedReader(new InputStreamReader(s.getInputStream(),"US-ASCII"),1024);
            PrintWriter w=new PrintWriter(s.getOutputStream(),true);
            if(!ftp){
                if(("GET /"+token+" HTTP/1.1").equals(line(r))){
                    while(!line(r).isEmpty()){}
                    w.print("HTTP/1.1 200 OK\r\nConnection: close\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=download.bin\r\nContent-Length: "+src.length()+"\r\n\r\n");w.flush();send(s);
                }
            }else serve(s,r,w);
        }catch(IOException ignored){}finally{if(data!=null)try{data.close();}catch(IOException ignored){}}
    }
    String line(Reader r)throws IOException{
        StringBuilder b=new StringBuilder();
        while(b.length()<1024){int c=r.read();if(c<0)throw new EOFException();if(c==10)return b.toString();if(c!=13)b.append((char)c);}throw new IOException();
    }
    void send(Socket socket)throws IOException{
        if(closed||!src.isFile())throw new IOException();Ops.regular(src);
        try(InputStream in=new FileInputStream(src)){Ops.pipe(in,socket.getOutputStream(),Long.MAX_VALUE);}
    }
    void serve(Socket s,Reader r,PrintWriter w)throws IOException{
        boolean user=false,ok=false;w.println("220 Atlas\r");
        while(!closed){
            String cmd=line(r),verb=cmd.split(" ",2)[0];
            if(verb.equals("QUIT")){w.println("221 Bye\r");return;}
            if(verb.equals("USER")){user=cmd.equals("USER atlas");ok=false;w.println("331 Password\r");}
            else if(verb.equals("PASS")){ok=user&&cmd.equals("PASS "+token);w.println(ok?"230 OK\r":"530 Denied\r");}
            else if(!ok)w.println("530 Login\r");
            else if(verb.equals("PWD"))w.println("257 \"/\"\r");
            else if(verb.equals("SYST"))w.println("215 UNIX Type: L8\r");
            else if(verb.equals("TYPE")||cmd.equals("CWD /"))w.println("200 OK\r");
            else if(verb.equals("SIZE"))w.println("213 "+src.length()+"\r");
            else if(verb.equals("PASV")||verb.equals("EPSV")){
                if(data!=null)data.close();data=new ServerSocket(0,1,ip);data.setSoTimeout(12000);int p=data.getLocalPort();
                w.println(verb.equals("PASV")?"227 ("+ip.getHostAddress().replace('.',',')+","+p/256+","+p%256+")\r":"229 (|||"+p+"|)\r");
            }else if(data!=null&&(verb.equals("LIST")||cmd.equals("RETR download.bin")||cmd.equals("RETR /download.bin"))){
                w.println("150 Data\r");
                try(Socket t=data.accept()){transfer=t;if(!s.getInetAddress().equals(t.getInetAddress()))return;
                    if(verb.equals("LIST"))t.getOutputStream().write(("-r--r--r-- 1 atlas atlas "+src.length()+" Jan 01 00:00 download.bin\r\n").getBytes("US-ASCII"));else send(t);}
                data.close();data=null;w.println("226 OK\r");
            }else w.println("502 Unsupported\r");
        }
    }
}
