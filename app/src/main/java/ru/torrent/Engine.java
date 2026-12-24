package ru.torrent;

import org.libtorrent4j.*;
import org.libtorrent4j.swig.error_code;
import org.libtorrent4j.swig.settings_pack;
import org.libtorrent4j.swig.torrent_flags_t;
import java.io.*;
import java.nio.file.Files;
import java.util.*;

/** All native calls are made on the transfer worker. Parsing never starts a session. */
final class Engine implements AutoCloseable {
    static final int MAX_META=8*1024*1024;
    static final class Meta {
        final String id,name;
        final int files;
        final long bytes;
        final AddTorrentParams params;
        Meta(String id,String name,int files,long bytes,AddTorrentParams params){
            this.id=id;this.name=clean(name,id);this.files=files;this.bytes=bytes;this.params=params;
        }
    }
    static String clean(String name,String id){
        String label=name==null?"":name.replaceAll("[\\p{Cntrl}\\p{Cf}]"," ").trim();
        return label.isEmpty()?id.substring(0,12):label.substring(0,Math.min(140,label.length()));
    }
    static String key(InfoHash hashes)throws IOException{
        String id=hashes.hasV1()?hashes.getV1().toHex():hashes.hasV2()?hashes.swig().getV2().to_hex():"";
        id=id.toLowerCase(Locale.ROOT);
        if(!id.matches("[0-9a-f]{40}([0-9a-f]{24})?")||id.matches("0+"))throw new IOException("Неверный хеш раздачи");
        return id;
    }
    static Meta parse(String link,byte[] data)throws IOException{
        try{
            if(link!=null){
                link=link.trim();
                if(link.length()>16384||!link.startsWith("magnet:?")||link.matches("(?s).*\\p{Cntrl}.*"))
                    throw new IOException("Нужна ссылка magnet:?xt=…");
                AddTorrentParams p=AddTorrentParams.parseMagnetUri(link);
                String id=key(p.getInfoHashes());
                return new Meta(id,p.getName(),0,0,p);
            }
            if(data==null||data.length<8||data.length>MAX_META||data[0]!='d')
                throw new IOException("Выберите файл .torrent размером до 8 МБ");
            TorrentInfo ti=new TorrentInfo(data);
            validate(ti);
            AddTorrentParams p=new AddTorrentParams();p.setTorrentInfo(ti);
            return new Meta(key(ti.infoHashes()),ti.name(),ti.numFiles(),ti.sizeOnDisk(),p);
        }catch(RuntimeException e){throw new IOException("Не удалось прочитать раздачу. Проверьте ссылку или файл.",e);}
    }
    static void validate(TorrentInfo ti)throws IOException{
        if(ti==null||!ti.isValid()||ti.numFiles()<1||ti.numFiles()>50000||ti.sizeOnDisk()<=0)
            throw new IOException("Пустая или слишком большая опись раздачи");
        FileStorage store=ti.files();
        Set<String> paths=new HashSet<>();
        for(int i=0;i<ti.numFiles();i++){
            if(store.fileFlags(i).and_(FileStorage.FLAG_PAD_FILE).non_zero())continue;
            String path=store.filePath(i);
            if(store.fileAbsolutePath(i)||path.isEmpty()||path.startsWith("/")||path.indexOf('\\')>=0||
                    store.fileFlags(i).and_(FileStorage.FLAG_SYMLINK).non_zero()||!paths.add(path))
                throw new IOException("Неподдерживаемый путь или символическая ссылка в раздаче");
            for(String part:path.split("/",-1))if(part.isEmpty()||part.equals("..")||part.equals("."))
                throw new IOException("Некорректный путь в раздаче");
        }
    }
    static void space(File directory,long size,long already)throws IOException{
        if(size<0||size-Math.max(0L,already)>directory.getUsableSpace()-16*1024*1024L)
            throw new IOException("Недостаточно места для загрузки");
    }
    static SettingsPack defaults(){
        SettingsPack s=new SettingsPack();
        s.setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(),false);
        s.setBoolean(settings_pack.bool_types.enable_upnp.swigValue(),false);
        s.setBoolean(settings_pack.bool_types.ssrf_mitigation.swigValue(),true);
        s.setEnableLsd(false);s.setMaxMetadataSize(MAX_META);
        s.connectionsLimit(48);s.listenInterfaces("0.0.0.0:0,[::]:0");
        return s;
    }
    final Set<Integer> damaged=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Policy policy;
    private final MobileBudget.Counter traffic;
    Engine(){this(null);}
    Engine(Policy policy){
        this.policy=policy;
        traffic=policy==null?null:new MobileBudget.Counter(policy.prefs,policy.mobile());
    }
    TorrentStatus snapshot(){
        TorrentStatus status=handle.status(true);
        // Libtorrent posts session totals (including IP overhead) asynchronously.
        // The handle may be ahead of that snapshot, particularly on a short transfer.
        if(traffic!=null)traffic.sample(Math.max(status.totalDownload(),session.totalDownload()),
            Math.max(status.totalUpload(),session.totalUpload()),policy.mobile());
        return status;
    }
    private final SessionManager session=new SessionManager(false);
    private File path;
    private boolean pending;
    long cap;
    private long accounted;
    private String selection="";
    private boolean seedOnly;
    private boolean closed;
    volatile Selection layout;
    static String tracker(String raw){
        try{
            java.net.URI u=java.net.URI.create(raw);
            return u.getHost()==null?"трекер":u.getHost();
        }catch(Exception e){return "трекер";}
    }
    void checkSize()throws IOException{
        long wanted=layout.sum(selection);
        if(cap>0&&wanted>cap)throw new IOException("Объём превышает лимит задания или RSS");
    }
    String trackers(){
        StringBuilder s=new StringBuilder();List<AnnounceEntry> trackers=handle.trackers();
        for(AnnounceEntry a:trackers){
            if(s.length()>1000){s.append("…");break;}
            s.append("\n").append(tracker(a.url())).append(a.isVerified()?"  •  ответ получен":"  •  без подтверждения");
        }
        return "Трекеры  "+trackers.size()+s;
    }
    void limits(int down,int up){
        session.applySettings(new SettingsPack().downloadRateLimit(down).uploadRateLimit(up));
        handle.setDownloadLimit(down==0?-1:down);
        handle.setUploadLimit(up==0?-1:up);
    }
    synchronized boolean ready(int i)throws IOException{
        if(closed||handle==null||!handle.isValid())throw new IOException("Загрузка закрыта");
        return handle.havePiece(i);
    }
    synchronized void request(int i)throws IOException{
        if(!ready(i))handle.setPieceDeadline(i,100);
    }
    
    TorrentHandle handle;
    void start(Meta meta,File directory,SettingsPack cfg)throws IOException{
        start(meta,directory,cfg,"",false,false);
    }
    void start(Meta meta,File directory,SettingsPack cfg,String mask,boolean sequential,boolean seed)throws IOException{
        selection=mask;seedOnly=seed;
        if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Нет папки для загрузки");
        if(Files.isSymbolicLink(directory.toPath()))throw new IOException("Недоступная папка");
        path=directory;
        if(traffic!=null)traffic.job=meta.id;
        session.addListener(new AlertListener(){
            public int[] types(){return new int[]{org.libtorrent4j.alerts.AlertType.HASH_FAILED.swig()};}
            public void alert(org.libtorrent4j.alerts.Alert<?> event){
                if(event instanceof org.libtorrent4j.alerts.HashFailedAlert)
                    damaged.add(((org.libtorrent4j.alerts.HashFailedAlert)event).pieceIndex());
            }
        });
        session.start(new SessionParams(cfg));
        AddTorrentParams p=meta.params;
        pending=meta.files==0;
        torrent_flags_t flags=p.getFlags().and_(TorrentFlags.AUTO_MANAGED.or_(TorrentFlags.PAUSED).inv());
        // Keep magnets in metadata-only mode until the file layout has been checked.
        if(pending||seedOnly)flags=flags.or_(TorrentFlags.UPLOAD_MODE);
        if(sequential&&!seedOnly)flags=flags.or_(TorrentFlags.SEQUENTIAL_DOWNLOAD);
        if(!selection.isEmpty())p.filePriorities(Selection.priorities(selection));
        if(!pending){
            layout=new Selection(p.getTorrentInfo());checkSize();
        }
        p.setFlags(flags);p.setSavePath(directory.getAbsolutePath());
        error_code err=new error_code();
        handle=new TorrentHandle(session.swig().add_torrent(p.swig(),err));
        if(err.value()!=0||!handle.isValid())throw new IOException("Не удалось запустить раздачу");
        session.resume();handle.resume();
    }
    static String reason(boolean metadata,boolean checking,int peers,int seeds,long rate){
        if(!metadata)return "Поиск описания • проверьте magnet и трекеры";
        if(checking)return "Проверка частей • дождитесь сверки с диском";
        if(peers==0)return "Поиск участников • проверьте сеть и трекеры";
        if(seeds==0&&rate==0)return "Нет подключённых сидов • ожидаем доступные части";
        return rate==0?"Участники подключены • ожидаем данные":"Загрузка";
    }
    static final class Stats {
        final boolean done;
        final String name,caption;
        final long have,total,rate,up;
        final int peers,seeds,parts;
        Stats(TorrentStatus s,boolean checking){
            have=s.totalWantedDone();total=s.totalWanted();rate=s.downloadPayloadRate();
            seeds=s.numSeeds();parts=s.numPieces();up=s.uploadPayloadRate();peers=s.numPeers();name=s.name();
            done=s.hasMetadata()&&!checking&&total>0&&have>=total&&(s.isSeeding()||s.isFinished());
            caption=done?"Готово":reason(s.hasMetadata(),checking,peers,seeds,rate);
        }
    }
    Stats poll()throws IOException{
        TorrentStatus s=snapshot();
        if(s.errorCode().isError())throw new IOException("Ошибка раздачи или носителя. Код "+s.errorCode().getValue());
        boolean checking=s.state()==TorrentStatus.State.CHECKING_FILES||s.state()==TorrentStatus.State.CHECKING_RESUME_DATA;
        if(pending&&s.hasMetadata()){
            if(layout==null){layout=new Selection(handle.torrentFile());checkSize();}
            if(!selection.isEmpty()){
                Priority[] priorities=handle.filePriorities();
                if(priorities.length!=layout.count)return new Stats(s,true);
                for(Selection.Part f:layout.rows)if(Selection.wanted(selection,f.index)==(priorities[f.index]==Priority.IGNORE)){
                    handle.prioritizeFiles(Selection.priorities(selection));return new Stats(s,true);
                }
            }
            if(!checking){
                space(path,s.totalWanted(),s.totalWantedDone());
                if(!seedOnly)handle.unsetFlags(TorrentFlags.UPLOAD_MODE);pending=false;
            }
        }
        if(!checking&&!seedOnly&&s.hasMetadata()&&s.totalWanted()>0&&accounted==0){
            space(path,s.totalWanted(),s.totalWantedDone());accounted=s.totalWanted();
        }
        return new Stats(s,checking||pending);
    }
    @Override public synchronized void close(){
        closed=true;
        try{if(traffic!=null&&handle!=null&&handle.isValid())snapshot();}
        finally{session.stop();}
    }
}
