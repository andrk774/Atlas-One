package ru.atlas.one;

import android.app.*;
import android.graphics.Color;
import android.view.View;
import android.widget.*;
import androidx.core.graphics.ColorUtils;
import org.json.*;
import org.junit.*;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import ru.tools.FieldDialog;

@RunWith(RobolectricTestRunner.class) @Config(sdk=35) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class Catalog37Test {
    @Test public void rejectWrongDetectorShapeTypeOrByteLength(){
        Vision.contract("UINT8",new int[]{1,300,300,3},270000,0);
        Vision.contract("FLOAT32",new int[]{1,10,4},160,1);
        for(Runnable bad:new Runnable[]{()->Vision.contract("FLOAT32",new int[]{1,300,300,3},270000,0),
                ()->Vision.contract("UINT8",new int[]{1,300,300,1},270000,0),
                ()->Vision.contract("FLOAT32",new int[]{1,10},39,3)}){
            try{bad.run();fail();}catch(IllegalArgumentException expected){}
        }
    }
    @Test public void serialLine(){
        assertArrayEquals(new byte[]{0,(byte)0xc2,1,0,0,0,8},UsbConsole.config(115200));
        assertArrayEquals(new byte[]{65,10},UsbConsole.line("A"));
        for(String input:new String[]{"","x\ny","a\r","x\u0000y"}){
            try{UsbConsole.line(input);fail();}catch(IllegalArgumentException expected){}
        }
        try{UsbConsole.config(-1);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void roomFeatures()throws Exception{
        JSONObject a=new JSONObject(),reply=new JSONObject().put("attributes",a);
        assertEquals("",RoomControl.capabilities(reply));
        JSONArray modes=new JSONArray().put("brightness");a.put("supported_color_modes",modes);
        assertFalse(RoomControl.capabilities(reply).contains("цвет"));
        modes.put("rgbw");assertTrue(RoomControl.capabilities(reply).contains("цвет"));
    }
    static boolean accessible(TextView v){
        return v.getWidth()>=48&&v.getHeight()>=48&&v.getContentDescription()!=null&&
            v.getContentDescription().length()>0&&ColorUtils.calculateContrast(v.getCurrentTextColor(),Color.WHITE)>=3;
    }
    @Test public void smallAndLargeDialogs()throws Exception{
        try{
            RuntimeEnvironment.setFontScale(1.5f);
            for(int w:new int[]{320,600})for(String theme:new String[]{"Светлая","Тёмная","AMOLED"}){
                RuntimeEnvironment.setQualifiers("w"+w+"dp-h840dp-port-mdpi");
                RuntimeEnvironment.getApplication().getSharedPreferences(OnePalette.PREFS,0).edit().putString("theme",theme).apply();
                try(org.robolectric.android.controller.ActivityController<Dashboard> c=Robolectric.buildActivity(Dashboard.class).setup()){
                    Dashboard a=c.get();
                    View home=a.findViewById(android.R.id.content);
                    OneTest.layout(home,w,840);OneTest.picture(home,w,840,"home37-"+w+theme);
                    AlertDialog d=new FieldDialog(a).setTitle("Настройки").setItems(new String[]{"Яркость","Математика","Профиль"},(dialog,n)->{}).show();
                    OneTest.waitUi();
                    View v=d.getWindow().getDecorView();
                    v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(800,View.MeasureSpec.AT_MOST));
                    v.layout(0,0,w,v.getMeasuredHeight());OneTest.picture(v,w,v.getHeight(),"form37-"+w+theme);
                    TextView close=v.findViewById(R.id.field_close);
                    assertTrue("close "+w+" "+theme,accessible(close));
                    CharSequence label=close.getContentDescription();close.setContentDescription(null);assertFalse(accessible(close));
                    close.setContentDescription(label);close.layout(0,0,30,30);assertFalse(accessible(close));
                    close.layout(0,0,48,48);close.setTextColor(Color.WHITE);assertFalse(accessible(close));d.dismiss();
                }
            }
        }finally{RuntimeEnvironment.setFontScale(1f);}
    }
}
