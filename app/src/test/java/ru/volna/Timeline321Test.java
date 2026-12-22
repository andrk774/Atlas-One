package ru.volna;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.*;
public class Timeline321Test {
    static String chart(int hour,int minute,int duration){
        long t=LocalDate.of(2026,1,10).atTime(hour,minute).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return Schedule.timeline(t,t+duration*60000L);
    }
    @Test public void crossingHour(){assertTrue(chart(10,50,20).contains("··········▰▰············"));}
    @Test public void endsAtHour(){assertTrue(chart(10,50,10).contains("··········▰·············"));}
    @Test public void crossingMidnight(){
        String actual=chart(23,45,90);
        assertTrue(actual,actual.contains("·······················▰"));
        assertTrue(actual,actual.contains("▰▰······················"));
    }
}
