package ru.atlas.one;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import ru.tools.FieldDialog;
import ru.tools.Fields;

/** Shared local-user selector for the dashboard and translator. */
public final class UserPicker {
    private static final int FULL=-1, WRAP=-2;
    private final Activity activity;
    private final Runnable onChanged;
    private final LinearLayout users;
    private final AlertDialog picker;

    public static void show(Activity activity,Runnable onChanged){
        if(!activity.isFinishing()&&!activity.isDestroyed())new UserPicker(activity,onChanged).picker.show();
    }

    private UserPicker(Activity activity,Runnable onChanged){
        this.activity=activity;
        this.onChanged=onChanged;
        LinearLayout content=Fields.body(activity);
        users=new LinearLayout(activity);users.setOrientation(LinearLayout.VERTICAL);
        content.addView(users,FULL,WRAP);
        TextView details=Fields.note(activity,"Рабочий стол, переводчик и карточки во «Фразе» у каждого свои. Остальные данные общие. Для смены пользователя пароль не нужен.");
        details.setPaddingRelative(dp(2),dp(16),dp(2),dp(5));
        content.addView(details,FULL,WRAP);
        picker=new FieldDialog(activity).setTitle("Пользователи").setView(content).create();
        refresh();
    }

    private int dp(int size){return Design.dp(activity,size);}

    public static TextView avatar(Activity activity,String id){
        String name=LocalUsers.name(activity,id);
        TextView letter=new TextView(activity);
        letter.setText(name.isEmpty()?"?":new String(Character.toChars(Character.toUpperCase(name.codePointAt(0)))));
        letter.setGravity(Gravity.CENTER);letter.setTypeface(Typeface.DEFAULT_BOLD);
        letter.setTextColor(Color.WHITE);letter.setIncludeFontPadding(false);
        letter.setAutoSizeTextTypeUniformWithConfiguration(10,18,1,TypedValue.COMPLEX_UNIT_SP);
        letter.setBackground(Design.panel(activity,LocalUsers.color(activity,id),0,48));
        letter.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return letter;
    }

    private TextView action(String label,int ink,int surface){
        TextView button=new TextView(activity);
        button.setText(label);button.setTextSize(16);button.setTextColor(ink);
        button.setTypeface(Typeface.DEFAULT_BOLD);button.setGravity(Gravity.CENTER);
        button.setPadding(dp(12),dp(12),dp(12),dp(12));button.setMinHeight(dp(52));
        button.setFocusable(true);button.setBackground(Design.action(activity,surface,0,ink,16));
        return button;
    }

    private void refresh(){
        users.removeAllViews();
        List<String> ids=LocalUsers.ids(activity);
        String active=LocalUsers.active(activity);
        row(active,true);
        for(String id:ids)if(!id.equals(active))row(id,false);
        if(ids.size()<LocalUsers.LIMIT){
            TextView add=action("Добавить пользователя",Color.WHITE,Fields.BLUE);
            add.setTag("user-add");
            add.setCompoundDrawablesRelative(Design.glyph(activity,R.drawable.bt_add,Color.WHITE,22),null,null,null);
            add.setCompoundDrawablePadding(dp(8));
            add.setOnClickListener(v->edit(null));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(FULL,WRAP);
            lp.topMargin=dp(14);users.addView(add,lp);
        }else users.addView(Fields.note(activity,"Создано 8 пользователей. Чтобы добавить нового, удалите один из неактивных профилей."));
    }

