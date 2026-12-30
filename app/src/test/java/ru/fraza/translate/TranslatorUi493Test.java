package ru.fraza.translate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import ru.atlas.one.Dashboard;
import ru.atlas.one.LocalUsers;
import static org.junit.Assert.*;
import static ru.fraza.translate.Translator46Test.find;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w392dp-h820dp-port-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TranslatorUi493Test {
    private static View root(Activity a){return a.findViewById(android.R.id.content);}
    private static View user(Activity a){return root(a).findViewWithTag("translator-user");}
    private static EditText field(View v,String hint){
        if(v instanceof EditText&&hint.contentEquals(((EditText)v).getHint()))return (EditText)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            EditText e=field(((ViewGroup)v).getChildAt(i),hint);
            if(e!=null)return e;
        }
        return null;
    }
    private static void type(View v){
        field(v,"Введите текст").setText("Where is the nearest station?");
        field(v,"Здесь появится перевод").setText("Где ближайшая станция?");
    }
    @Test public void chooseAnotherUserDropsBothEditorsAndRestartsWithoutPayload(){
        try(ActivityController<TranslatorActivity> c=Robolectric.buildActivity(TranslatorActivity.class).setup()){
            TranslatorActivity a=c.get();String id=LocalUsers.add(a,"Анна");
            type(root(a));assertTrue(user(a).performClick());
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            View form=ShadowDialog.getLatestDialog().getWindow().getDecorView();
            form.findViewWithTag("user-select:"+id).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals(id,LocalUsers.active(a));assertTrue(a.isFinishing());
            assertNull(find(root(a),"Где ближайшая станция?"));
            Intent next=Shadows.shadowOf(a).getNextStartedActivity();
            assertEquals(Dashboard.class.getName(),next.getComponent().getClassName());
            assertFalse(next.hasExtra("text"));assertFalse(next.hasExtra("translation"));
            assertTrue((next.getFlags()&Intent.FLAG_ACTIVITY_CLEAR_TASK)!=0);
        }
    }
    @Test public void onlyOriginalUserCanRestorePrivateText(){
        try(ActivityController<TranslatorActivity> c=Robolectric.buildActivity(TranslatorActivity.class).setup()){
            type(root(c.get()));c.recreate();
            TranslatorActivity a=c.get();
            assertNotNull(find(root(a),"Where is the nearest station?"));
            assertNotNull(find(root(a),"Где ближайшая станция?"));
            Bundle saved=new Bundle();a.onSaveInstanceState(saved);
            c.pause();
            assertTrue(LocalUsers.select(a,LocalUsers.add(a,"Борис")));
            Bundle switched=new Bundle();a.onSaveInstanceState(switched);
            assertFalse(switched.containsKey("input"));assertFalse(switched.containsKey("result"));
            c.resume();assertTrue(a.isFinishing());
            assertNull(find(root(a),"Where is the nearest station?"));
            try(ActivityController<TranslatorActivity> other=Robolectric.buildActivity(TranslatorActivity.class).create(saved)){
                assertTrue(other.get().isFinishing());
                assertNull(find(root(other.get()),"Где ближайшая станция?"));
            }
        }
    }
    @Test public void importedTextNeverOffersSwitchOrReturnsToDifferentUser(){
        Context app=RuntimeEnvironment.getApplication();
        for(Intent source:new Intent[]{
            new Intent().putExtra("text","Приватная фраза"),
            new Intent().putExtra("text","Из книги").putExtra("book","b"),
            new Intent().putExtra("text","Из видео").putExtra("video","v"),
            new Intent().putExtra("return",true).putExtra("text","Из файла"),
            new Intent().putStringArrayListExtra("rows",new ArrayList<>(Arrays.asList("А","Б")))}){
            try(ActivityController<TranslatorActivity> c=Robolectric.buildActivity(TranslatorActivity.class,source).setup()){
                assertFalse(user(c.get()).isClickable());
                if(source.getBooleanExtra("return",false)){
                    field(root(c.get()),"Здесь появится перевод").setText("Private");
                    assertTrue(LocalUsers.select(app,LocalUsers.add(app,"Иван")));
                    find(root(c.get()),"Использовать перевод").performClick();
                    assertTrue(c.get().isFinishing());assertEquals(Activity.RESULT_CANCELED,Shadows.shadowOf(c.get()).getResultCode());
                    assertTrue(LocalUsers.select(app,LocalUsers.OWNER));
                }
            }
        }
    }
    @Test public void deferredBookLaunchIsBoundToItsOwner(){
        try(ActivityController<Activity> sender=Robolectric.buildActivity(Activity.class).setup()){
            Activity a=sender.get();
            TranslatorActivity.open(a,"Моя фраза","",0,"книга",1,2);
            Intent i=Shadows.shadowOf(a).getNextStartedActivity();
            assertTrue(LocalUsers.select(a,LocalUsers.add(a,"Мария")));
            try(ActivityController<TranslatorActivity> target=Robolectric.buildActivity(TranslatorActivity.class,i).create()){
                assertTrue(target.get().isFinishing());
                assertFalse(target.get().getIntent().hasExtra("text"));
            }
        }
    }
    @Test public void decoderChoiceIsSavedForTheActiveProfile(){
        Context app=RuntimeEnvironment.getApplication();
        String id=LocalUsers.add(app,"Лена");
        assertTrue(LocalUsers.select(app,id));
        try(ActivityController<TranslatorActivity> c=Robolectric.buildActivity(TranslatorActivity.class).setup()){
            Activity a=c.get();View v=root(a);
            find(v,"Ещё").performClick();
            String[] labels={"Авто","Быстро","Два варианта","Авто"};
            String[] ids={"auto","fast","beam"};
            for(int n=0;n<3;n++){
                find(v,"NLLB · "+labels[n]).performClick();
                Shadows.shadowOf(Looper.getMainLooper()).idle();
                AlertDialog menu=(AlertDialog)ShadowDialog.getLatestDialog();
                assertEquals(3,menu.getListView().getCount());
                Shadows.shadowOf(menu).clickOnItem((n+1)%3);
                assertEquals(ids[(n+1)%3],LocalUsers.prefs(a,"translate46").getString("decode493",""));
                assertNotNull(find(v,"NLLB · "+labels[n+1]));
            }
            assertFalse(app.getSharedPreferences("translate46",0).contains("decode493"));
        }
    }
    private static void capture(int w,int h,String theme,String label)throws Exception{
        Context app=RuntimeEnvironment.getApplication();
        LocalUsers.rename(app,LocalUsers.OWNER,"Анна");
        LocalUsers.prefs(app,"atlas.one.launcher").edit().putString("theme",theme).apply();
        try(ActivityController<TranslatorActivity> c=Robolectric.buildActivity(TranslatorActivity.class).setup()){
            Activity a=c.get();View v=root(a);type(v);
            for(boolean dialog:new boolean[]{false,true}){
                if(dialog)find(v,"Диалог").performClick();
                v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));
                v.layout(0,0,w,h);
                assertTrue(user(a).getHeight()>=48);assertNotNull(find(v,"Анна"));
                assertTrue(find(v,"⇄").getHeight()>=48);assertTrue(find(v,"⇄").getWidth()>=48);
                int[] src=new int[2],dst=new int[2];
                field(v,"Введите текст").getLocationInWindow(src);field(v,"Здесь появится перевод").getLocationInWindow(dst);
                if(w>=700)assertTrue(src[0]<dst[0]);else assertTrue(src[1]<dst[1]);
                String dir=System.getenv("SCREENSHOTS");
                if(dir!=null){
                    Bitmap shot=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                    v.draw(new Canvas(shot));
                    try(FileOutputStream f=new FileOutputStream(new File(dir,"translator-493-"+label+(dialog?"-dialog":"")+".png"))){
                        assertTrue(shot.compress(Bitmap.CompressFormat.PNG,100,f));
                    }finally{shot.recycle();}
                }
            }
        }
    }
    @Test public void lightPhone()throws Exception{capture(392,820,"Светлая","phone");}
    @Test @Config(qualifiers="w320dp-h650dp-port-mdpi")
    public void narrowAmoled()throws Exception{capture(320,650,"AMOLED","narrow");}
    @Test @Config(qualifiers="w320dp-h820dp-port-mdpi")
    public void largeText()throws Exception{RuntimeEnvironment.setFontScale(1.5f);capture(320,820,"Светлая","large");}
    @Test @Config(qualifiers="w960dp-h720dp-land-mdpi")
    public void darkTablet()throws Exception{capture(960,720,"Тёмная","tablet");}
}
