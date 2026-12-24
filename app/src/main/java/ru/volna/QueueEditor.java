package ru.volna;

import android.app.AlertDialog;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.util.ArrayDeque;
import org.json.JSONArray;
import ru.tools.*;

/** Track entries by identity, even if the same URI occurs twice in the queue. */
final class QueueEditor extends BaseAdapter {
    static final class Removed {
        final int at;final String url,title;final JSONArray entry;
        Removed(Controls q,int i){at=i;url=q.urls.remove(i);title=q.titles.remove(i);entry=q.entries.remove(i);}
        void insert(Controls q,int i){q.urls.add(i,url);q.titles.add(i,title);q.entries.add(i,entry);}
    }
    final ArrayDeque<Removed> undo=new ArrayDeque<>();
    final Controls q;final Player p;final Context context;
    final ListView rows;final Button restore;
    AlertDialog panel;
    boolean busy;
    QueueEditor(Controls q){
        this.q=q;p=q.p;context=Fields.light(p);rows=new ListView(context);restore=new Button(context);
    }
    void show(){
        LinearLayout body=new LinearLayout(context);body.setOrientation(LinearLayout.VERTICAL);
        rows.setAdapter(this);rows.setDividerHeight(0);
        body.addView(rows,-1,p.dp(Math.min(360,p.getResources().getConfiguration().screenHeightDp/2)));
        restore.setVisibility(View.GONE);
        restore.setOnClickListener(v->{
            if(busy||undo.isEmpty()||p.kids())return;
            Removed r=undo.pop();int at=Math.min(getCount(),r.at);r.insert(q,at);refresh();rows.setSelection(at);
        });
        body.addView(restore,-1,-2);
        panel=new FieldDialog(p).setTitle("Очередь • "+getCount()).setView(body).setPositiveButton("Готово",null).show();
    }
    void refresh(){
        q.persistQueue();notifyDataSetChanged();FieldDialog.updateTitle(panel,"Очередь • "+getCount());
        restore.setVisibility(undo.isEmpty()?View.GONE:View.VISIBLE);
        if(!undo.isEmpty())restore.setText("Вернуть · "+undo.peek().title);
    }
    @Override public int getCount(){return q.entries.size();}
    @Override public Object getItem(int i){return q.entries.get(i);}
    @Override public long getItemId(int i){return i;}
    @Override public View getView(int i,View reuse,ViewGroup parent){
        LinearLayout row=new LinearLayout(context);row.setGravity(Gravity.CENTER_VERTICAL);
        TextView track=new TextView(context);track.setText((i==q.index?"▶  ":"")+q.titles.get(i));
        track.setTextColor(i==q.index?Fields.BLUE:Fields.INK);track.setTextSize(16);track.setMinHeight(p.dp(54));
        track.setGravity(Gravity.CENTER_VERTICAL);track.setPadding(p.dp(8),p.dp(8),p.dp(4),p.dp(8));
        track.setFocusable(true);track.setOnClickListener(v->{
            if(busy||p.kids())return;
            p.choose(q.titles.get(i),new String[]{"Воспроизвести","Следующим"},action->{
                if(p.kids()||!panel.isShowing()||i>=getCount()||i==q.index)return;
                if(action==0){panel.dismiss();q.go(i);return;}
                Removed r=new Removed(q,i);
                r.insert(q,q.urls.indexOf(p.uri.toString())+1);refresh();
            });
        });
        row.addView(track,new LinearLayout.LayoutParams(0,-2,1));
        Button remove=new Button(context);remove.setText("×");remove.setTextSize(22);
        remove.setContentDescription("Убрать из очереди · "+q.titles.get(i));row.addView(remove,p.dp(48),p.dp(48));
        Object ref=getItem(i);
        remove.setOnClickListener(v->{
            if(busy||p.kids())return;
            busy=true;
            Runnable done=()->{
                busy=false;
                if(!panel.isShowing()||p.kids()||i>=getCount()||getItem(i)!=ref){
                    row.setTranslationX(0);row.setAlpha(1f);return;
                }
                undo.push(new Removed(q,i));refresh();
            };
            if(!StudioUI.motion(p)){done.run();return;}
            rows.setEnabled(false);
            row.animate().alpha(0).translationX(p.dp(24)).setDuration(140).start();
            rows.postDelayed(()->{
                rows.setEnabled(true);done.run();
                rows.post(()->{
                    for(int n=Math.max(0,i-rows.getFirstVisiblePosition());n<rows.getChildCount();n++){
                        View child=rows.getChildAt(n);child.setTranslationY(row.getHeight());
                        child.animate().translationY(0).setDuration(170).start();
                    }
                });
            },150);
        });
        return row;
    }
}
