package ru.tools;
import android.app.*;
import android.widget.*;
import android.view.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={26,35})
public class Choices36Test {
    static EditText search(View v){
        if(v instanceof EditText)return (EditText)v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                EditText found=search(g.getChildAt(i));if(found!=null)return found;
            }
        }
        return null;
    }
    @Test public void selectedIndexAndQuery(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        String[] values=new String[18];
        for(int i=0;i<values.length;i++)values[i]="Папка "+i;
        int[] selection={-1};
        AlertDialog dialog=new FieldDialog(a).setTitle("Поиск")
            .setAdapter(new ChoiceList(values).selected(16).heading(12,"Недавние"),(d,i)->selection[0]=i).show();
        EditText input=search(dialog.getWindow().getDecorView());assertNotNull(input);
        ListView list=dialog.getListView();
        input.setText("нет такой");assertEquals(0,list.getCount());
        input.setText("НЕДАВНИЕ");assertEquals(6,list.getCount());
        input.setText("пАпКа 16");assertEquals(1,list.getCount());assertEquals("Папка 16",list.getItemAtPosition(0));
        list.performItemClick(list.getAdapter().getView(0,null,list),0,0);assertEquals(16,selection[0]);
        dialog.dismiss();a.finish();
    }
    @Test public void spinnerAndNoMotion(){
        Activity a=Robolectric.buildActivity(Activity.class).setup().get();
        a.getSharedPreferences("atlas.one.launcher",0).edit().putInt("motion",1).apply();
        ChoiceSpinner spin=new ChoiceSpinner(a);a.setContentView(spin);
        spin.setAdapter(new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,new String[]{"Первая","Вторая"}));
        assertTrue(spin.performClick());assertEquals(10000,spin.getForeground().getLevel());
        TextView result=new TextView(a);StudioUI.success(result);
        assertEquals(10000,result.getCompoundDrawablesRelative()[0].getLevel());
        a.finish();
    }
}
