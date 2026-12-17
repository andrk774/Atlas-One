package ru.tools;

import android.app.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import ru.atlas.one.R;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@Config(sdk={26,28,31,33,35,36})
public class FieldBehaviorTest {
    ActivityController<Activity> owner;
    Activity a;
    @Before public void open(){
        owner=Robolectric.buildActivity(Activity.class).setup();a=owner.get();
    }
    @After public void close(){owner.close();}
    @Test public void cancelDoesNotSubmitOrLoseCallbacks(){
        int[] events=new int[3];EditText input=new EditText(a);
        input.setHint("Значение");input.setTag("original");input.setText("Первая строка");
        AlertDialog dialog=new FieldDialog(a).setTitle("Проверка").setView(input)
            .setOnCancelListener(d->events[0]++).setOnDismissListener(d->events[1]++)
            .setPositiveButton("Записать",(d,id)->events[2]++).show();
        assertSame(input,dialog.getWindow().getDecorView().findViewWithTag("original"));
        input.setText("Новая строка");
        assertEquals("Новая строка",input.getText().toString());
        assertTrue(dialog.findViewById(R.id.field_close).performClick());
        Shadows.shadowOf(Looper.getMainLooper()).idle();
        assertFalse(dialog.isShowing());assertArrayEquals(new int[]{1,1,0},events);
    }
    @Test public void lockedDialogAndChangingTitle(){
        AlertDialog dialog=new FieldDialog(a).setTitle("Ожидание").setCancelable(false)
            .setMessage("Операция").setPositiveButton("Готово",null).show();
        assertNull(dialog.findViewById(R.id.field_close));
        FieldDialog.updateTitle(dialog,"Завершено");
        TextView text=dialog.findViewById(R.id.field_title);
        assertEquals("Завершено",text.getText().toString());dialog.dismiss();
    }
    @Test public void valuesStayIntactAcrossWidths(){
        LinearLayout box=Fields.body(a);
        String path="/Documents/Пример с пробелами/Фото/2026/изображение.png";
        TextView value=Fields.detail(box,"Расположение",path);
        int[] widths={560,210,560};
        for(int w:widths){
            int size=Math.round(w*a.getResources().getDisplayMetrics().density);
            box.measure(View.MeasureSpec.makeMeasureSpec(size,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
            box.layout(0,0,size,box.getMeasuredHeight());
            assertTrue(value.getWidth()>0&&value.getRight()<=size);
            assertEquals(w>300,value.getLeft()>0);assertEquals(path,value.getText().toString());
        }
    }
}
