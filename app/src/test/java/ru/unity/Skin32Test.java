package ru.unity;
import org.junit.Test;
import static org.junit.Assert.*;
public class Skin32Test {
    @Test public void poseAtStartMiddleEnd(){
        RobotSkin mesh=new RobotSkin();
        float[][] samples=new float[3][];
        for(int i=0;i<3;i++){
            float c=i==1?0:1,s=i==1?1:0;
            mesh.update(new float[]{1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1},
                new float[]{c,s,0,0,-s,c,0,0,0,0,1,0,1,0,0,1});
            samples[i]=mesh.vertices.clone();
        }
        assertArrayEquals(samples[0],samples[2],.00001f);
        assertEquals(2,samples[0][24*8*3],.00001f);assertEquals(1,samples[1][24*8*3+1],.00001f);
    }
    @Test public void shoulderAndElbow(){
        RobotSkin mesh=new RobotSkin();
        float[] a={1,0,0,0,0,1,0,0,0,0,1,0,0,0,0,1},b=a.clone();b[12]=1;
        mesh.update(a,b);assertArrayEquals(mesh.bind,mesh.vertices,.00001f);
        b[13]=1;mesh.update(a,b);
        assertEquals(mesh.bind[1],mesh.vertices[1],.00001f);
        int center=12*8*3+1;assertEquals(mesh.bind[center]+.5f,mesh.vertices[center],.00001f);
        int tip=24*8*3+1;assertEquals(mesh.bind[tip]+1,mesh.vertices[tip],.00001f);
        b[13]=0;mesh.update(a,b);assertArrayEquals(mesh.bind,mesh.vertices,.00001f);
    }
}
