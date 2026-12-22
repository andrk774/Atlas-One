package ru.atlas;

import android.annotation.SuppressLint;
import android.bluetooth.*;
import android.content.Context;
import android.hardware.usb.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static java.nio.charset.StandardCharsets.US_ASCII;

@SuppressLint("MissingPermission")
final class FlipperLinks {
    static String change(String previous,String next){
        if(previous.isEmpty()||previous.equals(next))return "";
        return previous+" → "+next+". Подтвердите новое подключение. Незавершённые записи не будут повторены автоматически. Проверьте файлы .part на карте перед отправкой.";
    }
    static boolean compatible(UsbDevice d){
        if(d.getVendorId()!=0x0483||d.getProductId()!=0x5740)return false;
        String model=d.getProductName();
        return model==null||model.toLowerCase(Locale.ROOT).contains("flipper");
    }
    static final class Usb implements FlipperRpc.Link {
        private final UsbDeviceConnection port;
        private final AtomicBoolean done=new AtomicBoolean();
        private UsbEndpoint in,out;
        Usb(UsbManager manager,UsbDevice device)throws IOException{
            if(!compatible(device)||!manager.hasPermission(device))throw new IOException("Нет разрешения USB");
            port=manager.openDevice(device);
            if(port==null)throw new IOException("USB недоступен или занят");
            try{
                UsbInterface control=null,data=null;
                for(int i=0;i<device.getInterfaceCount();i++){
                    UsbInterface it=device.getInterface(i);
                    if(control==null&&it.getInterfaceClass()==UsbConstants.USB_CLASS_COMM)control=it;
                    if(data==null&&it.getInterfaceClass()==UsbConstants.USB_CLASS_CDC_DATA)data=it;
                }
                if(control==null||data==null||!port.claimInterface(control,true)||!port.claimInterface(data,true))
                    throw new IOException("Интерфейс USB CDC недоступен");
                for(int i=0;i<data.getEndpointCount();i++){
                    UsbEndpoint point=data.getEndpoint(i);
                    if(point.getType()!=UsbConstants.USB_ENDPOINT_XFER_BULK)continue;
                    if(point.getDirection()==UsbConstants.USB_DIR_IN)in=point;else out=point;
                }
                if(in==null||out==null)throw new IOException("Не обнаружен порт передачи");
                byte[] baud={0,(byte)0x84,3,0,0,0,8}; // 230400 8N1
                if(port.controlTransfer(0x21,0x20,0,control.getId(),baud,7,2500)!=7||
                   port.controlTransfer(0x21,0x22,3,control.getId(),null,0,2500)<0)throw new IOException("Не удалось открыть USB CDC");
                awaitPrompt(">: ",true);
                send("start_rpc_session\r".getBytes(US_ASCII));
                awaitPrompt("\n",false);
            }catch(IOException|RuntimeException e){close();throw e;}
        }
        void awaitPrompt(String terminator,boolean first)throws IOException{
            long start=System.nanoTime();boolean prompted=false;
            byte[] buf=new byte[1024];StringBuilder tail=new StringBuilder();
            while((System.nanoTime()-start)<7000000000L){
                Ops.check();
                int n=port.bulkTransfer(in,buf,buf.length,250);
                if(n>0){
                    tail.append(new String(buf,0,n,US_ASCII));
                    if(tail.indexOf(terminator)>=0)return;
                    if(tail.length()>256)tail.delete(0,tail.length()-256);
                }else if(first&&!prompted&&System.nanoTime()-start>1200000000L){
                    prompted=true;send(new byte[]{13});
                }
            }
            throw new IOException("Нет ответа консоли Flipper. Проверьте режим USB и разблокируйте устройство");
        }
        public void send(byte[] data)throws IOException{
            int pos=0;
            while(pos<data.length){
                Ops.check();if(done.get())throw new EOFException();
                int n=port.bulkTransfer(out,data,pos,data.length-pos,4000);
                if(n<=0)throw new IOException("Ошибка передачи по USB");
                pos+=n;
            }
        }
        public InputStream input(){
            return new BufferedInputStream(new InputStream(){
                public int read()throws IOException{byte[] b=new byte[1];return read(b,0,1)<0?-1:b[0]&255;}
                public int read(byte[] b,int offset,int length)throws IOException{
                    if(length==0)return 0;
                    while(!done.get()){
                        long start=System.nanoTime();
                        int n=port.bulkTransfer(in,b,offset,length,850);
                        if(n>0)return n;
                        if(n<0&&System.nanoTime()-start<200000000L)throw new IOException("USB отключён");
                    }
                    return -1;
                }
            },4096);
        }
        public void close(){if(done.compareAndSet(false,true))port.close();}
    }

