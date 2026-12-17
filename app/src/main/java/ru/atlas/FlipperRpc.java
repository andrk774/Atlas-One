package ru.atlas;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Length-delimited PB.Main from flipperdevices/flipperzero-protobuf.
 * One request at a time. The reader separately dispatches asynchronous GUI frames. */
final class FlipperRpc implements Closeable, FlipperStore {
    interface Link extends Closeable {
        InputStream input();
        void send(byte[] data)throws IOException;
        void close();
    }
    interface Display {void frame(byte[] pixels,int orientation);}
    static final class Packet {
        final ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        void var(long v){
            while((v&~127L)!=0){bytes.write((int)v&127|128);v>>>=7;}
            bytes.write((int)v);
        }
        Packet num(int id,long v){var(id<<3);var(v);return this;}
        Packet blob(int id,byte[] data){var(id<<3|2);var(data.length);bytes.write(data,0,data.length);return this;}
        Packet str(int id,String s){return blob(id,s.getBytes(UTF_8));}
        byte[] bytes(){return bytes.toByteArray();}
    }
    static final byte[] EMPTY={};
    static long var(InputStream in)throws IOException{
        long x=0;
        for(int shift=0;shift<64;shift+=7){
            int b=in.read();if(b<0)throw new EOFException("Связь прервана");
            if(shift==63&&b>1)throw bad();
            x|=(long)(b&127)<<shift;if(b<128)return x;
        }
        throw bad();
    }
    static IOException bad(){return new IOException("Неверный ответ Flipper");}
    static byte[] readBytes(InputStream in)throws IOException{
        long size=var(in);
        if(size<0||size>65536||in instanceof ByteArrayInputStream&&size>in.available())throw bad();
        byte[] b=new byte[(int)size];new DataInputStream(in).readFully(b);return b;
    }
    static final class Fields {
        final Map<Integer,Long> values=new HashMap<>();
        final Map<Integer,List<byte[]>> data=new HashMap<>();
        Fields(byte[] packet)throws IOException{
            ByteArrayInputStream in=new ByteArrayInputStream(packet);
            int count=0;
            while(in.available()>0){
                long tag=var(in);
                if(tag<8||tag>0xffffffffL||++count>4096)throw bad();
                int number=(int)(tag>>>3);
                switch((int)tag&7){
                    case 0:values.put(number,var(in));break;
                    case 2:data.computeIfAbsent(number,i->new ArrayList<>()).add(readBytes(in));break;
                    case 1:if(in.skip(8)!=8)throw bad();break;
                    case 5:if(in.skip(4)!=4)throw bad();break;
                    default:throw bad();
                }
            }
        }
        long n(int id){return values.getOrDefault(id,0L);}
        List<byte[]> all(int id){return data.getOrDefault(id,Collections.emptyList());}
        byte[] get(int id){return data.containsKey(id)?data.get(id).get(0):EMPTY;}
        String s(int id){return new String(get(id),UTF_8);}
    }
    static byte[] encode(int id,int type,byte[] payload,boolean more){
        Packet main=new Packet().num(1,id);
        if(more)main.num(3,1);
        byte[] data=main.blob(type,payload).bytes();
        Packet msg=new Packet();msg.var(data.length);msg.bytes.write(data,0,data.length);return msg.bytes();
    }
    static final class DeviceError extends IOException {
        final int status;
        DeviceError(int status){super(description(status));this.status=status;}
        static String description(int status){
            switch(status){
                case 3:case 12:return "Команда не поддерживается прошивкой";
                case 5:return "Карта microSD не готова";
                case 6:return "Путь уже занят";
                case 7:return "Объект не найден";
                case 9:return "Нет доступа к файлу";
                case 10:return "Неподдерживаемое имя";
                case 13:return "Файл занят";
                default:return "Ошибка Flipper · код "+status;
            }
        }
    }
    final Link link;
    final BlockingQueue<Fields> replies=new ArrayBlockingQueue<>(32);
    volatile boolean closed;
    volatile IOException failure;
    private int sequence;
    FlipperRpc(Link link,Display display,Runnable disconnected){
        this.link=link;
        Thread thread=new Thread(()->{
            try{
                InputStream in=link.input();
                while(!closed){
                    Fields packet=new Fields(readBytes(in));
                    if(packet.data.containsKey(22)){
                        Fields pic=new Fields(packet.get(22));
                        if(pic.get(1).length==1024)display.frame(pic.get(1),(int)pic.n(2));
                    }else if(packet.n(1)!=0||packet.n(2)!=0){
                        if(!replies.offer(packet,8,TimeUnit.SECONDS))throw new IOException("Очередь ответов заполнена");
                    }
                }
            }catch(Exception e){
                if(!closed){
                    failure=e instanceof IOException?(IOException)e:new IOException("Соединение потеряно",e);
                    close();disconnected.run();
                }
            }
        },"Flipper-RPC");thread.setDaemon(true);thread.start();
    }
    public void close(){closed=true;link.close();}
    private void ready()throws IOException{
        Ops.check();
        if(closed)throw failure!=null?failure:new IOException("Соединение закрыто");
    }
    private int id(){if(sequence==Integer.MAX_VALUE)sequence=0;return ++sequence;}
    interface Result {void accept(Fields fields)throws IOException;}
    private void receive(int id,int expected,Result result)throws IOException{
        try{
            boolean more;
            do{
                ready();Fields f=null;
                for(int i=0;i<100&&f==null;i++){ready();f=replies.poll(200,TimeUnit.MILLISECONDS);}
                if(f==null)throw new IOException("Flipper не ответил за 20 секунд");
                if(f.n(1)!=id)throw bad();
                if(f.n(2)!=0)throw new DeviceError((int)f.n(2));
                if(!f.data.containsKey(expected))throw bad();
                more=f.n(3)!=0;result.accept(new Fields(f.get(expected)));
            }while(more);
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Остановлено");}
    }
    private synchronized void call(int type,Packet request,int reply,Result sink)throws IOException{
        ready();int key=id();
        try{
            link.send(encode(key,type,request.bytes(),false));receive(key,reply,sink);
        }catch(DeviceError e){throw e;}catch(IOException e){close();throw e;}
    }
    private Fields one(int type,Packet request,int reply)throws IOException{
        Fields[] answer=new Fields[1];call(type,request,reply,f->answer[0]=f);return answer[0];
    }
    long ping()throws IOException{
        long begin=System.nanoTime();
        byte[] note="Atlas".getBytes(UTF_8);
        if(!Arrays.equals(note,one(5,new Packet().blob(1,note),6).get(1)))throw bad();
        return (System.nanoTime()-begin)/1000000;
    }
    private Map<String,String> info(int type)throws IOException{
        Map<String,String> items=new LinkedHashMap<>();
        call(type,new Packet(),type+1,f->{
            if(items.size()>256||f.get(1).length>128||f.get(2).length>4096)throw bad();
            items.put(f.s(1),f.s(2));
        });return items;
    }
    Map<String,String> device()throws IOException{return info(32);}
    Map<String,String> power()throws IOException{return info(44);}
    String version()throws IOException{Fields f=one(39,new Packet(),40);return f.n(1)+"."+f.n(2);}
    public long[] space()throws IOException{Fields f=one(28,path("/ext"),29);return new long[]{f.n(1),f.n(2)};}
    static Packet path(String remote)throws IOException{
        if(!remote.equals("/ext")){
            if(!remote.startsWith("/ext/"))throw bad();
            FlipperFiles.relative(remote.substring(5));
        }
        if(remote.getBytes(UTF_8).length>240)throw new IOException("Слишком длинный путь на карте");
        return new Packet().str(1,remote);
    }
    public List<Entry> list(String folder)throws IOException{
        List<Entry> list=new ArrayList<>();
        call(7,path(folder),8,f->{
            for(byte[] bytes:f.all(1)){
                Fields item=new Fields(bytes);
                if(list.size()>=20000)throw new IOException("Слишком много файлов в папке");
                String name=Ops.name(item.s(2));
                list.add(new Entry(name,item.n(1)==1,item.n(3)));
            }
        });
        list.sort(Comparator.comparing((Entry e)->!e.dir).thenComparing(e->e.name,String.CASE_INSENSITIVE_ORDER));
        return list;
    }
    public void read(String remote,OutputStream out)throws IOException{
        call(9,path(remote),10,f->out.write(new Fields(f.get(1)).get(4)));
    }
    public boolean exists(String remote)throws IOException{
        try{one(24,path(remote),25);return true;}
        catch(DeviceError e){if(e.status==7)return false;throw e;}
    }
    public void mkdir(String remote)throws IOException{one(13,path(remote),4);}
    public String md5(String remote)throws IOException{return one(14,path(remote),15).s(1);}
    public void rename(String source,String dest)throws IOException{
        path(dest);one(30,path(source).str(2,dest),4);
    }
    public synchronized void write(String remote,InputStream input,long size)throws IOException{
        if(size<0||size>0xffffffffL)throw bad();
        int key=id();DataInputStream stream=new DataInputStream(input);
        try{
            do{
                ready();
                byte[] chunk=new byte[(int)Math.min(size,512)];stream.readFully(chunk);
                size-=chunk.length;
                byte[] payload=path(remote).blob(2,new Packet().blob(4,chunk).bytes()).bytes();
                link.send(encode(key,11,payload,size>0));
                if(size>0&&replies.peek()!=null){
                    Fields f=replies.poll();if(f!=null&&f.n(1)==key&&f.n(2)!=0)throw new DeviceError((int)f.n(2));
                    throw bad();
                }
            }while(size>0);
            receive(key,4,f->{});
        }catch(IOException e){close();throw e;}
    }
    void screen(boolean active)throws IOException{one(active?20:21,new Packet(),4);}
    private void input(int key,int action)throws IOException{one(23,new Packet().num(1,key).num(2,action),4);}
    synchronized void press(int key,boolean hold)throws IOException{
        if(key<0||key>5)throw bad();
        input(key,0);try{input(key,hold?3:2);}finally{if(!closed)input(key,1);}
    }
    synchronized void installVerified(FlipperRelease.Prepared p)throws IOException{
        p.checkFor(this);
        Fields status=one(41,new Packet().str(1,p.manifest),46);
        if(status.n(1)!=0)throw new IOException("Устройство отклонило обновление · "+status.n(1));
        // PowerBootModeUpdateStart reboots the device without a reply.
        link.send(encode(id(),31,new Packet().num(1,2).bytes(),false));
    }
}
