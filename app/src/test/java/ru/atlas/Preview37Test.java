package ru.atlas;
import org.junit.Test;
import static org.junit.Assert.*;
public class Preview37Test {
    @Test public void boundedDecoder(){
        assertEquals(0,TilePreviews.sample(900000,20,64));
        for(int i=1;i<=1000;i++){
            int w=i*60, step=TilePreviews.sample(w,500,96);
            assertTrue(step>0&&Math.max(500,w)/step<=192);
        }
    }
}
