package ru.atlas.one;

import android.app.AlertDialog;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.view.Gravity;
import android.widget.*;
import java.util.*;
import ru.tools.ChoiceList;
import ru.tools.FieldDialog;
import ru.tools.Fields;

/** Tap targets mirror drag operations so the grid also works with a keyboard or remote. */
final class TileEditor {
    private final Dashboard owner;
    private final HomeTiles tiles;
    private final Runnable refresh;

    TileEditor(Dashboard owner, HomeTiles tiles, Runnable refresh) {
        this.owner=owner;
        this.tiles=tiles;
        this.refresh=refresh;
    }

    void options(HomeTiles.Item item,List<HomeTiles.Item> positions) {
        String[] actions=item.grouped()
            ? new String[]{"Переместить","Название и состав папки","Цвет плитки в папке","Расформировать папку"}
            : new String[]{"Переместить","Добавить в папку","Цвет плитки"};
        new FieldDialog(owner).setTitle(item.label()).setItems(actions,(dialog,i)->{
            switch(i) {
                case 0: move(item,positions); break;
                case 1:
                    if (item.grouped()) folder(item.folder,null);
                    else destination(item.first());
                    break;
                case 2:
                    if (!item.grouped()) colors(item.first());
                    else new FieldDialog(owner).setTitle("Выберите плитку")
                        .setAdapter(members(item),(d,n)->colors(item.members.get(n))).show();
                    break;
                case 3:
                    new FieldDialog(owner).setTitle("Расформировать папку?")
                        .setMessage("Плитки из папки «"+item.folder+"» вернутся на главный экран. Скрытые разделы останутся скрытыми.")
                        .setPositiveButton("Расформировать",(d,n)->{
                            tiles.assign(item.folder,"",Collections.emptySet());
                            refresh.run();
                        }).setNegativeButton("Отмена",null).show();
                    break;
            }
        }).show();
    }

    ChoiceList members(HomeTiles.Item item) {
        int count=item.members.size();
        String[] labels=new String[count];
        int[] icons=new int[count],colors=new int[count];
        for (int i=0;i<count;i++) {
            Section s=item.members.get(i);
            labels[i]=s.label;
            icons[i]=s.icon;
            int color=tiles.color(s);
            colors[i]=OnePalette.icon(color==0?s.tint:color,Fields.PAPER);
        }
        return new ChoiceList(labels).icons(icons).iconColors(colors);
    }

    private void move(HomeTiles.Item item,List<HomeTiles.Item> positions) {
        int count=positions.size();
        String[] names=new String[count],values=new String[count];
        for (int i=0;i<count;i++) {
            HomeTiles.Item dest=positions.get(i);
            names[i]="Место "+(i+1);
            values[i]=dest.grouped()?"Папка «"+dest.folder+"»":dest.label();
        }
        new FieldDialog(owner).setTitle("Переместить • "+item.label())
            .setAdapter(new ChoiceList(values).captions(names).selected(positions.indexOf(item)),(d,i)->{
                tiles.move(item,positions.get(i));
                refresh.run();
            }).show();
    }

    private void destination(Section section) {
        List<String> names=new ArrayList<>();
        names.add("Новая папка");
        for (HomeTiles.Item item:tiles.items(tiles.order(),true)) if (item.grouped()) names.add(item.folder);
        if (names.size()==1) { folder("",section); return; }
        new FieldDialog(owner).setTitle("Добавить в папку").setItems(names.toArray(new String[0]),(d,i)->{
            if (i==0) folder("",section);
            else folder(names.get(i),section);
        }).show();
    }

