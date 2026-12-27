package ru.tools;

import android.app.AlertDialog;
import android.app.Dialog;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowDialog;
import static ru.tools.AtlasAi41Test.find;
import static ru.tools.KnowledgeUi43Test.ready;
import static ru.tools.KnowledgeStore.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk={28,35})
public class KnowledgeFlows431Test {
    private ActivityController<Knowledge> open()throws Exception {
        ActivityController<Knowledge> c=Robolectric.buildActivity(Knowledge.class).setup();
        ready(c.get());
        return c;
    }
    private EditText field(Knowledge a,String label){
        View v=find(a.list,label);
        assertNotNull(label,v);
        return a.list.findViewById(v.getLabelFor());
    }
    private void tap(Knowledge a,String name)throws Exception{
        View v=find(a.list,name);
        assertNotNull(name,v);
        while(!v.isClickable())v=(View)v.getParent();
        v.performClick();ready(a);
    }
    private void populate(Knowledge a)throws Exception{
        a.save(Doc.text("note","Озеро","Север и юг",""),a::home);ready(a);
        field(a,"Поиск по материалам").setText("север");
        tap(a,"Найти и спросить ИИ");
        assertEquals(1,a.matched.size());a.lastAnswer="Старый ответ";a.search();
    }
    @Test public void failedQueryCannotReuseOldEvidence()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();populate(a);
            field(a,"Ваш вопрос").setText("...");
            tap(a,"Искать на телефоне");
            assertTrue(a.status.getText().toString().contains("Введите слово"));
            assertTrue(a.matched.isEmpty());assertEquals("",a.lastAnswer);
            assertNull(find(a.list,"Подготовить ответ с источниками"));
            field(a,"Ваш вопрос").setText("юг");tap(a,"Искать на телефоне");
            assertEquals(1,a.matched.size());
        }
    }
    @Test public void changingInputInvalidatesAnswerImmediately()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();populate(a);
            field(a,"Ваш вопрос").setText("Другой вопрос");
            assertTrue(a.matched.isEmpty());assertEquals("",a.lastAnswer);
            assertNull(find(a.list,"Старый ответ"));
            assertNull(find(a.list,"Подготовить ответ с источниками"));
        }
    }
    @Test public void preventDiscardAndRestoreOnRecreation()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();tap(a,"Библиотека");tap(a,"Создать заметку");
            field(a,"Название").setText("Задачи");
            field(a,"Текст").setText("  строка 1\n    план\n");
            a.back();
            Dialog d=ShadowDialog.getLatestDialog();assertTrue(d instanceof AlertDialog && d.isShowing());
            d.cancel();Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertEquals("Задачи",field(a,"Название").getText().toString());
            c.recreate();a=c.get();ready(a);
            assertEquals("  строка 1\n    план\n",field(a,"Текст").getText().toString());
            tap(a,"Сохранить");assertEquals(1,a.docs.size());
            tap(a,"Задачи");assertNotNull(find(a.list,"  строка 1\n    план\n"));
            c.recreate();a=c.get();ready(a);assertNull(find(a.list,"Текст"));assertEquals(1,a.docs.size());
        }
    }
    @Test public void explicitDiscardAndEmptyNoteExit()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();a.note("","");a.back();assertNotNull(find(a.list,"Создать заметку"));
            a.note("","");field(a,"Текст").setText("Не сохранять");a.back();
            Dialog d=ShadowDialog.getLatestDialog();assertTrue(d instanceof AlertDialog && d.isShowing());
            ((AlertDialog)d).getButton(Dialog.BUTTON_POSITIVE).performClick();
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertNotNull(find(a.list,"Создать заметку"));assertTrue(a.docs.isEmpty());
        }
    }
    @Test public void completedCourseDoesNotDuplicateInTraining()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();a.demo();ready(a);
            tap(a,"Открыть улицу без сети на нужном масштабе");tap(a,"−20°");tap(a,"Четыре");a.back();
            int count=0;
            for(int i=0;i<a.list.getChildCount();i++)if(find(a.list.getChildAt(i),"Карты без интернета")!=null)count++;
            assertEquals(1,count);tap(a,"Карты без интернета");tap(a,"Пройти ещё раз");
            assertNotNull(find(a.list,"Урок 1 из 3"));
        }
    }
    @Test public void previewContainsLateMatch()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();String body=String.join(" ",Collections.nCopies(75,"книга"))+" берёза у реки";
            a.save(Doc.text("note","Текст",body,""),a::home);ready(a);
            a.question="береза";a.runSearch();ready(a);
            assertEquals(1,a.matched.size());
            assertTrue(containsPreview(a.list,"берёза"));
        }
    }
    private boolean containsPreview(View v,String token){
        if(v instanceof TextView && ((TextView)v).getText().toString().contains(token))return true;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)
            if(containsPreview(((ViewGroup)v).getChildAt(i),token))return true;
        return false;
    }
    @Test public void linkOnlyResultDoesNotOfferUnsupportedAnswer()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();
            a.save(new Doc("file-a","pdf","Атлас.pdf","","content://books/a",1900),a::home);ready(a);
            a.question="атлас";a.runSearch();ready(a);
            assertNotNull(find(a.list,"[1] Атлас.pdf"));
            assertNull(find(a.list,"Подготовить ответ с источниками"));
        }
    }
    @Test public void thirteenthHitCanBeOpenedAndReturnedTo()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();
            try(KnowledgeStore store=new KnowledgeStore(a)){
                for(int i=0;i<13;i++)store.put(Doc.text("note","Книга "+i,"абзац "+i,""));
            }
            a.question="книга";a.runSearch();ready(a);assertEquals(13,a.matched.size());
            String name="[13] "+a.matched.get(12).title;
            tap(a,"Следующие результаты");tap(a,name);a.back();
            assertNotNull(find(a.list,name));tap(a,"Предыдущие результаты");
            assertNotNull(find(a.list,"[1] "+a.matched.get(0).title));
        }
    }
    @Test public void mixedEvidenceKeepsOriginalNumbersAndLimit(){
        List<Hit> hits=new ArrayList<>();
        hits.add(new Hit(new Doc("ref","pdf","Карты.pdf","","content://books/ref",300),"",1));
        for(int i=2;i<=6;i++)hits.add(new Hit(Doc.text("note","Заметка "+i,"Текст",""),"Текст",1));
        String prompt=KnowledgeStore.context(hits);
        assertFalse(prompt.contains("Карты.pdf"));
        for(int i=2;i<=5;i++)assertTrue(prompt.contains("["+i+"] Заметка "+i));
        assertFalse(prompt.contains("[6]"));
    }
    @Test public void failedNoteValidationPreservesText()throws Exception{
        try(ActivityController<Knowledge> c=open()){
            Knowledge a=c.get();a.note("","");
            EditText name=field(a,"Название"),body=field(a,"Текст");
            body.setText("Первый абзац");tap(a,"Сохранить");
            assertTrue(a.docs.isEmpty());assertEquals("Первый абзац",body.getText().toString());
            name.setText(String.join("",Collections.nCopies(241,"б")));tap(a,"Сохранить");
            assertNotNull(name.getError());assertTrue(a.docs.isEmpty());
            name.setText("Книга");tap(a,"Сохранить");assertEquals(1,a.docs.size());
        }
    }
}
