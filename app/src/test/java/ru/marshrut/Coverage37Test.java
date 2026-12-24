package ru.marshrut;
import android.database.sqlite.SQLiteDatabase;
import org.json.JSONArray;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class Coverage37Test {
    @Test public void tmsNorthSouthAndEdges()throws Exception{
        Coverage area=new Coverage(2,0,3,0,3);
        assertEquals(3,area.cell(85,-180));
        assertEquals(3L<<32,area.cell(-85,180));
        assertEquals((2L<<32)|1,area.cell(0,0));
    }
    @Test public void holesAndUnknownsAreDifferent()throws Exception{
        try(SQLiteDatabase db=SQLiteDatabase.create(null)){
            db.execSQL("create table tiles(zoom_level integer,tile_column integer,tile_row integer,tile_data blob)");
            assertFalse(Coverage.indexed(db));
            db.execSQL("create unique index grid on tiles(zoom_level,tile_column,tile_row)");
            assertTrue(Coverage.indexed(db));
            db.execSQL("insert into tiles values(2,2,1,x'AA')");
            db.execSQL("insert into tiles values(2,0,3,x'')");
            Coverage area=new Coverage(2,0,3,0,3);
            JSONArray points=new JSONArray("[['A',0,0],['B',0,1],['C',85,-180],['D',-85,180],['outside',87,0]]");
            assertEquals(0,area.inspect(db,points,2));
            assertEquals("Масштаб 2 • вне границ 1 • без тайла 1 • не проверено 1",area.label());
        }
    }
}
