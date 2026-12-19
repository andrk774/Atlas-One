package ru.marshrut;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import androidx.car.app.CarContext;
import androidx.car.app.versioning.CarAppApiLevels;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,28,34,35,36})
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class StopsTest {
    @Test public void points(){
        var p=RuntimeEnvironment.getApplication().getSharedPreferences("data",0);
        p.edit().putString("route","[[\"Парк\",55.55,37.25],[\"Ошибка\",150,-10],[\"\",0,0],[]]").apply();
        assertTrue(StopsService.points(p).isEmpty());
        p.edit().putBoolean("share_route",true).apply();
        var list=StopsService.points(p);assertEquals(1,list.size());
        assertEquals("Парк",list.get(0).title);
        var i=list.get(0).navigate();
        assertEquals(CarContext.ACTION_NAVIGATE,i.getAction());
        assertEquals("geo:0,0?q=55.55,37.25",i.getDataString());
        p.edit().putBoolean("share_route",false).apply();
        assertTrue(StopsService.points(p).isEmpty());
    }
    @Test public void carService(){
        assertEquals(8,CarAppApiLevels.getLatest());
        var service=Robolectric.buildService(StopsService.class).create().get();
        assertNotNull(service.createHostValidator());assertNotNull(service.onCreateSession());
        service.onDestroy();
    }
}
