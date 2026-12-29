package ru.atlas.one.net;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.*;
import android.os.*;
import android.system.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-initiated, single-app local VPN. Preparation and consent live in Analyzer. */
public final class MonitorService extends VpnService {
    static final String ACTIVE="atlas.analyzer.session",LIMIT="atlas.analyzer.limit";
    private static final String STOP="ru.atlas.one.net.STOP";
    private static final int NOTICE=4501,ALERT=4502;
    static volatile Trace live;
    static volatile boolean running;
    private static Request pending;
    private static final Handler retention=new Handler(Looper.getMainLooper());
    private static final Runnable purge=MonitorService::clear;
    static void clear(){
        if(running)return;
        retention.removeCallbacks(purge);
        Trace t=live;live=null;
        if(t!=null)t.erase();
    }
    private final AtomicBoolean cancelled=new AtomicBoolean();
    private volatile Relay relay;
    private volatile ParcelFileDescriptor iface;
    private volatile Thread worker;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable expiry=()->end("Истекли 30 минут");
    private volatile String result="Остановлено";
    private static final class Request {
        final String pkg,token=UUID.randomUUID().toString();
        final Rules rules;
        final boolean headers;
        Request(String pkg,Rules rules,boolean headers){this.pkg=pkg;this.rules=rules;this.headers=headers;}
    }
    static void channels(Context c){
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(ACTIVE,"Сеанс анализатора",NotificationManager.IMPORTANCE_LOW));
        nm.createNotificationChannel(new NotificationChannel(LIMIT,"Лимит трафика",NotificationManager.IMPORTANCE_DEFAULT));
    }
    static boolean enabled(Context c,String id){
        NotificationManager n=c.getSystemService(NotificationManager.class);
        return n.areNotificationsEnabled()&&n.getNotificationChannel(id).getImportance()!=NotificationManager.IMPORTANCE_NONE;
    }
    static boolean singleApp(Context ctx,String pkg){
        try{
            PackageManager pm=ctx.getPackageManager();
            ApplicationInfo app=pm.getApplicationInfo(pkg,0);
            String[] same=pm.getPackagesForUid(app.uid);
            return same!=null&&same.length==1&&pkg.equals(same[0])&&app.enabled&&app.uid>=10000
                    &&!pkg.equals(ctx.getPackageName())&&pm.getLaunchIntentForPackage(pkg)!=null;
        }catch(Exception bad){return false;}
    }
    static void begin(Context ctx,String pkg,Rules rules,boolean headers){
        if(running||!singleApp(ctx,pkg))throw new IllegalStateException("Недоступно");
        Request r=new Request(pkg,rules,headers);
        pending=r;
        try{ctx.startForegroundService(new Intent(ctx,MonitorService.class).setAction(r.token));}
        catch(RuntimeException e){pending=null;throw e;}
    }
    static Intent stopIntent(Context c){return new Intent(c,MonitorService.class).setAction(STOP);}
    private Notification notice(String channel,String title,String explanation,boolean ongoing){
        Notification.Builder b=new Notification.Builder(this,channel)
                .setSmallIcon(android.R.drawable.stat_notify_sync_noanim).setContentTitle(title)
                .setContentText(explanation).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOngoing(ongoing).setOnlyAlertOnce(true).setContentIntent(PendingIntent.getActivity(this,45,
                    new Intent(this,Analyzer.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),
                    PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        if(ongoing)b.addAction(new Notification.Action.Builder(null,"Остановить",
                PendingIntent.getService(this,46,stopIntent(this),PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?null:intent.getAction();
        if(STOP.equals(action)){end("Остановлено");if(worker==null)stopSelf();return START_NOT_STICKY;}
        Request r=pending;
        if(running||r==null||!r.token.equals(action)){if(worker==null)stopSelf();return START_NOT_STICKY;}
        pending=null;
        clear();Trace t=new Trace(r.pkg,r.headers,"Подключение…");live=t;
        try{
            channels(this);
            if(!enabled(this,ACTIVE)||r.rules.threshold>0&&!enabled(this,LIMIT)||!singleApp(this,r.pkg)||VpnService.prepare(this)!=null)
                throw new IllegalStateException();
            startForeground(NOTICE,notice(ACTIVE,"Сетевой анализатор",r.pkg,true));
            getSystemService(NotificationManager.class).cancel(ALERT);
            t.limit=r.rules.threshold;
            t.onLimit=()->{
                try{getSystemService(NotificationManager.class).notify(ALERT,notice(LIMIT,
                        "Достигнут лимит трафика",t.limit/1048576+" МиБ за сеанс. Наблюдение продолжается.",false));}
                catch(RuntimeException denied){t.error();}
            };
            running=true;
            worker=new Thread(()->capture(r,t),"Atlas-local-vpn");
            main.postDelayed(expiry,1800000);
            worker.start();
        }catch(RuntimeException error){
            t.state="Запуск отклонён. Проверьте VPN и уведомления";running=false;
            t.onLimit=null;stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
        }
        return START_NOT_STICKY;
    }
    private void capture(Request r,Trace trace){
        Thread reader=null;
        try{
            ConnectivityManager cm=getSystemService(ConnectivityManager.class);
            Network network=cm.getActiveNetwork();
            LinkProperties lp=network==null?null:cm.getLinkProperties(network);
            if(lp==null){result="Нет активной сети";return;}
            Builder b=new Builder().setSession("Атлас One · анализатор").setMtu(1500)
                    .addAddress("10.61.0.2",32).addAddress("fd7d:6161::2",128)
                    .addRoute("0.0.0.0",0).addRoute("::",0).setBlocking(false)
                    .addAllowedApplication(r.pkg);
            for(InetAddress dns:lp.getDnsServers())if(!dns.isLinkLocalAddress())b.addDnsServer(dns);
            if(cancelled.get())return;
            try(ParcelFileDescriptor device=b.establish()){
                if(device==null){result="Android не создал VPN";return;}
                iface=device;
                FileDescriptor fd=device.getFileDescriptor();
                try(Relay bridge=new Relay(new Relay.Endpoint(){
                    public boolean protect(Socket s){return MonitorService.this.protect(s);}
                    public boolean protect(DatagramSocket s){return MonitorService.this.protect(s);}
                    public void emit(byte[] packet)throws IOException{
                        try{if(Os.write(fd,packet,0,packet.length)!=packet.length)throw new IOException();}
                        catch(ErrnoException ex){throw new IOException(ex);}
                    }
                },r.rules,trace)){
                    relay=bridge;
                    if(cancelled.get())return;
                    trace.state="Идёт захват";
                    reader=new Thread(()->read(fd,bridge),"Atlas-tun");
                    reader.start();bridge.loop();
                }
            }
        }catch(Exception ex){
            if(!cancelled.get()){result="Ошибка VPN. Проверьте разрешение и сеть";trace.error();}
        }finally{
            cancelled.set(true);iface=null;relay=null;
            if(reader!=null)reader.interrupt();
            main.post(()->{
                main.removeCallbacks(expiry);trace.onLimit=null;trace.state=result;
                running=false;worker=null;
                stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();
                retention.postDelayed(purge,1800000);
            });
        }
    }
    private void read(FileDescriptor fd,Relay bridge){
        byte[] buf=new byte[32768];
        StructPollfd handle=new StructPollfd();handle.fd=fd;handle.events=(short)OsConstants.POLLIN;
        StructPollfd[] fds={handle};
        try{
            while(!cancelled.get()){
                if(Os.poll(fds,300)<=0)continue;
                if((handle.revents&OsConstants.POLLIN)==0)throw new IOException();
                try{
                    int n=Os.read(fd,buf,0,buf.length);
                    if(n<=0)throw new IOException();
                    bridge.offer(Arrays.copyOf(buf,n));
                }catch(ErrnoException e){if(e.errno!=OsConstants.EAGAIN)throw e;}
            }
        }catch(Exception stop){if(!cancelled.get()){Trace t=live;if(t!=null)t.error();end("Интерфейс отключён");}}
    }
    private void end(String status){
        if(!cancelled.compareAndSet(false,true))return;
        result=status;
        Relay active=relay;if(active!=null)active.stop();
        ParcelFileDescriptor fd=iface;
        if(fd!=null)try{fd.close();}catch(IOException ignored){}
    }
    @Override public void onRevoke(){end("Разрешение VPN отозвано");super.onRevoke();}
    @Override public void onDestroy(){main.removeCallbacks(expiry);end("Служба остановлена");super.onDestroy();}
}
