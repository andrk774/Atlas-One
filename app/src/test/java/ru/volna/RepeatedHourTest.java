package ru.volna;

import java.time.Instant;
import java.util.TimeZone;
import org.junit.Test;
import static org.junit.Assert.*;

public class RepeatedHourTest {
    @Test public void bothCalendarAndGuideDistinguishTheRepeatedHour(){
        TimeZone previous=TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"));
            long first=Instant.parse("2026-10-25T00:20:00Z").toEpochMilli();
            long second=first+3600000;
            String calendar=Schedule.timeline(first,second);
            assertTrue(calendar,calendar.contains("02:20 UTC+02:00"));
            assertTrue(calendar,calendar.contains("02:20 UTC+01:00"));
            assertTrue(new Guide.Show(first,first+60000,"A").line().contains("UTC+02:00"));
            assertTrue(new Guide.Show(second,second+60000,"B").line().contains("UTC+01:00"));
        }finally{TimeZone.setDefault(previous);}
    }
}
