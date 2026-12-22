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
    private SeekBar volume;
    private volatile int level=100;
    private volatile String viewerStatus="";
    private PeerPicture picture;
    private LinearLayout root;
    private Spinner rate;
    private CheckBox media,sound,resume,pointer;
    private boolean allowPointer;
    private boolean guestInvite,allowSound,allowMedia,allowResume;
    private int consentEpoch=-1;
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
        ru.tools.SystemBars.colors(getWindow(),0xfff2f6fb,0xfff2f6fb);
        ru.tools.SystemBars.lightIconsOnDark(getWindow(),false,false);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xfff2f6fb);
        root=ru.tools.Fields.body(this);root.setPadding(dp(20),dp(16),dp(20),dp(30));
        scroll.addView(root);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,i)->{android.graphics.Rect bounds=ru.tools.SystemBars.edges(i);v.setPadding(0,bounds.top,0,bounds.bottom);return i;});
        button("‹  Центр устройств",this::finish);
        root.addView(ru.tools.Fields.heading(this,"Два телефона • Wi-Fi"));
        root.addView(ru.tools.Fields.note(this,"Подключите оба телефона к одной сети. На первом покажите QR, на втором отсканируйте его. Передача начнётся после подтверждения Android. Защищённые окна скрыты. Для передачи звука оба телефона должны использовать версию 0.24 или новее. Микрофон не передаётся."));
        media=new CheckBox(ru.tools.Fields.light(this));media.setButtonTintList(android.content.res.ColorStateList.valueOf(0xff1564ce));media.setMinHeight(dp(48));media.setText("Разрешить пульт музыки и громкости");media.setTextColor(0xff214465);root.addView(media);
        sound=permissionBox("Звук приложений и игр • Android 10+");
        sound.setEnabled(Build.VERSION.SDK_INT>=29);
        pointer=permissionBox("Разрешить зрителю локальный указатель без передачи касаний");
        resume=permissionBox("Восстановить связь с тем же телефоном в течение 20 с");
        rate=ru.tools.Fields.spinner(this,new String[]{"Экономно","Обычно","Детально"},
            new String[]{"480 px · 5 кадров/с","720 px · 10 кадров/с","960 px · 15 кадров/с"});
        rate.setTag("cast-quality");rate.setPrompt("Качество трансляции");
        rate.setAdapter(new ArrayAdapter<String>(rate.getContext(),ru.atlas.one.R.layout.field_choice,
            new String[]{"480 px · 5 кадров/с","720 px · 10 кадров/с","960 px · 15 кадров/с"}));rate.setSelection(1);
        root.addView(ru.tools.Fields.choice("Максимум качества",rate),-1,-2);
        root.addView(ru.tools.Fields.note(this,"При задержках разрешение и частота кадров снизятся автоматически. Текущие параметры видны в разрешениях сеанса."));
        button("Проверить границы тестовым рисунком",()->host(true,true));
        button("Показать мой экран",()->host(false));
        button("Гостевой просмотр · 10 минут",()->host(true));
        root.addView(ru.tools.Fields.note(this,"Гость видит только экран. Звук, управление, буфер обмена, файлы и восстановление связи закрыты независимо от флажков выше."));
        button("Сканировать QR телефона",this::scan);
        button("Действующие разрешения сеанса",this::permissionsPanel);
        button("Завершить сеанс",()->{cancel();endSession();});
        state=ru.tools.Fields.note(this,"QR действует две минуты. Показывайте его только второму устройству.");root.addView(state);
        root.addView(ru.tools.Fields.note(this,"Громкость принимаемого звука • только на этом телефоне"));
        volume=new SeekBar(this);volume.setMax(100);volume.setProgress(level);volume.setMinimumHeight(dp(48));
        volume.setContentDescription("Громкость трансляции");
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar bar,int value,boolean user){level=value;}
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
        });root.addView(volume,-1,-2);
        picture=new PeerPicture(this);picture.setAdjustViewBounds(true);picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        root.addView(picture,-1,-2);
        remote=new LinearLayout(this);remote.setOrientation(LinearLayout.VERTICAL);root.addView(remote,-1,-2);
        remote.setVisibility(View.GONE);
        LinearLayout form=root;root=remote;
        button("Воспроизведение / пауза",()->control(1));
        button("Громче",()->control(2));button("Тише",()->control(3));root=form;
    }
    private void endSession(){
        CastService.Grant current=CastService.active;
        if(current!=null)current.end();
        close(CastService.waiting);CastService.waiting=null;
        close(CastService.invited);CastService.invited=null;
        stopService(new Intent(this,CastService.class));
        state.setText("Сеанс завершён. Для нового показа нужен новый QR и согласие владельца.");
    }
    private void permissionsPanel(){
        CastService.Grant current=CastService.active;
        if(current==null){
            if(showing)new ru.tools.FieldDialog(this).setTitle("Разрешения сеанса").setMessage(viewerStatus).setPositiveButton("Закрыть",null).show();
            else state.setText("Нет активной передачи экрана");
            return;
        }
        AlertDialog.Builder panel=new ru.tools.FieldDialog(this).setTitle("Разрешения сеанса").setMessage(current.description()+"\n\nОтключение экрана завершит сеанс. Вернуть разрешения можно только при новом подключении.")
            .setNegativeButton("Завершить",(d,n)->{if(current==CastService.active)endSession();});
        if(!current.guest)panel.setNeutralButton("Без звука",(d,n)->{current.revoke(true);state.setText(current.description());})
            .setPositiveButton("Без пульта",(d,n)->{current.revoke(false);state.setText(current.description());});
        panel.show();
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
    private static InetAddress address(LinkProperties lp){
        if(lp!=null)for(LinkAddress a:lp.getLinkAddresses())
            if(a.getAddress() instanceof Inet4Address&&a.getAddress().isSiteLocalAddress())return a.getAddress();
        return null;
    }
    private InetAddress local()throws Exception{
        ConnectivityManager cm=getSystemService(ConnectivityManager.class);
        // Passive callback also finds a local-only Wi-Fi connection while mobile data is default.
        ArrayBlockingQueue<InetAddress> result=new ArrayBlockingQueue<>(1);
        ConnectivityManager.NetworkCallback callback=new ConnectivityManager.NetworkCallback(){
            public void onLinkPropertiesChanged(Network network,LinkProperties properties){
                InetAddress ip=address(properties);
                if(ip!=null)result.offer(ip);
            }
        };
        NetworkRequest request=new NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN).build();
        cm.registerNetworkCallback(request,callback);
        try{
            InetAddress ip=result.poll(2,TimeUnit.SECONDS);
            if(ip!=null)return ip;
            throw new IOException("Нет локального IPv4 Wi-Fi");
        }finally{cm.unregisterNetworkCallback(callback);}
    }
    private CheckBox permissionBox(String label){
        CheckBox b=new CheckBox(ru.tools.Fields.light(this));b.setMinHeight(dp(48));
        b.setText(label);b.setTextColor(0xff214465);root.addView(b);return b;
    }
    static final class Invitation {
        private String token;
        private final long expires;
        Invitation(String token,long now){this.token=token;expires=now+120000;}
        synchronized boolean claim(String reply,long now){
            if(token==null||now>=expires||!token.equals(reply))return false;
            token=null;
            return true;
        }
    }
    static Bitmap chart(){
        Bitmap bitmap=Bitmap.createBitmap(480,720,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(bitmap);canvas.drawColor(0xff12223b);
        Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);brush.setStrokeWidth(5);brush.setStyle(Paint.Style.STROKE);
        brush.setColor(Color.WHITE);canvas.drawRect(4,4,476,716,brush);
        brush.setColor(0xffffcc33);canvas.drawRect(24,24,456,696,brush);canvas.drawCircle(240,300,165,brush);
        canvas.drawLine(240,80,240,520,brush);canvas.drawLine(60,300,420,300,brush);
        brush.setStyle(Paint.Style.FILL);brush.setTextSize(26);brush.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("Проверка границ",240,590,brush);canvas.drawText("480 × 720",240,638,brush);
        return bitmap;
    }
    private void testFrame(int id,SSLSocket peer){
        worker.execute(()->{
            try{
                Bitmap test=chart();ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                test.compress(Bitmap.CompressFormat.JPEG,92,bytes);
                runOnUiThread(()->{if(id==epoch){picture.setImageBitmap(test);state.setText("Только рисунок на 2 минуты. Для показа экрана создайте новый QR.");}});
                DataOutputStream out=new DataOutputStream(peer.getOutputStream());
                DataInputStream in=new DataInputStream(peer.getInputStream());
                out.writeBoolean(false);out.writeBoolean(false);out.writeUTF("");
                long deadline=SystemClock.elapsedRealtime()+120000;
                while(id==epoch&&SystemClock.elapsedRealtime()<deadline){
                    out.writeInt(bytes.size());bytes.writeTo(out);out.flush();bytes.reset();
                    in.readUnsignedByte();Thread.sleep(500);
                }
            }catch(Exception ignored){}finally{stopWaiting(id,"Проверка завершена. Для показа экрана нужен новый QR.");}
        });
    }
    private void host(boolean guest){host(guest,false);}
    private void host(boolean guest,boolean calibration){
        cancel();
        if(CastService.running||CastService.waiting!=null){state.setText("Сначала завершите текущую трансляцию");return;}
        if(!guest&&sound.isChecked()&&checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0){
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},62);return;
        }
        allowPointer=!guest&&pointer.isChecked();
        guestInvite=guest;allowMedia=!guest&&media.isChecked();allowSound=!guest&&sound.isChecked();allowResume=!guest&&resume.isChecked();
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
                Invitation invite=new Invitation(token,SystemClock.elapsedRealtime());
                SSLServerSocket ss=(SSLServerSocket)ssl.getServerSocketFactory().createServerSocket(0,1,ip);
                if(id!=epoch){close(ss);return;}
                {
                    listener=ss;
                    if(id!=epoch){close(ss);return;}ss.setSoTimeout(120000);
                    Bitmap bitmap=qr("ATLAS24|"+ip.getHostAddress()+"|"+ss.getLocalPort()+"|"+fingerprint((X509Certificate)ks.getCertificate(alias))+"|"+token);
                    runOnUiThread(()->{if(id==epoch){picture.setImageBitmap(bitmap);state.setText((guest?"Гостевой QR • ":"")+"Ожидаем второй телефон • 2 минуты");}});
                    SSLSocket peer=(SSLSocket)ss.accept();socket=peer;peer.setSoTimeout(10000);
                    if(id!=epoch){peer.close();close(ss);return;}
                    String reply=new DataInputStream(peer.getInputStream()).readUTF();
                    if(id!=epoch||!invite.claim(reply,SystemClock.elapsedRealtime()))throw new IOException();
                    // A retained listener only accepts a fresh ticket delivered over this socket.
                    if(!allowResume)close(ss);
                    runOnUiThread(()->{if(id!=epoch)return;
                        picture.setImageDrawable(null);
                        if(calibration){
                            new ru.tools.FieldDialog(this).setTitle("Отправить тестовый рисунок?")
                                .setMessage("Будут показаны только рамка, круг и текст. Экран и звук останутся закрыты.")
                                .setPositiveButton("Отправить",(dlg,n)->{if(id==epoch)testFrame(id,peer);})
                                .setNegativeButton("Отмена",(dlg,n)->cancel()).setOnCancelListener(dlg->cancel()).show();
                            return;
                        }
                        state.setText("Подключение ожидает вашего согласия");
                        new ru.tools.FieldDialog(this).setTitle(guest?"Гость на 10 минут?":"Показать экран?").setMessage(guest?
                            "Телефон "+peer.getInetAddress().getHostAddress()+" увидит только экран в течение 10 минут. Закройте личные данные. После отключения потребуется новый QR и ваше согласие.":
                            "Второй телефон "+peer.getInetAddress().getHostAddress()+" увидит экран. Закройте приложения с личными данными. Звук приложений "+(allowSound?"включён. ":"выключен. ")+(allowResume?"Повторное подключение до 20 с. ":"")+"Пульт музыки "+(allowMedia?"разрешён.":"отключён."))
                            .setPositiveButton("Продолжить",(dlg,k)->{if(id==epoch){consentEpoch=id;startActivityForResult(getSystemService(MediaProjectionManager.class).createScreenCaptureIntent(),59);}})
                            .setNegativeButton("Отмена",(dlg,k)->cancel()).setOnCancelListener(dlg->cancel()).show();
                    });
                }
            }catch(Exception e){stopWaiting(id,"Связь не установлена. Проверьте Wi-Fi и создайте новый QR.");}
        });
    }
    protected void onActivityResult(int r,int result,Intent data){
        super.onActivityResult(r,result,data);
        if(r!=59||consentEpoch!=epoch)return;
        consentEpoch=-1;
        if(result!=RESULT_OK||data==null||socket==null){cancel();state.setText("Показ отменён");return;}
        if(CastService.running||CastService.waiting!=null){
            cancel();state.setText("Другая трансляция уже запущена");return;
        }
        if(allowResume)CastService.invited=listener;
        else close(listener);
        listener=null;
        CastService.waiting=socket;socket=null;
        try{startForegroundService(new Intent(this,CastService.class).putExtra("grant",data).putExtra("guest",guestInvite).putExtra("pointer",allowPointer).putExtra("sound",allowSound).putExtra("mode",rate.getSelectedItemPosition()).putExtra("media",allowMedia));
            state.setText((guestInvite?"Только просмотр · 10 минут. ":"")+"Для показа откройте другой экран. Остановить можно через уведомление или здесь.");}
        catch(RuntimeException ex){close(CastService.invited);CastService.invited=null;close(CastService.waiting);CastService.waiting=null;state.setText("Система не разрешила показ");}
    }
    private void scan(){
        cancel();
        if(checkSelfPermission(android.Manifest.permission.CAMERA)!=0){requestPermissions(new String[]{android.Manifest.permission.CAMERA},61);return;}
        scanner=new WifiScanner(this,"QR второго телефона",this::receive);scanner.show();
    }
    public void onRequestPermissionsResult(int r,String[] a,int[] b){super.onRequestPermissionsResult(r,a,b);if(r==61&&b.length>0&&b[0]==0)scan();
        if(r==62){if(b.length>0&&b[0]==0)host(false);else{sound.setChecked(false);state.setText("Разрешение не получено. Можно показать экран без звука.");}}}
    static String[] invite(String raw)throws Exception{
        String[] x=raw.split("[|]",-1);
        if(x.length!=5||(!x[0].equals("ATLAS15")&&!x[0].equals("ATLAS24"))||!x[1].matches("[0-9]{1,3}([.][0-9]{1,3}){3}")||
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
                boolean current=args[0].equals("ATLAS24");
                String ticket=args[4];
                long deadline=0;
                while(id==epoch){
                    if(deadline!=0 && SystemClock.elapsedRealtime()>=deadline)break;
                    try(SSLSocket s=(SSLSocket)ssl.getSocketFactory().createSocket()){
                        socket=s;
                        if(id!=epoch)return;
                        s.connect(new InetSocketAddress(args[1],Integer.parseInt(args[2])),4000);
                        s.setSoTimeout(deadline==0?90000:4000);s.startHandshake();
                        DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));
                        DataOutputStream out=new DataOutputStream(s.getOutputStream());out.writeUTF(ticket);out.flush();
                        boolean controls=in.readBoolean(),soundOn=current&&in.readBoolean();
                        ticket=current?in.readUTF():"";
                        if(ticket.length()!=0&&!ticket.matches("[0-9a-f]{48}"))throw new IOException();
                        deadline=0;s.setSoTimeout(10000);
                        play(id,controls,soundOn,in,out);
                        return;
                    }catch(IOException lost){
                        if(id!=epoch)return;
                        if(ticket.equals(args[4])||ticket.isEmpty())throw lost;
                        if(deadline==0)deadline=SystemClock.elapsedRealtime()+20000;
                        runOnUiThread(()->{if(id==epoch){picture.setImageDrawable(null);state.setText("Восстанавливаем связь…");}});
                        commands.clear();Thread.sleep(1100);
                    }
                }
                stopWaiting(id,"Связь прервана. Нужен новый QR.");
            }catch(Exception e){stopWaiting(id,"Показ завершён или соединение недоступно. Для нового сеанса нужен новый QR.");}
        });
    }
    private void play(int id,boolean controls,boolean soundOn,DataInputStream in,DataOutputStream out)throws Exception{
        android.media.AudioTrack audio=soundOn?PlaybackPipe.player():null;
        byte[] buffer=new byte[PlaybackPipe.MAX];
        byte[] jpeg=new byte[65536];
        BitmapFactory.Options opts=new BitmapFactory.Options();
        if(getSystemService(ActivityManager.class).isLowRamDevice())opts.inPreferredConfig=Bitmap.Config.RGB_565;
        PlaybackPipe.Rate rateMeter=new PlaybackPipe.Rate();
        int ceiling=0,rights=(controls?1:0)|(soundOn?2:0),previous=-1;
        boolean request=true;
        String dimensions="";
        showing=true;
        runOnUiThread(()->{if(id==epoch){
            remote.setVisibility(controls?View.VISIBLE:View.GONE);
            state.setText((controls?"Эфир • пульт музыки":"Эфир")+(audio!=null?" • со звуком":" • без звука"));
        }});
        try{
            while(id==epoch){
                int n=soundOn?PlaybackPipe.read(in,buffer):0;
                int len=in.readInt();
                if(len==PlaybackPipe.METADATA){
                    ceiling=in.readUnsignedByte();rights=in.readUnsignedByte();len=in.readInt();
                }
                if(id!=epoch)return;
                boolean muted=(rights&2)==0;
                if(audio!=null){
                    if(muted&&previous!=rights)PlaybackPipe.flush(audio);
                    if(!muted){
                        if((previous&2)==0)audio.play();
                        audio.setVolume(level/100f);
                        if(n>0)audio.write(buffer,0,n,android.media.AudioTrack.WRITE_NON_BLOCKING);
                    }
                }
                previous=rights;
                if(len<0||len>4000000)throw new IOException();
                if(len>0){
                    if(jpeg.length<len)jpeg=new byte[len];
                    in.readFully(jpeg,0,len);
                    opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeByteArray(jpeg,0,len,opts);
                    if(opts.outHeight<=0||opts.outWidth<=0||opts.outWidth>1200||opts.outHeight>1200)throw new IOException();
                    opts.inJustDecodeBounds=false;
                    dimensions=opts.outWidth+" × "+opts.outHeight;
                    Bitmap frame=BitmapFactory.decodeByteArray(jpeg,0,len,opts);
                    if(frame==null)throw new IOException();
                    CountDownLatch ui=new CountDownLatch(1);
                    runOnUiThread(()->{if(id==epoch)picture.setImageBitmap(frame);ui.countDown();});
                    if(!ui.await(3,TimeUnit.SECONDS))throw new IOException();
                }
                boolean canControl=controls&&(rights&1)!=0,hidden=(rights&4)!=0,canPoint=(rights&8)!=0;
                String measured=rateMeter.sample(SystemClock.elapsedRealtime(),len>0&&!hidden);
                String label=hidden?"Приватная пауза • экран скрыт, звук и пульт выключены":
                    "Экран • "+dimensions+(ceiling>0?" • до "+ceiling+" кадр/с":"")+" • "+measured+
                    "\nЗвук • "+(muted?"выключен":audio==null?"недоступен":"разрешён")+
                    " • Пульт • "+(canControl?"разрешён":"выключен")+(canPoint?" • Указатель • коснитесь кадра":"");
                if(!label.equals(viewerStatus)){
                    viewerStatus=label;
                    runOnUiThread(()->{if(id==epoch){
                        picture.pointer(canPoint&&!hidden);state.setText(label);remote.setVisibility(canControl?View.VISIBLE:View.GONE);
                        if(hidden)picture.setImageDrawable(null);
                    }});
                }
                Integer cmd=request?null:commands.poll();
                out.writeByte(request?PlaybackPipe.REQUEST_METADATA:cmd==null||!canControl?0:cmd);request=false;out.flush();
            }
        }finally{
            showing=false;viewerStatus="";commands.clear();
            java.util.Arrays.fill(buffer,(byte)0);
            if(audio!=null){try{PlaybackPipe.flush(audio);}finally{audio.release();}}
            runOnUiThread(()->{if(id==epoch){picture.pointer(false);picture.setImageDrawable(null);remote.setVisibility(View.GONE);}});
        }
    }
    static void close(Closeable c){try{if(c!=null)c.close();}catch(IOException ignored){}}
    void cancel(){if(remote!=null)remote.setVisibility(View.GONE);epoch++;showing=false;commands.clear();close(listener);close(socket);listener=null;socket=null;picture.pointer(false);picture.setImageDrawable(null);}
    protected void onDestroy(){cancel();if(scanner!=null)scanner.close();worker.shutdownNow();super.onDestroy();}
}