    static final class Ble extends BluetoothGattCallback implements FlipperRpc.Link {
        static final UUID SERIAL=UUID.fromString("8fe5b3d5-2e7f-4a98-2a48-7acc60fe0000");
        static final UUID RX=UUID.fromString("19ed82ae-ed21-4c9d-4145-228e61fe0000");
        static final UUID TX=UUID.fromString("19ed82ae-ed21-4c9d-4145-228e62fe0000");
        static final UUID FLOW=UUID.fromString("19ed82ae-ed21-4c9d-4145-228e63fe0000");
        static final UUID CCC=UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
        private final BlockingQueue<byte[]> incoming=new ArrayBlockingQueue<>(256);
        private final BlockingQueue<String> controls=new ArrayBlockingQueue<>(16);
        private final AtomicBoolean done=new AtomicBoolean();
        private BluetoothGatt gatt;
        private BluetoothGattCharacteristic tx;
        private int credits;
        private volatile int maxChunk=20;
        private volatile String reason="Связь Bluetooth прервана";
        Ble(Context context,BluetoothDevice device)throws IOException{
            if(device.getBondState()!=BluetoothDevice.BOND_BONDED)throw new IOException("Сначала выполните сопряжение в Android");
            try{
                gatt=device.connectGatt(context.getApplicationContext(),false,this,BluetoothDevice.TRANSPORT_LE);
                await(gatt!=null,"connect");
                if(gatt.requestMtu(247))await(true,"mtu");
                await(gatt.discoverServices(),"discover");
                BluetoothGattService svc=gatt.getService(SERIAL);
                if(svc==null)throw new IOException("Нет службы Flipper Serial. Проверьте выбранное устройство");
                tx=svc.getCharacteristic(TX);
                BluetoothGattCharacteristic rx=svc.getCharacteristic(RX),flow=svc.getCharacteristic(FLOW);
                if(tx==null||rx==null||flow==null)throw new IOException("Неполный профиль Flipper Serial");
                tx.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT);
                subscribe(rx,BluetoothGattDescriptor.ENABLE_INDICATION_VALUE);
                subscribe(flow,BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE);
                await(gatt.readCharacteristic(flow),"credit");
            }catch(IOException|RuntimeException e){close();throw e;}
        }
        private void await(boolean started,String event)throws IOException{
            if(!started)throw new IOException("Не удалось выполнить операцию Bluetooth");
            try{
                String got=controls.poll(12,TimeUnit.SECONDS);
                if(done.get())throw new IOException(reason);
                if(!event.equals(got))throw new IOException("Нет подтверждения Bluetooth · "+event);
            }catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Остановлено");}
        }
        private void subscribe(BluetoothGattCharacteristic c,byte[] mode)throws IOException{
            BluetoothGattDescriptor d=c.getDescriptor(CCC);
            await(d!=null&&gatt.setCharacteristicNotification(c,true)&&ru.tools.Platform.subscribe(gatt,d,mode),"subscribe");
        }
        private void signal(int status,String event){
            if(done.get())return;
            if(status!=BluetoothGatt.GATT_SUCCESS||!controls.offer(event)){
                reason="Связь Bluetooth прервана · "+status;close();
            }
        }
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
            if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED){reason="Bluetooth отключён · "+status;close();}
            else if(state==BluetoothProfile.STATE_CONNECTED)signal(status,"connect");
        }
        @Override public void onMtuChanged(BluetoothGatt g,int size,int status){
            if(status==0&&size>=23)maxChunk=Math.min(size-3,244);
            signal(0,"mtu");
        }
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){signal(status,"discover");}
        @Override public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int status){signal(status,"subscribe");}
        @Override public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic c,int status){signal(status,"write");}
        static int credit(byte[] bytes){return bytes!=null&&bytes.length==4?ByteBuffer.wrap(bytes).getInt():-1;}
        private synchronized void setCredits(byte[] bytes){
            int value=credit(bytes);
            if(value<0||value>1048576){reason="Неверный размер буфера Bluetooth";close();return;}
            credits=value;notifyAll();
        }
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data,int status){
            if(status==0&&FLOW.equals(c.getUuid()))setCredits(data);signal(status,"credit");
        }
        // API 26–32 passes the value on the characteristic itself.
        @SuppressWarnings("deprecation")
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic c,int status){
            onCharacteristicRead(g,c,c.getValue(),status);
        }
        @SuppressWarnings("deprecation")
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c){
            onCharacteristicChanged(g,c,c.getValue());
        }
        @Override public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] data){
            if(FLOW.equals(c.getUuid()))setCredits(data);
            else if(RX.equals(c.getUuid())&&data!=null&&data.length>0&&!incoming.offer(data.clone())){
                reason="Телефон не успевает принимать данные";close();
            }
        }
        private synchronized int take(int requested)throws IOException{
            long end=System.nanoTime()+12000000000L;
            while(credits==0&&!done.get()&&System.nanoTime()<end){
                try{wait(200);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Остановлено");}
            }
            if(done.get())throw new IOException(reason);
            if(credits==0)throw new IOException("Буфер Bluetooth занят");
            int size=Math.min(requested,Math.min(credits,maxChunk));credits-=size;return size;
        }
        public void send(byte[] bytes)throws IOException{
            try{
                for(int offset=0;offset<bytes.length;){
                    Ops.check();int length=take(bytes.length-offset);
                    await(ru.tools.Platform.send(gatt,tx,Arrays.copyOfRange(bytes,offset,offset+length),tx.getWriteType()),"write");
                    offset+=length;
                }
            }catch(SecurityException e){close();throw new IOException("Отозван доступ к Bluetooth");}
        }
        public InputStream input(){
            return new InputStream(){
                byte[] packet={};int index;
                private void more()throws IOException{
                    if(index<packet.length)return;
                    try{packet=incoming.take();index=0;}catch(InterruptedException e){throw new InterruptedIOException();}
                    if(packet.length==0)throw new IOException(reason);
                }
                public int read()throws IOException{more();return packet[index++]&255;}
                public int read(byte[] b,int offset,int size)throws IOException{
                    if(size==0)return 0;more();int n=Math.min(size,packet.length-index);
                    System.arraycopy(packet,index,b,offset,n);index+=n;return n;
                }
            };
        }
        public void close(){
            if(done.compareAndSet(false,true)){
                controls.clear();controls.offer("closed");incoming.clear();incoming.offer(new byte[0]);
                synchronized(this){notifyAll();}
                try{if(gatt!=null)gatt.disconnect();}catch(RuntimeException ignored){}
                try{if(gatt!=null)gatt.close();}catch(RuntimeException ignored){}
            }
        }
    }
}
