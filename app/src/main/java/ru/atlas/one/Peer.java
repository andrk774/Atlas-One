package ru.atlas.one;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.view.*;
import android.widget.*;
import android.media.projection.MediaProjectionManager;
import android.security.keystore.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** One manually paired peer, local Wi-Fi and a fresh invite, without a PC. */
public final class Peer extends Activity {
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private volatile SSLServerSocket listener;
    private volatile SSLSocket socket;

    private volatile int epoch;
    private volatile boolean showing;
    private LinearLayout remote;
    private WifiScanner scanner;
    private TextView state;
    private ImageView picture;
    private LinearLayout root;
    private Spinner rate;
    private CheckBox media;
    private final ArrayBlockingQueue<Integer> commands=new ArrayBlockingQueue<>(4);
    private int dp(int d){return (int)(d*getResources().getDisplayMetrics().density);}
    void button(String name,Runnable click){
        boolean primary=name.startsWith("Показать"),exit=name.startsWith("Завершить");
        TextView b=new TextView(this);b.setText(name);b.setTextSize(16);b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setTextColor(primary?0xffffffff:exit?0xffa03434:0xff144f9b);b.setPadding(dp(9),dp(12),dp(9),dp(12));
        b.setGravity(name.startsWith("‹")?Gravity.CENTER_VERTICAL:Gravity.CENTER);
        b.setMinHeight(dp(50));b.setFocusable(true);
        android.graphics.drawable.GradientDrawable box=new android.graphics.drawable.GradientDrawable();
        box.setColor(primary?0xff155fc5:Color.WHITE);box.setCornerRadius(dp(16));box.setStroke(dp(1),primary?0xff155fc5:0xffdae4ef);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x335e93dc),box,null));b.setOnClickListener(v->click.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);root.addView(b,lp);

    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setStatusBarColor(0xfff2f6fb);getWindow().setNavigationBarColor(0xfff2f6fb);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff2f6fb);
        root=ru.tools.Fields.body(this);root.setPadding(dp(20),dp(16),dp(20),dp(30));
        scroll.addView(root);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
        button("‹  Центр устройств",this::finish);
        root.addView(ru.tools.Fields.heading(this,"Два телефона • Wi-Fi"));
        root.addView(ru.tools.Fields.note(this,"Подключите оба телефона к одной сети. На первом покажите QR, на втором отсканируйте его. Передача начнётся после подтверждения Android. Защищённые окна скрыты, звук не передаётся."));
        media=new CheckBox(ru.tools.Fields.light(this));media.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff1564ce));media.setMinHeight(dp(48));media.setText("Разрешить пульт музыки и громкости");media.setTextColor(0xff214465);root.addView(media);
        rate=ru.tools.Fields.spinner(this,new String[]{"Экономно","Обычно","Детально"},
            new String[]{"480 px · 5 кадров/с","720 px · 10 кадров/с","960 px · 15 кадров/с"});
        rate.setTag("cast-quality");rate.setPrompt("Качество трансляции");
        rate.setAdapter(new ArrayAdapter<String>(rate.getContext(),ru.atlas.one.R.layout.field_choice,
            new String[]{"480 px · 5 кадров/с","720 px · 10 кадров/с","960 px · 15 кадров/с"}));rate.setSelection(1);
        root.addView(ru.tools.Fields.choice("Качество",rate),-1,-2);
        button("Показать мой экран",this::host);
        button("Сканировать QR телефона",this::scan);
        button("Завершить сеанс",()->{cancel();stopService(new Intent(this,CastService.class));state.setText("Сеанс завершён");});
        state=ru.tools.Fields.note(this,"QR действует две минуты. Показывайте его только второму устройству.");root.addView(state);
        picture=new ImageView(this);picture.setAdjustViewBounds(true);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(picture,-1,-2);
        remote=new LinearLayout(this);remote.setOrientation(LinearLayout.VERTICAL);root.addView(remote,-1,-2);
        remote.setVisibility(View.GONE);
        LinearLayout form=root;root=remote;
        button("Воспроизведение / пауза",()->control(1));
        button("Громче",()->control(2));button("Тише",()->control(3));root=form;
    }
    private void control(int c){if(!showing||!commands.offer(c))state.setText("Пульт доступен во время просмотра");}
    static String hex(byte[] raw){
        StringBuilder b=new StringBuilder();
        for(byte v:raw)b.append(String.format(java.util.Locale.US,"%02x",v&255));
        return b.toString();
    }
    static String fingerprint(X509Certificate c)throws Exception{return hex(MessageDigest.getInstance("SHA-256").digest(c.getEncoded()));}
    private static Bitmap qr(String msg)throws Exception{
        BitMatrix m=new QRCodeWriter().encode(msg,BarcodeFormat.QR_CODE,512,512);
        int[] rgb=new int[512*512];
        for(int y=0;y<512;y++)for(int x=0;x<512;x++)rgb[512*y+x]=m.get(x,y)?Color.BLACK:Color.WHITE;
        return Bitmap.createBitmap(rgb,512,512,Bitmap.Config.ARGB_8888);
    }
    private void stopWaiting(int id,String why){
        runOnUiThread(()->{if(id==epoch){cancel();state.setText(why);}});
    }
    private InetAddress local()throws Exception{
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        for(Network n:cm.getAllNetworks()){
            NetworkCapabilities caps=cm.getNetworkCapabilities(n);
            LinkProperties lp=cm.getLinkProperties(n);
            if(caps!=null&&caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&lp!=null)
                for(LinkAddress a:lp.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())return a.getAddress();
        }throw new IOException("Нет локального IPv4 Wi-Fi");
    }
    private void host(){
        cancel();
        if(CastService.running){state.setText("Сначала завершите текущую трансляцию");return;}
        final int id=epoch;state.setText("Создаём разовое приглашение…");
        worker.execute(()->{
            try{
                InetAddress ip=local();
                KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);
                String alias="atlas_peer_v1";
                if(!ks.containsAlias(alias)){
                    KeyPairGenerator g=KeyPairGenerator.getInstance("EC","AndroidKeyStore");
                    g.initialize(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(new java.security.spec.ECGenParameterSpec("secp256r1"))
                        .setDigests(KeyProperties.DIGEST_NONE,KeyProperties.DIGEST_SHA256,KeyProperties.DIGEST_SHA384,KeyProperties.DIGEST_SHA512).build());
                    g.generateKeyPair();
                }
                KeyManagerFactory km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());km.init(ks,null);
                X509KeyManager key=null;for(KeyManager k:km.getKeyManagers())if(k instanceof X509KeyManager)key=(X509KeyManager)k;
                final X509KeyManager kmgr=key;
                X509ExtendedKeyManager only=new X509ExtendedKeyManager(){
                    public String chooseServerAlias(String type,Principal[] a,Socket s){return type.startsWith("EC")?alias:null;}
                    public String[] getServerAliases(String type,Principal[] a){return new String[]{alias};}
                    public String[] getClientAliases(String t,Principal[] a){return null;}
                    public String chooseClientAlias(String[] t,Principal[] a,Socket s){return null;}
                    public PrivateKey getPrivateKey(String a){return kmgr.getPrivateKey(alias);}
                    public X509Certificate[] getCertificateChain(String a){return kmgr.getCertificateChain(alias);}
                };
                SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(new KeyManager[]{only},null,null);
                byte[] random=new byte[24];new SecureRandom().nextBytes(random);
                String token=hex(random);
                try(SSLServerSocket ss=(SSLServerSocket)ssl.getServerSocketFactory().createServerSocket(0,1,ip)){
                    if(id!=epoch)return;
                    listener=ss;ss.setSoTimeout(120000);
                    Bitmap bitmap=qr("ATLAS15|"+ip.getHostAddress()+"|"+ss.getLocalPort()+"|"+fingerprint((X509Certificate)ks.getCertificate(alias))+"|"+token);
                    runOnUiThread(()->{if(id==epoch){picture.setImageBitmap(bitmap);state.setText("Ожидаем второй телефон • 2 минуты");}});
                    SSLSocket peer=(SSLSocket)ss.accept();socket=peer;peer.setSoTimeout(10000);
                    if(id!=epoch){peer.close();return;}
                    String reply=new DataInputStream(peer.getInputStream()).readUTF();
                    if(!token.equals(reply))throw new IOException();
                    runOnUiThread(()->{if(id!=epoch)return;
                        picture.setImageDrawable(null);
                        state.setText("Подключение ожидает вашего согласия");
                        new ru.tools.FieldDialog(this).setTitle("Показать экран?").setMessage("Второй телефон "+peer.getInetAddress().getHostAddress()+" увидит экран. Закройте приложения с личными данными. Пульт музыки "+(media.isChecked()?"разрешён.":"отключён."))
                            .setPositiveButton("Продолжить",(dlg,k)->{if(id==epoch)startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),59);})
                            .setNegativeButton("Отмена",(dlg,k)->cancel()).setOnCancelListener(dlg->cancel()).show();
                    });
                }
            }catch(Exception e){stopWaiting(id,"Связь не установлена. Проверьте Wi-Fi и создайте новый QR.");}
        });
    }
    protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r!=59)return;
        if(result!=RESULT_OK||data==null||socket==null){cancel();state.setText("Показ отменён");return;}
        CastService.waiting=socket;socket=null;
        try{startForegroundService(new Intent(this,CastService.class).putExtra("grant",data).putExtra("mode",rate.getSelectedItemPosition()).putExtra("media",media.isChecked()));
            state.setText("Для показа откройте другой экран. Остановить можно через уведомление или здесь.");}
        catch(RuntimeException ex){close(CastService.waiting);CastService.waiting=null;state.setText("Система не разрешила показ");}
    }
    private void scan(){
        cancel();
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){requestPermissions(new String[]{android.Manifest.permission.CAMERA},61);return;}
        scanner=new WifiScanner(this,"QR второго телефона",this::receive);scanner.show();
    }
    public void onRequestPermissionsResult(int r,String[] a,int[] b){super.onRequestPermissionsResult(r,a,b);if(r==61&&b.length>0&&b[0]==0)scan();}
    static String[] invite(String raw)throws Exception{
        String[] x=raw.split("[|]",-1);
        if(x.length!=5||!x[0].equals("ATLAS15")||!x[1].matches("[0-9]{1,3}([.][0-9]{1,3}){3}")||
            !x[2].matches("[0-9]{1,5}")||Integer.parseInt(x[2])>65535||Integer.parseInt(x[2])<1||
            !x[3].matches("[0-9a-f]{64}")||!x[4].matches("[0-9a-f]{48}"))throw new IOException();
        for(String v:x[1].split("[.]"))if(Integer.parseInt(v)>255)throw new IOException();
        if(!InetAddress.getByName(x[1]).isSiteLocalAddress())throw new IOException();
        return x;
    }
    private void receive(String msg){
        final int id=epoch;state.setText("Подключаемся по Wi-Fi…");
        worker.execute(()->{
            try{
                String[] args=invite(msg);local();
                X509TrustManager pin=new X509TrustManager(){
                    public X509Certificate[] getAcceptedIssuers(){return new X509Certificate[0];}
                    public void checkClientTrusted(X509Certificate[] c,String a)throws CertificateException{throw new CertificateException();}
                    public void checkServerTrusted(X509Certificate[] chain,String a)throws CertificateException{
                        try{if(fingerprint(chain[0]).equals(args[3]))return;}catch(Exception ignored){}
                        throw new CertificateException();
                    }
                };
                SSLContext ssl=SSLContext.getInstance("TLS");ssl.init(null,new TrustManager[]{pin},null);
                try(SSLSocket s=(SSLSocket)ssl.getSocketFactory().createSocket()){
                    if(id!=epoch)return;
                    socket=s;s.connect(new InetSocketAddress(args[1],Integer.parseInt(args[2])),8000);
                    s.setSoTimeout(90000);s.startHandshake();DataInputStream in=new DataInputStream(s.getInputStream());
                    DataOutputStream out=new DataOutputStream(s.getOutputStream());out.writeUTF(args[4]);out.flush();
                    boolean controls=in.readBoolean();s.setSoTimeout(12000);showing=true;
                    runOnUiThread(()->{if(id==epoch){remote.setVisibility(controls?View.VISIBLE:View.GONE);state.setText(controls?"Эфир • пульт музыки доступен":"Эфир • только просмотр");}});
                    while(id==epoch){
                        int len=in.readInt();if(len<0||len>4000000)throw new IOException();
                        if(len>0){
                            byte[] data=new byte[len];in.readFully(data);
                            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                            BitmapFactory.decodeByteArray(data,0,len,opts);
                            if(opts.outHeight<=0||opts.outWidth<=0||opts.outWidth>1200||opts.outHeight>1200)throw new IOException();
                            Bitmap frame=BitmapFactory.decodeByteArray(data,0,len);
                            CountDownLatch ui=new CountDownLatch(1);
                            runOnUiThread(()->{if(id==epoch)picture.setImageBitmap(frame);ui.countDown();});
                            if(!ui.await(3,TimeUnit.SECONDS))break;
                        }
                        Integer cmd=commands.poll();out.writeByte(cmd==null||!controls?0:cmd);out.flush();
                    }
                }
            }catch(Exception e){stopWaiting(id,"Показ завершён или соединение недоступно. Для нового сеанса нужен новый QR.");}
        });
    }
    static void close(Closeable c){try{if(c!=null)c.close();}catch(IOException ignored){}}
    void cancel(){if(remote!=null)remote.setVisibility(View.GONE);epoch++;showing=false;commands.clear();close(listener);close(socket);listener=null;socket=null;picture.setImageDrawable(null);}
    protected void onDestroy(){cancel();if(scanner!=null)scanner.close();worker.shutdownNow();super.onDestroy();}
}
