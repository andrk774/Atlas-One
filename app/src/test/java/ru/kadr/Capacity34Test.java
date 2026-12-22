package ru.kadr;

import org.junit.Test;
import static org.junit.Assert.*;

public class Capacity34Test {
    @Test public void capacityAllowsTrailerAudioAndTemporaryMix(){
        assertEquals(0,Main.capacity(64L<<20,4000000,false,false));
        long bytes=1L<<30;
        long silent=Main.capacity(bytes,4000000,false,false);
        long mic=Main.capacity(bytes,4000000,true,false);
        long mix=Main.capacity(bytes,4000000,true,true);
        assertTrue(mix<mic&&mic<silent);
        assertTrue(Main.capacity(bytes,8000000,true,false)<mic);
    }
}
