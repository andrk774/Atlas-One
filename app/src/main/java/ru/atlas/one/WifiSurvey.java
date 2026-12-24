package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;
import ru.tools.FieldDialog;

/** Coordinates on a local sketch, never geographic coordinates or access point identifiers. */
final class WifiSurvey {
    final Activity a;
    final SharedPreferences prefs;
    final JSONArray samples;
    WifiSurvey(Activity a){
        this.a=a;prefs=a.getSharedPreferences("wifi_points",0);
        JSONArray data;
        try{data=new JSONArray(prefs.getString("points","[]"));}catch(Exception e){data=new JSONArray();}
        samples=data;
    }
    static String summary(JSONArray items){
        Map<String,List<Integer>> groups=new TreeMap<>();
        for(int i=0;i<items.length();i++){
            JSONObject p=items.optJSONObject(i);if(p==null)continue;
            String k=p.optString("label")+" · "+p.optString("band");
            groups.computeIfAbsent(k,x->new ArrayList<>()).add(p.optInt("signal"));
        }
        StringBuilder b=new StringBuilder();
        for(String k:groups.keySet()){
            List<Integer> list=groups.get(k);
            b.append(k).append('\n').append(WifiActivity.describeSignal(list.stream().mapToInt(v->v).toArray(),list.size())).append("\n\n");
        }
        for(int i=items.length()-1;i>=0;i--){
            JSONObject p=items.optJSONObject(i);if(p==null)continue;
            b.append(i+1).append(". ").append(p.optString("label")).append(" · ").append(p.optInt("signal")).append(" дБм · ")
                .append(java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(p.optLong("time")))).append('\n');
        }
        return b.toString();
    }
    static String csv(JSONArray items,long from,long until){
        StringBuilder b=new StringBuilder("unix_ms,band_mhz,rssi_dbm,observed_s\n");
        for(int i=0;i<items.length();i++){
            JSONObject p=items.optJSONObject(i);if(p==null)continue;
            long t=p.optLong("time");if(t<from||t>=until)continue;
            int f=p.optInt("mhz"),band=f>=5925?6000:f>=4900?5000:f>=2400?2400:0;
            b.append(t).append(',').append(band).append(',').append(p.optInt("signal")).append(',').append(Math.max(0,p.optLong("seconds"))).append('\n');
        }
        return b.toString();
    }
    private void export(){
        Calendar c=Calendar.getInstance();
        new DatePickerDialog(a,(v,y,m,d)->{
            Calendar day=new GregorianCalendar(y,m,d);long from=day.getTimeInMillis();day.add(Calendar.DAY_OF_MONTH,1);
            String data=csv(samples,from,day.getTimeInMillis());
            if(data.indexOf('\n')==data.length()-1){toast("За этот день нет проб");return;}
            new FieldDialog(a).setTitle("Обезличенная сводка").setItems(new String[]{"Сохранить CSV","Поделиться текстом"},(d0,n)->{
                if(n==0&&a instanceof WifiActivity){((WifiActivity)a).saveSurvey(data);return;}
                try{a.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,data),"Сводка без имён и адресов"));}
                catch(RuntimeException e){toast("Нет приложения для отправки");}
            }).show();
        },c.get(Calendar.YEAR),c.get(Calendar.MONTH),c.get(Calendar.DAY_OF_MONTH)).show();
    }
    void toast(String s){Toast.makeText(a,s,Toast.LENGTH_SHORT).show();}
    void open(java.util.function.LongSupplier duration){
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);
        TextView advice=new TextView(a);
        advice.setText("Коснитесь схемы, назовите место и сделайте пробу. Последние 150 точек сохраняются на телефоне. В CSV время связи отсчитывается только при открытом экране Wi-Fi.");
        box.addView(advice);
        float[] xy={.5f,.5f};
        Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
        View map=new View(a){
            protected void onDraw(Canvas c){
                int w=getWidth(),h=getHeight();
                c.drawColor(0xff17283b);pen.setColor(0xff335069);
                for(int i=1;i<8;i++){c.drawLine(i*w/8,0,i*w/8,h,pen);c.drawLine(0,i*h/8,w,i*h/8,pen);}
                float r=11*getResources().getDisplayMetrics().density;
                pen.setTextAlign(Paint.Align.CENTER);pen.setTextSize(r);
                for(int i=0;i<samples.length();i++){
                    JSONObject p=samples.optJSONObject(i);if(p==null)continue;
                    float x=(float)p.optDouble("x")*w,y=(float)p.optDouble("y")*h;
                    pen.setColor(p.optInt("signal")>=-67?0xff6ce2c0:0xffffb453);c.drawCircle(x,y,r,pen);
                    pen.setColor(Color.BLACK);c.drawText(""+(i+1),x,y+r/3,pen);
                }
                pen.setStyle(Paint.Style.STROKE);pen.setColor(Color.WHITE);pen.setStrokeWidth(3);c.drawCircle(xy[0]*w,xy[1]*h,1.4f*r,pen);pen.setStrokeWidth(1);pen.setStyle(Paint.Style.FILL);
            }
            public boolean onTouchEvent(MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_UP){
                    xy[0]=Math.max(.06f,Math.min(.94f,e.getX()/getWidth()));
                    xy[1]=Math.max(.10f,Math.min(.90f,e.getY()/getHeight()));invalidate();performClick();
                }return true;
            }
        };
        map.setContentDescription("Схема помещения, начальная точка в центре");
        box.addView(map,-1,(int)(196*a.getResources().getDisplayMetrics().density));
        EditText label=new EditText(a);label.setHint("Например, у окна");label.setSingleLine();box.addView(label);
        TextView history=new TextView(a);history.setText(summary(samples));
        Button channels=new Button(a);channels.setText("Каналы и перекрытия");box.addView(channels);
        channels.setOnClickListener(v->{
            WifiState current=WifiState.read(a);
            String found=current.wifi?ChannelSurvey.read(a,current.mhz):"Подключитесь к Wi-Fi";
            new FieldDialog(a).setTitle("Каналы · "+java.text.DateFormat.getTimeInstance().format(new Date()))
                .setMessage(found).setPositiveButton("Готово",null).show();
        });
        Button add=new Button(a);add.setText("Измерить здесь");box.addView(add);
        add.setOnClickListener(v->{
            String name=label.getText().toString().trim();
            if(name.isEmpty()||name.length()>36){label.setError("От 1 до 36 символов");return;}
            WifiState s=WifiState.read(a);if(!s.wifi||s.rssi>=0||s.rssi< -126){toast("Нет измерения Wi-Fi");return;}
            try{
                samples.put(new JSONObject().put("label",name).put("time",System.currentTimeMillis()).put("x",xy[0]).put("y",xy[1])
                    .put("channels",ChannelSurvey.read(a,s.mhz)).put("signal",s.rssi).put("band",s.band()).put("mhz",s.mhz).put("seconds",duration.getAsLong()));
                while(samples.length()>150)samples.remove(0);
                prefs.edit().putString("points",samples.toString()).apply();history.setText(summary(samples));map.invalidate();
            }catch(JSONException err){toast("Ошибка сохранения точки");}
        });
        Button places=new Button(a);places.setText("Сравнить каналы по местам");box.addView(places);
        places.setOnClickListener(v->{
            if(samples.length()==0){toast("Добавьте пробу на карте");return;}
            String[] names=new String[samples.length()];
            for(int i=0;i<names.length;i++){
                JSONObject item=samples.optJSONObject(names.length-1-i);
                names[i]=item==null?"Нет данных":item.optString("label")+" · "+java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(item.optLong("time")));
            }
            new FieldDialog(a).setTitle("Замеры каналов").setItems(names,(d,i)->{
                JSONObject item=samples.optJSONObject(names.length-1-i);
                if(item!=null)new FieldDialog(a).setTitle(names[i]).setMessage(item.optString("channels","В старой пробе нет данных о каналах")).setPositiveButton("Готово",null).show();
            }).show();
        });
        box.addView(history);ScrollView sc=new ScrollView(a);sc.addView(box);
        new FieldDialog(a).setTitle("Карта сигнала").setView(sc).setPositiveButton("Готово",null)
          .setNeutralButton("CSV",(x,i)->export()).setNegativeButton("Очистить",(x,i)->new FieldDialog(a).setTitle("Удалить все точки?")
          .setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,n)->{prefs.edit().remove("points").apply();}).show()).show();
    }
    static URL endpoint(String value)throws Exception{
        URI address=new URI(value.trim());
        if(!"https".equalsIgnoreCase(address.getScheme())||address.getHost()==null||address.getUserInfo()!=null||
            address.getQuery()!=null||address.getFragment()!=null||address.getPort()!=-1&&address.getPort()!=443)throw new IllegalArgumentException();
        return address.toURL();
    }
    static String times(List<Long> ms,int timeouts,int errors){
        Collections.sort(ms);int n=ms.size();
        return (n==0?"Нет ответов":n+" отв. · медиана "+((ms.get((n-1)/2)+ms.get(n/2))/2.0)+" мс · P95 "+ms.get((95*n+99)/100-1)+" мс")
          +"\nТайм-ауты "+timeouts+" · ошибки "+errors;
    }
    volatile boolean stopped;
    volatile HttpsURLConnection current;
    void cancel(){stopped=true;HttpsURLConnection h=current;if(h!=null)h.disconnect();}
    String check(Network network,URL url,String status){
        String result="Android · "+status+"\n";if(network==null)return result+"Активное соединение отсутствует";
        try{network.getAllByName(url.getHost());result+="DNS · адрес получен\n";}catch(Exception e){return result+"DNS · имя не разрешено\nHTTPS · проверка пропущена";}
        List<Long> ms=new ArrayList<>();int errors=0,timeout=0;String codes="";
        for(int i=0;i<5&&!stopped;i++){
            long begin=SystemClock.elapsedRealtime();
            try{
                HttpsURLConnection h=(HttpsURLConnection)network.openConnection(url);current=h;
                if(stopped)break;
                h.setRequestMethod("HEAD");h.setInstanceFollowRedirects(false);h.setUseCaches(false);
                h.setConnectTimeout(3500);h.setReadTimeout(3500);
                int code=h.getResponseCode();
                if(code<100)throw new java.io.IOException();
                codes+=code+" ";ms.add(SystemClock.elapsedRealtime()-begin);
            }catch(SocketTimeoutException e){timeout++;}catch(Exception e){errors++;}
            finally{if(current!=null)current.disconnect();current=null;}
        }
        return result+"HTTPS · "+(codes.isEmpty()?"нет ответа":codes)+"\n"+times(ms,timeout,errors);
    }
}
