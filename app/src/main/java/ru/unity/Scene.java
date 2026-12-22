package ru.unity;
import java.io.*;
import java.util.*;
import java.nio.*;
import static ru.unity.UnityFile.*;

/** Unity runtime Mesh and AnimationClip. Only explicit, uncompressed channels. */
final class Scene {
    static In input(byte[] raw){
        In r=new In(raw);r.buf.order(ByteOrder.LITTLE_ENDIAN);return r;
    }
    static float value(In r)throws IOException{
        float f=r.buf.getFloat();need(Float.isFinite(f)&&Math.abs(f)<1e10f,"Неверная координата");return f;
    }
    static void vector(In r,int stride)throws IOException{r.skip((long)stride*r.size(500000));r.align(4);}
    static class Mesh {
        final String name;
        final float[] positions,dimensions=new float[3];
        final Map<Integer,float[]> uv=new LinkedHashMap<>();
        final int[] indices,groupLengths;
        final float[] center={0,0,0};
        float radius;
        Mesh(byte[] raw,String version)throws IOException{
            In r=input(raw);name=r.string();
            int year=Integer.parseInt(version.split("\\.")[0]);
            int groups=r.size(2048);groupLengths=new int[groups];int[] begin=new int[groups],count=groupLengths,base=new int[groups];int total=0;
            for(int i=0;i<groups;i++){
                begin[i]=r.size(MAX_BLOCK);count[i]=r.size(75000);
                need(r.i()==0&&count[i]%3==0,"Поддерживаются треугольные сетки");
                base[i]=r.size(100000);r.skip(32);total+=count[i];
            }
            need(total>0&&total<=75000,"Для просмотра нужно от 1 до 25 000 треугольников");
            vector(r,40);vector(r,12);int channels=r.size(4096);
            for(int i=0;i<channels;i++){r.string();r.skip(12);}
            vector(r,4);vector(r,64);vector(r,4);r.skip(4);
            if(year>=2019){vector(r,24);vector(r,4);}
            need(r.u8()==0,"Сжатая геометрия Mesh пока недоступна");r.skip(3);
            int size=r.size(1)==0?2:4,amount=r.size(MAX_BLOCK),at=r.pos();r.skip(amount);r.align(4);
            int vertices=r.size(100000);need(vertices>0,"Нет вершин");
            int ch=r.size(32),offset=0,stream=0;int[] stride=new int[16];
            final int[] bytes={4,2,1,1,2,2,1,1,2,2,4,4};
            Map<Integer,int[]> textures=new LinkedHashMap<>();
            for(int i=0;i<ch;i++){
                int s=r.u8(),o=r.u8(),fmt=r.u8(),dim=r.u8()&15;
                if(i>=4&&i<=11&&dim>=2&&(fmt==0||fmt==1))textures.put(i-4,new int[]{s,o,fmt});
                if(i==0){need(fmt==0&&dim>=3,"Требуются позиции Float32 XYZ");offset=o;stream=s;}
                need(s<16&&fmt<bytes.length&&dim<=4,"Неизвестный канал Mesh");
                if(dim!=0)stride[s]=Math.max(stride[s],o+bytes[fmt]*dim);
            }
            int stored=r.size(MAX_BLOCK),start=r.pos();
            need(stored>0,"Отдельный поток вершин не поддерживается");range(start,stored,raw.length);
            for(int i=0;i<stream;i++)offset+=(stride[i]*vertices+15)&~15;
            need(ch>0&&stride[stream]>=12,"Нет позиций");range(offset,(long)(vertices-1)*stride[stream]+12,stored);
            positions=new float[3*vertices];float[] lo={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE},hi={-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
            for(int i=0;i<vertices;i++){
                r.buf.position(start+offset+stride[stream]*i);
                for(int d=0;d<3;d++){
                    float f=value(r);positions[3*i+d]=f;lo[d]=Math.min(lo[d],f);hi[d]=Math.max(hi[d],f);
                }
            }
            for(int d=0;d<3;d++){center[d]=(lo[d]+hi[d])/2;dimensions[d]=hi[d]-lo[d];}
            for(Map.Entry<Integer,int[]> desc:textures.entrySet()){
                int[] def=desc.getValue();int baseUV=def[1],step=stride[def[0]];
                for(int i=0;i<def[0];i++)baseUV+=(stride[i]*vertices+15)&~15;
                if(baseUV+(long)(vertices-1)*step+bytes[def[2]]*2>stored)continue;
                float[] data=new float[vertices*2];boolean valid=true;
                for(int i=0;i<vertices&&valid;i++){
                    r.buf.position(start+baseUV+step*i);
                    for(int j=0;j<2;j++){
                        float val=def[2]==0?r.buf.getFloat():android.util.Half.toFloat(r.buf.getShort());
                        if(!Float.isFinite(val)||Math.abs(val)>1e6){valid=false;break;}
                        data[2*i+j]=val;
                    }
                }
                if(valid)uv.put(desc.getKey(),data);
            }
            for(int i=0;i<positions.length;i+=3){
                float x=positions[i]-center[0],y=positions[i+1]-center[1],z=positions[i+2]-center[2];
                radius=Math.max(radius,(float)Math.sqrt(x*x+y*y+z*z));
            }
            need(radius>0,"Вершины совпадают");
            indices=new int[total];int j=0;
            for(int i=0;i<groups;i++){
                range(begin[i],(long)count[i]*size,amount);r.buf.position(at+begin[i]);
                for(int k=0;k<count[i];k++){
                    long idx=base[i]+(size==2?r.u16():r.u32());
                    need(idx<vertices,"Индекс за пределами сетки");indices[j++]=(int)idx;
                }
            }
        }
    }
    static class Curve {
        final int kind;
        final float[] time;
        final float[][] values;
        final String path;
        private Curve(String path,int kind,float[] time,float[][] values){
            this.path=path;this.kind=kind;this.time=time;this.values=values;
        }
        Curve(In in,int kind)throws IOException{
            this.kind=kind;int dim=kind==0?4:3;
            int n=in.size(50000);need(n>0,"Нет ключей");range(in.pos(),(long)n*(8+20*dim),in.buf.limit());
            time=new float[n];values=new float[n][dim];
            for(int i=0;i<n;i++){
                time[i]=value(in);need(i==0||time[i]>=time[i-1],"Порядок ключей нарушен");
                for(int d=0;d<dim;d++)values[i][d]=value(in);
                in.skip(4+16*dim);
            }
            in.skip(12);path=in.string();
        }
        void sample(float t,float[] out){
            int i=Arrays.binarySearch(time,t);
            if(i<0)i=Math.max(0,-i-2);
            int j=Math.min(i+1,time.length-1);
            float k=time[j]<=time[i]?0:Math.min(1,Math.max(0,(t-time[i])/(time[j]-time[i])));
            float[] a=values[i],b=values[j];float sign=1;
            if(kind==0&&(a[0]*b[0]+a[1]*b[1]+a[2]*b[2]+a[3]*b[3])<0)sign=-1;
            float sum=0;
            for(int d=0;d<a.length;d++){out[d]=a[d]*(1-k)+b[d]*sign*k;sum+=out[d]*out[d];}
            if(kind==0&&sum>0)for(int d=0;d<4;d++)out[d]/=(float)Math.sqrt(sum);
        }
    }
    static class Clip {
        boolean example;
        final String name;
        final Map<String,List<Curve>> tracks=new LinkedHashMap<>();
        float duration;
        /** Original three-link example, sampled by the same hierarchy as imported clips. */
        private Clip(){
            example=true;name="Робот · пример";duration=4;
            String[] joints={"","Плечо","Плечо/Локоть","Плечо/Локоть/Кисть"};
            float[] times={0,1,2,3,4};
            float[][] angles={{0,0,0,0,0},{30,80,115,55,30},{70,10,-90,25,70},{-50,-90,0,60,-50}};
            for(int j=0;j<joints.length;j++){
                String path=joints[j];
                float[][] values=new float[5][3];
                for(int k=0;k<times.length;k++)values[k][2]=angles[j][k];
                Curve offset=new Curve(path,2,new float[]{0},new float[][]{{j<2?0:1,j==1?.6f:0,0}});
                tracks.put(path,Arrays.asList(offset,new Curve(path,1,times,values)));
            }
        }
        static Clip demo(){return new Clip();}
        Clip(byte[] raw)throws IOException{
            In r=input(raw);name=r.string();r.skip(4);
            for(int kind=0;kind<4;kind++){
                if(kind==1)need(r.i()==0,"Сжатые кривые вращения не поддерживаются");
                int count=r.size(4096);
                for(int i=0;i<count;i++){
                    Curve c=new Curve(r,kind);
                    tracks.computeIfAbsent(c.path,k->new ArrayList<>()).add(c);
                    duration=Math.max(duration,c.time[c.time.length-1]);
                }
            }
            need(!tracks.isEmpty(),"Нет открытых ключей трансформации. Клип может использовать Animator или Humanoid.");
        }
    }
}
