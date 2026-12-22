package ru.torrent;

import java.time.LocalDate;
import android.content.SharedPreferences;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35)
public class MobileBudgetTest {
    private final Policy policy=new Policy(RuntimeEnvironment.getApplication());
    private final SharedPreferences prefs=policy.prefs;
    @Test public void day31ClampsToLastDayOfShortMonth(){
        assertEquals(LocalDate.of(2024,1,31),MobileBudget.period(LocalDate.of(2024,2,28),31));
        assertEquals(LocalDate.of(2024,2,29),MobileBudget.period(LocalDate.of(2024,2,29),31));
        assertEquals(LocalDate.of(2024,2,29),MobileBudget.period(LocalDate.of(2024,3,30),31));
        assertEquals(LocalDate.of(2025,2,28),MobileBudget.period(LocalDate.of(2025,3,1),31));
    }
    @Test public void parallelSessionsShareBothDirectionsWithoutRecounting(){
        MobileBudget.configure(prefs,1,12);
        MobileBudget.Counter download=new MobileBudget.Counter(prefs,true);
        MobileBudget.Counter seed=new MobileBudget.Counter(prefs,true);
        download.sample(600000,100000,true);
        download.sample(600000,100000,true);
        seed.sample(0,348575,true);
        assertEquals(1048575,MobileBudget.used(prefs));
        assertFalse(MobileBudget.exhausted(prefs));
        seed.sample(0,348576,true);
        assertTrue(MobileBudget.exhausted(prefs));
        MobileBudget.Counter wifi=new MobileBudget.Counter(prefs,false);
        wifi.sample(7000000,9000000,false);
        assertEquals(1048576,MobileBudget.used(prefs));
        MobileBudget.configure(prefs,2,12);
        assertFalse(MobileBudget.exhausted(prefs));
        assertEquals(1048576,MobileBudget.used(prefs));
    }
    @Test public void rolloverOnceAndNoResetOnClockRollback(){
        MobileBudget.configure(prefs,2,1);
        LocalDate now=LocalDate.now();
        MobileBudget.add(prefs,20,30,now);
        assertEquals(50,MobileBudget.used(prefs));
        MobileBudget.add(prefs,7,9,now.plusMonths(1));
        assertEquals(16,MobileBudget.used(prefs));
        MobileBudget.add(prefs,1,2,now);
        assertEquals(19,MobileBudget.used(prefs));
    }

    @Test public void calendarEndOfMonth(){
        org.junit.Assert.assertEquals("2024-02-29",MobileBudget.next(LocalDate.of(2024,2,10),31).toString());
        org.junit.Assert.assertEquals("2025-02-28",MobileBudget.next(LocalDate.of(2025,2,10),31).toString());
        org.junit.Assert.assertEquals("2026-04-30",MobileBudget.next(LocalDate.of(2026,4,10),31).toString());
    }
}
