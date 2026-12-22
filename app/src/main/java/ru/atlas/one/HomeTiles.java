package ru.atlas.one;

import android.content.SharedPreferences;
import java.util.*;

/**
 * A folder is an ordered subset of sections with the same name. The flat order remains
 * usable by older builds, search, favorites and recents, even when a folder is hidden.
 */
final class HomeTiles {
    private final SharedPreferences prefs;
    HomeTiles(SharedPreferences prefs) { this.prefs=prefs; }

    static final class Item {
        final String folder;
        final List<Section> members = new ArrayList<>();
        Item(String name) { folder=name; }
        Section first() { return members.get(0); }
        boolean grouped() { return !folder.isEmpty(); }
        String label() { return grouped() ? folder : first().label; }
        String tag() { return grouped() ? "folder:"+folder : first().name(); }
    }

    String folder(Section s) {
        String manual=prefs.getString("folder."+s.name(),"");if(!manual.isEmpty())return manual;
        String key="auto."+prefs.getInt("layout.active",0);
        String query=prefs.getString(key,"");
        return !query.isEmpty()&&s.matches(query)&&!prefs.getBoolean(key+"."+s.name(),false)?"⌕ "+query:"";
    }
    List<Section> order() { return Dashboard.order(prefs.getString("order","")); }

    List<Item> items(List<Section> visible, boolean group) {
        List<Item> items=new ArrayList<>();
        Map<String,Item> folders=new HashMap<>();
        for (Section s:visible) {
            String name=group ? folder(s) : "";
            Item item=folders.get(name);
            if (item==null) {
                item=new Item(name);
                items.add(item);
                if (!name.isEmpty()) folders.put(name,item);
            }
            item.members.add(s);
        }
        return items;
    }

    // Move an entire group, including hidden members. Unrelated hidden items stay in order.
    void move(Item source, Item target) {
        if (source.tag().equals(target.tag())) return;
        List<Item> all=items(order(),true);
        int from=-1,to=-1;
        for (int i=0;i<all.size();i++) {
            if (all.get(i).tag().equals(source.tag())) from=i;
            if (all.get(i).tag().equals(target.tag())) to=i;
        }
        if (from<0 || to<0) return;
        all.add(to,all.remove(from));
        List<Section> flat=new ArrayList<>();
        for (Item item:all) flat.addAll(item.members);
        if(LayoutProfiles.locked(prefs))return;
        LayoutProfiles.before(prefs).putString("order",android.text.TextUtils.join(",",flat)).apply();
    }

    String validate(String current,String name) {
        if (name.isEmpty() || name.length()>32 || name.chars().anyMatch(Character::isISOControl))
            return "Введите название от 1 до 32 символов";
        for (Section s:Section.values()) {
            String other=folder(s);
            if (!other.equals(current) && other.equalsIgnoreCase(name)) return "Такая папка уже есть";
        }
        return null;
    }

    void assign(String current, String name, Set<Section> members) {
        if(LayoutProfiles.locked(prefs))return;
        SharedPreferences.Editor editor=LayoutProfiles.before(prefs);
        for (Section s:Section.values()) {
            String key="folder."+s.name();
            if (members.contains(s)) editor.putString(key,name);
            else if (!current.isEmpty() && current.equals(folder(s))) editor.remove(key);
        }
        editor.apply();
    }

    static Integer parseColor(String text) {
        String hex=text.trim();
        if (!hex.matches("#?[0-9A-Fa-f]{6}")) return null;
        return 0xff000000 | Integer.parseInt(hex.substring(hex.length()-6),16);
    }

    int color(Section s) { return prefs.getInt("color."+s.name(),0); }
    void color(Section s,int color) {
        if(LayoutProfiles.locked(prefs))return;
        SharedPreferences.Editor edit=LayoutProfiles.before(prefs);
        if (color==0) edit.remove("color."+s.name());
        else edit.putInt("color."+s.name(),color);
        edit.apply();
    }
}
