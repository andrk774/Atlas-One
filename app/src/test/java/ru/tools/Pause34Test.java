package ru.tools;
import org.junit.Test;
public class Pause34Test {
    @Test public void averageUsesActiveTime(){
        org.junit.Assert.assertEquals(1048576,Downloads.Item.average(10485760L,40000,30000));
    }
}
