package ru.tools;

import android.graphics.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.*;
import static ru.tools.AiNet.require;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Read-only PMTiles v3. Resolve one tile without downloading or extracting the region. */
final class AtlasTiles extends OfflineArchive {
    final long root,leaves,tiles;
    final int rootSize,internal,compression,format,min,max,zoom;
    final double lat,lon;
    AtlasTiles(FileChannel file)throws IOException{
        super(file);ByteBuffer b=little(read(0,127));
        require("PMTiles".equals(new String(b.array(),0,7,UTF_8))&&b.get(7)==3,"Нужен архив PMTiles версии 3");
        root=b.getLong(8);rootSize=sizeOf(b.getLong(16));leaves=b.getLong(40);tiles=b.getLong(56);
        internal=b.get(97);compression=b.get(98);format=b.get(99);
        min=b.get(100);max=b.get(101);zoom=Math.max(min,Math.min(max,b.get(118)));
        lon=b.getInt(119)/1e7;lat=b.getInt(123)/1e7;
        require(root>=127&&leaves>=0&&tiles>=0&&min>=0&&max>=min&&max<=26&&Math.abs(lat)<=90&&Math.abs(lon)<=180,"Неверные параметры карты");
    }
    static int sizeOf(long n)throws IOException{require(n>0&&n<=4194304,"Недопустимый размер блока карты");return (int)n;}
    static long id(int z,int x,int y)throws IOException{
        require(z>=0&&z<=26&&x>=0&&y>=0&&x<(1<<z)&&y<(1<<z),"Точка за границами карты");
        long index=((1L<<(2*z))-1)/3;
        for(int s=(1<<z)/2;s>0;s>>=1){
            int rx=(x&s)>0?1:0,ry=(y&s)>0?1:0;
            index+=(long)s*s*((3*rx)^ry);
            if(ry==0){if(rx==1){x=s-1-x;y=s-1-y;}int t=x;x=y;y=t;}
        }
        return index;
    }
    static long var(ByteBuffer b)throws IOException{
        long val=0;
        for(int shift=0;shift<64&&b.hasRemaining();shift+=7){
            int x=b.get()&255;val|=(long)(x&127)<<shift;
            if(x<128)return val;
        }
        throw new AiNet.Problem("Повреждены данные карты");
    }
    byte[] tile(int z,int x,int y)throws Exception{
        long target=id(z,x,y),pos=root;int len=rootSize;
        for(int level=0;level<4;level++){
            ByteBuffer b=little(inflate(read(pos,len),internal,4194304));
            long count=var(b);require(count>0&&count<=150000,"Слишком большой каталог карты");
            int n=(int)count,chosen=-1;
            long sum=0,first=0,run=0,offset=0;
            for(int i=0;i<n;i++){
                sum=Math.addExact(sum,var(b));if(sum<=target){chosen=i;first=sum;}
            }
            require(chosen>=0,"Для этой области нет данных");
            for(int i=0;i<n;i++){long value=var(b);if(i==chosen)run=value;}
            int[] sizes=new int[n];for(int i=0;i<n;i++)sizes[i]=sizeOf(var(b));
            for(int i=0;i<=chosen;i++){
                long encoded=var(b);require(encoded>0||i>0,"Ошибка адреса карты");
                offset=encoded==0?Math.addExact(offset,sizes[i-1]):encoded-1;
            }
            len=sizes[chosen];require(offset>=0,"Ошибка адреса");
            if(run>0){
                require(target-first<run,"Нет тайла. Измените масштаб или область.");
                return inflate(read(Math.addExact(tiles,offset),len),compression,4194304);
            }
            pos=Math.addExact(leaves,offset);
        }
        throw new AiNet.Problem("Слишком много уровней каталога");
    }
    Bitmap render(int z,int x,int y)throws Exception{
        byte[] data=tile(z,x,y);
        if(format==1)return vector(data);
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(data,0,data.length,opts);
        require(opts.outWidth>0&&opts.outHeight>0&&Math.max(opts.outWidth,opts.outHeight)<=2048,"Нужна растровая плитка PNG, JPEG, WebP или вектор MVT");
        opts.inJustDecodeBounds=false;Bitmap result=BitmapFactory.decodeByteArray(data,0,data.length,opts);
        require(result!=null,"Формат не поддерживается устройством");return result;
    }
    // MVT protobuf subset. Draw roads, land, water and points without external styles.
    static ByteBuffer field(ByteBuffer b,long key)throws IOException{
        int wire=(int)key&7;
        if(wire==0){var(b);return null;}
        long len=wire==1?8:wire==5?4:wire==2?var(b):-1;
        require(len>=0&&len<=b.remaining(),"Неверная длина поля MVT");
        ByteBuffer v=b.slice();v.limit((int)len);b.position(b.position()+(int)len);return v;
    }
    static Bitmap vector(byte[] data)throws IOException{
        Bitmap bitmap=Bitmap.createBitmap(700,700,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(bitmap);
        c.drawColor(0xffefeade);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        ByteBuffer tile=little(data);int[] budget={150000,15000};
        while(tile.hasRemaining()){
            long key=var(tile);ByteBuffer layer=field(tile,key);if(key!=26)continue;
            int extent=4096;String name="";List<ByteBuffer> features=new ArrayList<>();
            while(layer.hasRemaining()){
                long k=var(layer);
                if(k==40){extent=(int)var(layer);continue;}
                ByteBuffer v=field(layer,k);
                if(k==10&&v.remaining()<=256)name=UTF_8.decode(v).toString();
                if(k==18){require(--budget[1]>=0,"Слишком подробная плитка");features.add(v);}
            }
            require(extent>0&&extent<=65536,"Неверная сетка MVT");
            int color=name.contains("water")?0xff77bfdc:name.contains("building")?0xffc7bca9:
                name.contains("road")||name.contains("transport")?0xffbe883f:name.contains("land")||name.contains("park")?0xffadd2ae:0xff858781;
            paint.setColor(color);paint.setStrokeWidth(name.contains("road")?2.4f:1.4f);
            for(ByteBuffer f:features){
                int type=0;ByteBuffer commands=null;
                while(f.hasRemaining()){
                    long k=var(f);if(k==24){type=(int)var(f);continue;}
                    ByteBuffer v=field(f,k);if(k==34)commands=v;
                }
                if(commands==null)continue;
                int x=0,y=0;float scale=700f/extent;Path path=new Path();path.setFillType(Path.FillType.EVEN_ODD);
                while(commands.hasRemaining()){
                    long op=var(commands);int cmd=(int)op&7;
                    require((cmd==1||cmd==2||cmd==7)&&op>=8&&(op>>>3)<=budget[0],"Сложная или повреждённая геометрия");
                    for(long n=op>>>3;n>0;n--){
                        budget[0]--;
                        if(cmd==7){path.close();continue;}
                        int a=(int)var(commands),b=(int)var(commands);
                        x=Math.addExact(x,(a>>>1)^-(a&1));y=Math.addExact(y,(b>>>1)^-(b&1));
                        require(Math.abs((long)x)<=16L*extent&&Math.abs((long)y)<=16L*extent,"Координаты вне сетки");
                        if(type==1){paint.setStyle(Paint.Style.FILL);c.drawCircle(x*scale,y*scale,3,paint);}
                        else if(cmd==1)path.moveTo(x*scale,y*scale);
                        else path.lineTo(x*scale,y*scale);
                    }
                }
                paint.setStyle(type==3?Paint.Style.FILL:Paint.Style.STROKE);c.drawPath(path,paint);
            }
        }
        return bitmap;
    }
}
