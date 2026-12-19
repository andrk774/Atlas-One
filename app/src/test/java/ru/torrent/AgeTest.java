package ru.torrent;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class AgeTest {
    @Test public void priorityAfterThreeSlices(){
        List<String> ids=new ArrayList<>(Arrays.asList("small","older","large"));
        ScheduledQueue.prioritize(ids,Collections.singletonMap("large",2));
        assertEquals("small",ids.get(0));
        Map<String,Integer> age=new HashMap<>();age.put("large",3);age.put("older",4);
        ScheduledQueue.prioritize(ids,age);
        assertEquals(Arrays.asList("older","large","small"),ids);
    }
}
