package ru.torrent;

import ru.atlas.one.Limits;

import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.net.*;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;

/** Local queue only. No file access, additions, deletion, seeding or device commands. */
final class Nearby implements Tools.Connection {
    static final class Wifi {
        final Network network;
        final InetAddress ip;
        final int prefix;
        Wifi(Torrents a)throws IOException{
            ConnectivityManager cm=a.getSystemService(ConnectivityManager.class);
            network=cm.getActiveNetwork();
            NetworkCapabilities caps=cm.getNetworkCapabilities(network);
            LinkProperties lp=cm.getLinkProperties(network);
            if(caps!=null&&lp!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    &&!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)){
                for(LinkAddress link:lp.getLinkAddresses()){
                    InetAddress addr=link.getAddress();
                    if(addr instanceof Inet4Address&&addr.isSiteLocalAddress()&&link.getPrefixLength()>=8){
                        ip=addr;prefix=link.getPrefixLength();return;
                    }
                }
            }
            throw new IOException("Подключите оба устройства к одной частной сети Wi-Fi с IPv4");
        }
        boolean local(InetAddress other){
            if(!(other instanceof Inet4Address)||!other.isSiteLocalAddress()||other.equals(ip))return false;
            byte[] x=ip.getAddress(),y=other.getAddress();
            for(int i=0;i<prefix;i++)if(((x[i/8]^y[i/8])&(128>>(i%8)))!=0)return false;
            return true;
        }
    }
    static final class Session implements Closeable {
        final Torrents a;
        final Handler timer=new Handler(Looper.getMainLooper());
        final Runnable expire=this::expire;
        void expire(){if(!closed)dialog.dismiss();}
        final Wifi wifi;
        final String key=Channel.key();
        final ServerSocket server;
        final Channel channel;
        final long end;
        final int minutes;
        volatile boolean closed;
        volatile Socket current;
        volatile InetAddress paired;
        AlertDialog dialog;
        TextView status;
        Session(Torrents a)throws Exception{
            this.a=a;wifi=new Wifi(a);channel=new Channel(key);
            long duration=Limits.sessionMs(a.policy.prefs);
            minutes=(int)(duration/60000L);
            end=SystemClock.elapsedRealtime()+duration;
            server=new ServerSocket(0,2,wifi.ip);server.setSoTimeout(2500);
        }
        void serve(){
            try{
                while(!closed&&SystemClock.elapsedRealtime()<end){
                    if(!wifi.network.equals(a.getSystemService(ConnectivityManager.class).getActiveNetwork()))break;
                    try(Socket s=server.accept()){
                        current=s;
                        if(closed||!wifi.local(s.getInetAddress())||paired!=null&&!paired.equals(s.getInetAddress()))continue;
                        s.setSoTimeout(3500);
                        DataOutputStream out=new DataOutputStream(s.getOutputStream());
                        byte[] nonce=Channel.random(24);out.write(nonce);out.flush();
                        String cmd=channel.read(new DataInputStream(s.getInputStream()),nonce,false);
                        if(paired==null)paired=s.getInetAddress();
                        FutureTask<String> task=new FutureTask<>(()->{
                            if(closed||SystemClock.elapsedRealtime()>=end||!a.alive()||!a.visible||!wifi.network.equals(new Wifi(a).network))return "closed";
                            status.setText("Подключено • "+paired.getHostAddress());
                            return process(a,cmd);
                        });
                        a.runOnUiThread(task);
                        String result;
                        try{result=task.get(3,TimeUnit.SECONDS);}finally{task.cancel(false);}
                        if(!closed)channel.send(out,nonce,true,result);
                    }catch(Exception ignored){/* Reject invalid or interrupted requests without returning any data. */}
                    finally{current=null;}
                }
            }catch(Exception ignored){}finally{close();a.runOnUiThread(()->dialog.dismiss());}
        }
        public void close(){
            closed=true;timer.removeCallbacks(expire);
            try{server.close();}catch(IOException ignored){}
            Socket s=current;if(s!=null)try{s.close();}catch(IOException ignored){}
        }
        void show(Tools t){
            LinearLayout g=t.form();
            String code=wifi.ip.getHostAddress()+":"+server.getLocalPort()+"/"+key;
            t.note(g,"Только для одного устройства в вашей сети. Код открывает доступ к названиям и прогрессу, паузе и запуску загрузок. Время сеанса — "+minutes+" мин. При уходе с экрана доступ закроется.");
            status=a.text("Ожидаем подключения",16,Tools.MINT);g.addView(status);a.gap(g,12);
            try{
                BitMatrix m=new QRCodeWriter().encode(code,BarcodeFormat.QR_CODE,384,384);
                int[] pixels=new int[384*384];
                for(int i=0;i<pixels.length;i++)pixels[i]=m.get(i%384,i/384)?0xff000000:0xffffffff;
                ImageView qr=new ImageView(a);qr.setImageBitmap(Bitmap.createBitmap(pixels,384,384,Bitmap.Config.ARGB_8888));
                qr.setContentDescription("Код временного доступа");g.addView(qr,-1,a.dp(190));a.gap(g,10);
            }catch(Exception ignored){}
            TextView v=a.text(code,16,Tools.WHITE);v.setTextIsSelectable(true);g.addView(v);
            dialog=new ru.tools.FieldDialog(a).setView(t.scroll(g)).setTitle("Доступ по Wi-Fi").setNegativeButton("Закрыть доступ",null).create();
            dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            dialog.setOnDismissListener(d->{close();if(a.host==this)a.host=null;});
            a.host=this;dialog.show();
            timer.postDelayed(expire,Math.max(0L,end-SystemClock.elapsedRealtime()));
            new Thread(this::serve,"atlas-queue-share").start();
        }
    }
    static String process(Torrents a,String cmd)throws Exception{
        if("list".equals(cmd)){
            JSONArray rows=new JSONArray();
            for(Jobs.Item j:a.jobs.list()){
                if(rows.length()==300)break;
                Transfer.Live l=Transfer.status(j.id);
                long have=l!=null?l.have:j.have,total=l!=null?l.total:j.total;
                String state=l!=null?l.info:a.policy.waiting(j.id)?"В расписании":j.done?"Готово":"Пауза";
                rows.put(new JSONArray().put(j.id).put(j.name).put(total<=0?0:(int)(have*100d/total)).put(state));
            }
            return rows.toString();
        }
        String[] action=cmd.split(" ",-1);
        if(action.length!=2||!Jobs.valid(action[1]))return "denied";
        Jobs.Item item=a.jobs.get(action[1]);
        if(item==null||!item.metadata||item.done)return "denied";
        if("pause".equals(action[0]))a.pause(item.id);
        else if("start".equals(action[0]))a.start(item.id,Transfer.START);
        else return "denied";
        return "ok";
    }
    static void host(Tools t){
        Torrents a=t.a;
        new ru.tools.FieldDialog(a).setTitle("Открыть доступ на "+Limits.SESSION.value(Limits.SESSION.read(a.policy.prefs))+"?")
            .setNeutralButton("Лимиты",(d,i)->a.limits())
            .setMessage("Первое устройство с кодом сможет видеть названия, запускать и приостанавливать существующие загрузки. Пользуйтесь только доверенной сетью.")
            .setNegativeButton("Отмена",null).setPositiveButton("Открыть",(d,i)->{
                try{Session s=new Session(a);try{s.show(t);}catch(Exception ex){s.close();throw ex;}}
                catch(Exception ex){a.toast("Нужна частная сеть Wi-Fi с адресом IPv4. Проверьте разрешения сети.");}
            }).show();
    }
    static void join(Tools t){
        LinearLayout g=t.form();
        t.note(g,"На другом устройстве откройте «Серверы» → «Открыть доступ». Введите код или скопируйте текст из QR через камеру. Подключение работает в одной сети Wi-Fi.");
        EditText input=t.edit(g,"Код доступа","","Адрес:порт/код",129);
        new ru.tools.FieldDialog(t.a).setTitle("Подключиться к «Атласу»").setView(t.scroll(g)).setPositiveButton("Подключить",(d,i)->{
            String code=Tools.val(input);input.setText("");
            t.a.task(()->{
                Nearby r=new Nearby(t.a,code);List<Remote.Row> rows=r.list();
                return (Runnable)()->t.panel(r,rows);
            },Runnable::run);
        }).setNegativeButton("Отмена",null).show();
    }
    final Torrents a;
    final Channel channel;
    final InetSocketAddress address;
    Nearby(Torrents a,String code)throws IOException{
        this.a=a;
        if(!code.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}:[0-9]{1,5}/[0-9a-f]{32}"))throw new IOException("Проверьте код подключения");
        String[] fields=code.split("[:/]");
        int port=Integer.parseInt(fields[1]);String[] pieces=fields[0].split("\\.");
        byte[] ip=new byte[4];for(int i=0;i<4;i++){
            int n=Integer.parseInt(pieces[i]);if(n>255)throw new IOException("Проверьте адрес");ip[i]=(byte)n;
        }
        if(port<1024||port>65535)throw new IOException("Проверьте порт");
        address=new InetSocketAddress(InetAddress.getByAddress(ip),port);channel=new Channel(fields[2]);
    }
    String request(String cmd)throws Exception{
        Wifi wifi=new Wifi(a);
        if(!wifi.local(address.getAddress()))throw new IOException("Устройство должно быть в той же сети Wi-Fi");
        try(Socket s=new Socket()){
            wifi.network.bindSocket(s);s.connect(address,4000);s.setSoTimeout(5500);
            DataInputStream in=new DataInputStream(s.getInputStream());byte[] challenge=new byte[24];in.readFully(challenge);
            channel.send(new DataOutputStream(s.getOutputStream()),challenge,false,cmd);
            return channel.read(in,challenge,true);
        }catch(Exception ex){throw new IOException("Проверьте код и сеть Wi-Fi. Возможно, доступ уже закрыт.");}
    }
    public String title(){return "Атлас • "+address.getAddress().getHostAddress();}
    public List<Remote.Row> list()throws Exception{
        JSONArray data=new JSONArray(request("list"));List<Remote.Row> rows=new ArrayList<>();
        for(int i=0;i<data.length()&&i<300;i++){
            JSONArray item=data.getJSONArray(i);Remote.Row row=new Remote.Row();
            row.id=item.getString(0);row.name=item.getString(1);row.progress=item.getInt(2);row.state=item.getString(3);
            if(Jobs.valid(row.id))rows.add(row);
        }
        return rows;
    }
    public void toggle(Remote.Row row,boolean resume)throws Exception{
        if(!"ok".equals(request((resume?"start ":"pause ")+row.id)))throw new IOException("Доступны только незавершённые загрузки");
    }
}