    private void row(String id,boolean active){
        String name=LocalUsers.name(activity,id);
        boolean owner=LocalUsers.OWNER.equals(id);
        int accent=Fields.BLUE;
        LinearLayout card=new LinearLayout(activity);card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPaddingRelative(dp(4),dp(4),dp(4),dp(4));
        card.setBackground(Design.panel(activity,active?Fields.TINT:Fields.PAPER,active?accent:Fields.RULE,18));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(FULL,WRAP);lp.topMargin=dp(8);
        users.addView(card,lp);

        LinearLayout select=new LinearLayout(activity);select.setGravity(Gravity.CENTER_VERTICAL);
        select.setPaddingRelative(dp(8),dp(8),dp(3),dp(8));select.setMinimumHeight(dp(58));
        select.setTag("user-select:"+id);
        select.setSelected(active);
        select.setContentDescription(name+(owner&&!"Владелец".equals(name)?", владелец":"")+
            (active?", текущий пользователь":", переключиться"));
        select.setBackground(Design.action(activity,Color.TRANSPARENT,0,accent,14));
        select.setFocusable(true);
        select.setOnClickListener(v->{if(active)picker.dismiss();else select(id);});
        card.addView(select,new LinearLayout.LayoutParams(0,WRAP,1));
        select.addView(avatar(activity,id),dp(40),dp(40));
        LinearLayout labels=new LinearLayout(activity);labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPaddingRelative(dp(10),0,0,0);
        labels.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        select.addView(labels,new LinearLayout.LayoutParams(0,WRAP,1));
        TextView title=new TextView(activity);title.setText(name);title.setTextColor(Fields.INK);
        title.setTypeface(Typeface.DEFAULT_BOLD);title.setTextSize(17);
        title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);labels.addView(title,FULL,WRAP);
        TextView status=new TextView(activity);status.setTextSize(13);
        status.setTextColor(active?accent:Fields.LABEL);
        status.setText(active?"Выбран":owner&&!"Владелец".equals(name)?"Владелец":"Выбрать");
        if(active){
            status.setCompoundDrawablesRelative(Design.glyph(activity,R.drawable.bt_done,accent,16),null,null,null);
            status.setCompoundDrawablePadding(dp(4));
        }
        labels.addView(status,FULL,WRAP);

        ImageButton edit=new ImageButton(activity);edit.setTag("user-edit:"+id);
        edit.setImageDrawable(Design.glyph(activity,R.drawable.atlas_edit,accent,21));
        edit.setContentDescription("Изменить пользователя • "+name);
        edit.setBackground(Design.action(activity,Color.TRANSPARENT,0,accent,14));
        edit.setOnClickListener(v->edit(id));
        card.addView(edit,dp(48),dp(48));
    }

    private void select(String id){
        if(!LocalUsers.select(activity,id)){
            Toast.makeText(activity,"Не удалось сменить пользователя",Toast.LENGTH_LONG).show();
            refresh();return;
        }
        picker.dismiss();onChanged.run();
    }

    private void edit(String id){
        boolean creating=id==null;
        LinearLayout form=Fields.body(activity);
        EditText input=new EditText(Fields.light(activity));
        input.setTag("user-name");Fields.label(input,"Имя");
        input.setHint("Например, Анна");input.setSingleLine();
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setSaveEnabled(false);input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        if(!creating){input.setText(LocalUsers.name(activity,id));input.selectAll();}
        form.addView(input,FULL,WRAP);
        AlertDialog dialog=new FieldDialog(activity).setTitle(creating?"Новый пользователь":"Изменить имя")
            .setView(form).setPositiveButton(creating?"Создать":"Сохранить",null).setNegativeButton("Отмена",null).create();
        if(!creating&&!LocalUsers.OWNER.equals(id)&&!id.equals(LocalUsers.active(activity))){
            TextView remove=action("Удалить пользователя",0xffa52632,0xffffedef);
            remove.setTag("user-remove");
            remove.setOnClickListener(v->confirmRemoval(id,dialog));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(FULL,WRAP);lp.topMargin=dp(18);
            form.addView(remove,lp);
        }
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String name=input.getText().toString().trim();
            if(name.isEmpty()){input.setError("Введите имя");return;}
            try{
                if(creating){
                    String created=LocalUsers.add(activity,name);
                    dialog.dismiss();select(created);
                }else{
                    if(!LocalUsers.rename(activity,id,name)){input.setError("Не удалось сохранить имя");return;}
                    dialog.dismiss();
                    if(id.equals(LocalUsers.active(activity))){picker.dismiss();onChanged.run();}
                    else refresh();
                }
            }catch(IllegalArgumentException invalid){input.setError(invalid.getMessage());}
        });
        input.setOnEditorActionListener((v,action,event)->action==EditorInfo.IME_ACTION_DONE&&dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick());
    }

    private void confirmRemoval(String id,AlertDialog editor){
        new FieldDialog(activity).setTitle("Удалить пользователя «"+LocalUsers.name(activity,id)+"»?")
            .setMessage("Настройки рабочего стола, данные переводчика и карточки во «Фразе» этого пользователя будут удалены без восстановления. Общие данные останутся.")
            .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,which)->{
                if(!LocalUsers.remove(activity,id))
                    Toast.makeText(activity,"Не удалось удалить пользователя",Toast.LENGTH_LONG).show();
                editor.dismiss();refresh();
            }).show();
    }
}
