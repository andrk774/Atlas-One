package ru.volna;

import android.app.*;
import ru.tools.Fields;
import ru.tools.ChoiceList;
import ru.tools.FieldDialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import java.util.function.IntConsumer;
import java.util.*;

final class Drop {
    static final String[] shapes={"Прямоугольная","Скруглённая","Мягкие углы"};
    static final String[] looks={"Светлая","Полупрозрачная","Контурная"};
    static final String[] sizes={"Компактные","Стандартные","Крупные"};
    static final String[] keys={"shape","look","density"};
    static final String[][] labels={shapes,looks,sizes};
    static int value(Screen s,int n){return Math.min(2,Math.max(0,s.prefs().getInt(keys[n],n==1?0:1)));}
    static int rowHeight(Screen s){return s.dp(new int[]{48,54,66}[value(s,2)]);}
    static GradientDrawable surface(Screen s){
        int look=value(s,1);
        int bg=look==1?0xf5ffffff:Fields.PAPER;
        GradientDrawable panel=s.bg(bg);
        panel.setCornerRadius(s.dp(new int[]{3,16,27}[value(s,0)]));
        panel.setStroke(s.dp(look==2?2:1),look==2?Fields.BLUE:Fields.RULE);
        return panel;
    }
    static void settings(Home s){
        ChoiceList menu=new ChoiceList(new String[]{shapes[value(s,0)],looks[value(s,1)],sizes[value(s,2)]})
            .captions("Форма","Стиль","Строки");
        present(s,"Выпадающие списки",menu,i->{
            show(s,null,new String[]{"Форма","Стиль","Высота строк"}[i],labels[i],value(s,i),n->{
                s.prefs().edit().putInt(keys[i],n).apply();settings(s);
            });
        });
    }
    static void show(Screen s,View anchor,String title,String[] items,int checked,IntConsumer select){
        if(items.length==0){s.hint("Список пуст");return;}
        ChoiceList rows=new ChoiceList(items).selected(checked);
        if(items==Style.names){
            int[] dots=new int[items.length];
            for(int i=0;i<items.length;i++)dots[i]=0xff000000|Style.colors[i][2];
            rows.colors(dots);
        }
        present(s,title,rows,select);
    }
    private static void present(Screen s,String title,ChoiceList rows,IntConsumer action){
        if(s.isFinishing()||s.isDestroyed())return;
        rows.density(rowHeight(s),new int[]{14,15,18}[value(s,2)]);
        AlertDialog dialog=new FieldDialog(s).setTitle(title).setAdapter(rows,(d,i)->{
            if(!s.isFinishing()&&!s.isDestroyed())action.accept(i);
        }).create();
        dialog.getWindow().setBackgroundDrawable(surface(s));
        dialog.show();
        if(!s.flag("eco"))s.reveal(dialog.getListView());
    }
    static void models(Screen s,EditText input,int id){
        String[][] choices={{},{"gpt-4o-mini","gpt-4.1-mini","gpt-4.1"},{"gemini-2.5-flash","gemini-2.5-pro"},{"claude-sonnet-4-6","claude-opus-4-6"},{},
            {"openai/gpt-4o-mini","openai/gpt-4.1-mini","google/gemini-2.5-flash","anthropic/claude-sonnet-4.6"},
            {"qwen4-35b-a3b","gpt-oss-120b","gpt-oss-20b"}};
        if(choices[id].length==0)return;
        String[] options=choices[id];
        show(s,input,"Примеры моделей",options,Arrays.asList(options).indexOf(input.getText().toString()),i->{input.setText(options[i]);input.setSelection(input.length());});
    }
}