    void folder(String current,Section add) {
        LinearLayout box=Fields.body(owner);
        EditText name=new EditText(Fields.light(owner));
        name.setSingleLine(); name.setTag("folder-name"); name.setText(current);
        name.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        name.setHint("Например, Дом"); Fields.label(name,"Название"); box.addView(name);
        box.addView(Fields.heading(owner,"Плитки"));
        Map<Section,CheckBox> choices=new LinkedHashMap<>();
        for (Section s:tiles.order()) {
            String previous=tiles.folder(s);
            if (!previous.isEmpty() && !previous.equals(current)) continue;
            boolean hidden=owner.getSharedPreferences(OnePalette.PREFS,0).getBoolean("hide."+s.name(),false);
            if (hidden && previous.isEmpty()) continue;
            CheckBox check=new CheckBox(Fields.light(owner));
            check.setTag("member:"+s.name());
            check.setText(s.label+(hidden?" · скрыто":""));
            check.setChecked(s==add || !current.isEmpty() && previous.equals(current));
            choices.put(s,check); box.addView(check);
        }
        if (choices.isEmpty()) {
            Toast.makeText(owner,"Сначала уберите плитку из другой папки",Toast.LENGTH_LONG).show();
            return;
        }
        AlertDialog dialog=new FieldDialog(owner).setTitle(current.isEmpty()?"Новая папка":"Изменить папку")
            .setView(box).setPositiveButton("Сохранить",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String title=name.getText().toString().trim();
            String error=tiles.validate(current,title);
            if (error!=null) { name.setError(error); name.requestFocus(); return; }
            Set<Section> checked=EnumSet.noneOf(Section.class);
            choices.forEach((s,check)->{if(check.isChecked())checked.add(s);});
            if (checked.isEmpty()) {
                Toast.makeText(owner,"Выберите хотя бы одну плитку",Toast.LENGTH_SHORT).show();
                return;
            }
            tiles.assign(current,title,checked);
            dialog.dismiss();
            refresh.run();
        });
    }

    private void colors(Section s) {
        int color=tiles.color(s);
        int[] palette={color==0?s.tint:color,0xff4b8af5,0xff32b79b,0xffffb55c,0xffff8794,0xffa58afa,0xff506783,Fields.PAPER};
        String[] labels={"Свой цвет • #RRGGBB","Лазурный","Мята","Янтарь","Коралл","Сирень","Сланец","По умолчанию"};
        int checked=color==0?palette.length-1:0;
        for (int i=1;i<palette.length-1;i++) if (color==palette[i]) checked=i;
        new FieldDialog(owner).setTitle("Цвет • "+s.label)
            .setAdapter(new ChoiceList(labels).colors(palette).selected(checked),(d,i)->{
                if (i==0) { customColor(s,palette[0]); return; }
                tiles.color(s,i==palette.length-1?0:palette[i]);
                refresh.run();
            }).show();
    }

    private void customColor(Section s,int current) {
        LinearLayout body=Fields.body(owner);
        float density=owner.getResources().getDisplayMetrics().density;
        TextView preview=new TextView(owner);
        TextView contrast=Fields.note(owner,"");
        GradientDrawable sample=new GradientDrawable();
        sample.setCornerRadius(18*density);
        sample.setStroke(Math.max(1,Math.round(density)),Fields.RULE);
        preview.setBackground(sample);
        preview.setGravity(Gravity.CENTER);
        preview.setTextSize(16);preview.setMinHeight(Math.round(85*density));
        EditText value=new EditText(Fields.light(owner));
        value.setSingleLine(); value.setTag("tile-color");
        value.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence t,int start,int count,int after){}
            public void onTextChanged(CharSequence t,int start,int before,int count){}
            public void afterTextChanged(Editable text){
                Integer color=HomeTiles.parseColor(text.toString());
                sample.setColor(color==null?Fields.PAPER:color);
                preview.setTextColor(color==null?Fields.LABEL:OnePalette.foreground(color));
                preview.setText(color==null?"Введите цвет целиком":s.label);
                contrast.setText(color==null?"":"Контраст "+
                    String.format(Locale.getDefault(),"%.2f",androidx.core.graphics.ColorUtils.calculateContrast(OnePalette.foreground(color),color))+" к 1");
            }
        });
        value.setText(String.format(Locale.ROOT,"#%06X",current&0xffffff));
        value.selectAll(); Fields.label(value,"Цвет RGB");
        body.addView(value);body.addView(preview);body.addView(contrast);
        AlertDialog dialog=new FieldDialog(owner).setTitle("Свой цвет • "+s.label)
            .setView(body).setMessage("Шесть цифр или букв A–F, например #3367CC")
            .setPositiveButton("Применить",null).setNegativeButton("Отмена",null).show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            Integer color=HomeTiles.parseColor(value.getText().toString());
            if (color==null) { value.setError("Используйте формат #RRGGBB"); return; }
            tiles.color(s,color);
            dialog.dismiss();
            refresh.run();
        });
    }
}
