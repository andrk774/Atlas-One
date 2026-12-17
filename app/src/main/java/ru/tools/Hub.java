package ru.tools;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.hardware.biometrics.BiometricPrompt;
import android.os.*;
import android.speech.RecognizerIntent;
import android.view.*;
import android.widget.*;
import android.net.Uri;
import java.util.*;
import java.io.*;
import java.net.*;
import java.util.function.Consumer;
import org.json.*;
public final class Hub {
    final Activity a;final SharedPreferences p;
    final String[] ru,en;final Runnable[] actions;
    static final int SPEAK=881,BACKUP=882,RESTORE=883;
    static final String[] themes={"AMOLED","Glass","Neon","Material You"};
    final int[] accents={0xffe8e8e8,0xff8cd9ff,0xff63ffc8,0xffd2baff};
    final int[] cards={0xff151515,0xc52a4059,0xff16203b,0xff2d293e};
    int tone;boolean eng,eco;
    public static SharedPreferences prefs(Context a){return a.getSharedPreferences("workspace_ui",0);}
    public Hub(Activity a,String r,String e,Runnable... arr){
        this.a=a;p=prefs(a);ru=r.split("[|]");en=e.split("[|]");actions=arr;
        if(ru.length!=arr.length||en.length!=arr.length)throw new IllegalArgumentException();
        update();
    }
    public boolean english(){return p.getBoolean("english",false);}
    public void update(){
        tone=Math.max(0,Math.min(3,p.getInt("theme",1)));eng=english();
        if(Build.VERSION.SDK_INT>=31)accents[3]=a.getColor(android.R.color.system_accent1_200);
        eco=a.getSystemService(PowerManager.class).isPowerSaveMode()||a.getSystemService(ActivityManager.class).isLowRamDevice();
    }
    public int accent(){return accents[tone];}
    public int background(){return new int[]{Color.BLACK,0xff101928,0xff080920,0xff1d1928}[tone];}
    String tr(String r,String e){return eng?e:r;}
    int dp(int i){return Math.round(i*a.getResources().getDisplayMetrics().density);}
    public void toast(String s){Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    List<Integer> order(){
        List<Integer> out=new ArrayList<>();
        for(String s:p.getString("order","").split(","))try{int n=Integer.parseInt(s);if(n>=0&&n<actions.length&&!out.contains(n))out.add(n);}catch(Exception ignored){}
        for(int i=0;i<actions.length;i++)if(!out.contains(i))out.add(i);return out;
    }
    public TextView key(){
        TextView b=tile("☷",this::show);b.setContentDescription(tr("Быстрые действия","Quick actions"));b.setTextSize(24);b.setMinWidth(dp(48));return b;
    }
    TextView tile(String s,Runnable run){
        TextView b=new TextView(a);b.setText(s);b.setTextSize(15);b.setTextColor(accent());b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48+p.getInt("size",1)*6));b.setPadding(dp(6),dp(6),dp(6),dp(6));b.setFocusable(true);
        GradientDrawable shape=new GradientDrawable();shape.setColor(cards[tone]);shape.setCornerRadius(dp(2+12*p.getInt("shape",1)));
        shape.setStroke(dp(1),accent()&0x55ffffff);b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x38ffffff),shape,null));
        b.setOnClickListener(v->run.run());return b;
    }
    public void show(){
        update();List<Integer> ids=order();String[] labels=eng?en:ru;
        ScrollView sc=new ScrollView(a);LinearLayout grid=new LinearLayout(a);grid.setOrientation(1);grid.setPadding(dp(9),dp(9),dp(9),dp(9));sc.addView(grid);
        android.content.res.Configuration cfg=a.getResources().getConfiguration();
        int width=cfg.screenWidthDp;
        float scale=Math.max(1f,cfg.fontScale);
        int cols=width/scale<285?1:Math.min(4,Math.max(2,(int)(width/(210*scale))));
        String[] options={tr("Голос","Voice"),tr("Оформление","Design"),tr("Кнопки","Reorder"),"Русский / English",tr("Биометрия","Biometrics"),tr("ИИ","AI"),tr("Копия настроек","Backup"),tr("Восстановить","Restore")};
        Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(sc);
        LinearLayout row=null;
        for(int i=0;i<ids.size()+options.length;i++){
            int n=i<ids.size()?ids.get(i):i;String name=n<ids.size()?labels[n]:options[n-ids.size()];
            if(i%cols==0){row=new LinearLayout(a);grid.addView(row);}
            TextView t=tile(name,()->{d.dismiss();if(n<actions.length)actions[n].run();else setting(n-actions.length);});
            if(n>=ids.size())t.setTextColor(0xfff5f5ff);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);lp.setMargins(dp(3),dp(3),dp(3),dp(3));row.addView(t,lp);
        }
        grid.addView(tile(eco?tr("Закрыть · экономия","Close · power saving"):tr("Закрыть","Close"),d::dismiss));
        d.show();Window w=d.getWindow();w.setBackgroundDrawable(new ColorDrawable(background()));
        w.setLayout(Math.min(dp(880),a.getResources().getDisplayMetrics().widthPixels-dp(16)),-2);
        if(!eco)StudioUI.reveal(grid);
    }
    void setting(int i){
        try{
            if(i==0)a.startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,eng?"en-US":"ru-RU").putExtra(RecognizerIntent.EXTRA_PROMPT,android.text.TextUtils.join(" · ",eng?en:ru)),SPEAK);
            if(i==1)new ru.tools.FieldDialog(a).setTitle(tr("Тема и меню","Theme and panel")).setItems(new String[]{themes[0],themes[1],themes[2],themes[3],tr("Сменить скругление","Cycle corners"),tr("Сменить высоту кнопок","Cycle height")},(d,n)->{
                String k=n<4?"theme":n==4?"shape":"size";
                p.edit().putInt(k,n<4?n:(p.getInt(k,1)+1)%3).apply();a.recreate();
            }).show();
            if(i==2)new ru.tools.FieldDialog(a).setTitle(tr("Переместить в начало","Move to first position")).setItems(eng?en:ru,(d,n)->{
                List<Integer> ids=order();ids.remove(Integer.valueOf(n));ids.add(0,n);
                p.edit().putString("order",android.text.TextUtils.join(",",ids)).apply();show();
            }).show();
            if(i==3){p.edit().putBoolean("english",!eng).apply();a.recreate();}
            if(i==4){
                if(Build.VERSION.SDK_INT<28){toast("Android 9+");return;}
                boolean lock=p.getBoolean("lock",false);
                new BiometricPrompt.Builder(a).setTitle(lock?tr("Снять блокировку","Disable lock"):tr("Включить блокировку","Enable lock")).setNegativeButton(tr("Отмена","Cancel"),a.getMainExecutor(),(d,n)->{}).build().authenticate(new CancellationSignal(),a.getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
                    public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){p.edit().putBoolean("lock",!lock).apply();toast(lock?tr("Отключено","Disabled"):tr("Включено","Enabled"));}
                    public void onAuthenticationError(int n,CharSequence msg){toast(msg.toString());}
                });
            }
            if(i==5)ask("",s->report("AI",s));
            if(i==6)a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json").putExtra(Intent.EXTRA_TITLE,a.getPackageName()+".json"),BACKUP);
            if(i==7)a.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*"),RESTORE);
        }catch(Exception e){toast(tr("Функция недоступна","Unavailable"));}
    }
    public boolean result(int code,int result,Intent data){
        if(code<SPEAK||code>RESTORE)return false;
        if(result!=Activity.RESULT_OK||data==null)return true;
        if(code==SPEAK){
            List<String> spoken=data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if(spoken!=null)for(String s:spoken)for(int j=0;j<ru.length;j++)if(ru[j].equalsIgnoreCase(s.trim())||en[j].equalsIgnoreCase(s.trim())){actions[j].run();return true;}
            toast(tr("Произнесите название кнопки","Say a button name"));return true;
        }
        Uri uri=data.getData();if(uri==null)return true;
        new Thread(()->{
            try{
                if(code==BACKUP){
                    JSONObject j=new JSONObject().put("package",a.getPackageName());
                    for(String k:new String[]{"theme","size","shape","order","english","ai","model"})if(p.contains(k))j.put(k,p.getAll().get(k));
                    try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){out.write(j.toString(2).getBytes("UTF-8"));}
                    a.runOnUiThread(()->toast(tr("Панель сохранена","Panel saved")));
                }else{
                    JSONObject j;try(InputStream in=a.getContentResolver().openInputStream(uri)){j=new JSONObject(read(in,32768));}
                    PanelBackup.show(a,j);
                }
            }catch(Exception e){a.runOnUiThread(()->toast(tr("Ошибка настроек","Settings error")));}
        }).start();return true;
    }
    static String read(InputStream in,int max)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
        while((n=in.read(buf))!=-1){if(b.size()+n>max)throw new IOException();b.write(buf,0,n);}return b.toString("UTF-8");
    }
    public void report(String title,String text){
        TextView v=new TextView(a);v.setText(text);v.setTextIsSelectable(true);v.setPadding(dp(16),dp(16),dp(16),dp(16));ScrollView sc=new ScrollView(a);sc.addView(v);
        new ru.tools.FieldDialog(a).setTitle(title).setView(sc).setPositiveButton("OK",null).show();
    }
    public void ask(String initial,Consumer<String> done){
        String[] bases=PanelAi.BASES;
        new ru.tools.FieldDialog(a).setTitle(tr("Выберите сервис","Choose service")).setItems(PanelAi.NAMES,(d,i)->{
            LinearLayout form=new LinearLayout(a);form.setOrientation(1);form.setPadding(dp(18),0,dp(18),0);
            EditText model=new EditText(a),key=new EditText(a),input=new EditText(a);
            key.setInputType(129);key.setHint(tr("Ключ API","API key"));key.setSaveEnabled(false);model.setHint(tr("Идентификатор модели","Model ID"));
            model.setText(p.getInt("ai",-1)==i?p.getString("model",""):PanelAi.MODELS[i]);
            input.setText(initial);input.setHint(tr("Ваш запрос","Your question"));input.setMaxLines(7);
            CheckBox vpn=new CheckBox(a);vpn.setText(tr("ИИ только через VPN","AI via VPN only"));vpn.setChecked(AiRoute.required(a));
            vpn.setOnCheckedChangeListener((v,enabled)->AiRoute.set(a,enabled));form.addView(vpn);
            form.addView(model);form.addView(key);form.addView(input);ScrollView sc=new ScrollView(a);sc.addView(form);
            AlertDialog dialog=new ru.tools.FieldDialog(a).setTitle(Uri.parse(bases[i]).getHost()).setMessage(tr("Проверьте текст перед отправкой. Возможна оплата по тарифу API.","Check the text before sending. API fees may apply.")).setView(sc).setNegativeButton(tr("Отмена","Cancel"),null)
            .setPositiveButton(tr("Отправить","Send"),(x,n)->{
                String m=model.getText().toString().trim(),token=key.getText().toString().trim(),q=input.getText().toString();
                if(token.isEmpty()||q.trim().isEmpty()||m.isEmpty())return;
                p.edit().putInt("ai",i).putString("model",m).apply();
                new Thread(()->{
                    try{
                        HttpURLConnection c=AiRoute.open(a,new URL(bases[i]));
                        try{
                        c.setConnectTimeout(12000);c.setReadTimeout(65000);c.setInstanceFollowRedirects(false);c.setDoOutput(true);
                        JSONObject req=PanelAi.request(i,c,token,m,q);
                        try(OutputStream out=c.getOutputStream()){out.write(req.toString().getBytes("UTF-8"));}
                        int status=c.getResponseCode();
                        if(status<200||status>=300){
                            String reason=status==429?tr("Лимит запросов. Повторите позже.","Rate limited. Try again later."):
                                status==401||status==403?tr("Сервис отклонил доступ. Проверьте ключ.","Access denied. Check the key."):"HTTP "+status;
                            a.runOnUiThread(()->toast(reason));return;
                        }
                        String answer;try(InputStream in=c.getInputStream()){answer=PanelAi.reply(i,new JSONObject(read(in,2000000)));}
                        a.runOnUiThread(()->{if(!a.isDestroyed()&&!a.isFinishing())done.accept(answer);});
                        }finally{c.disconnect();}
                    }catch(Exception e){a.runOnUiThread(()->toast(e instanceof AiRoute.Offline?e.getMessage():tr("Проверьте API, модель и ключ","Check API, model and key")));}
                }).start();
            }).create();dialog.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);dialog.show();
            android.text.TextWatcher validation=new android.text.TextWatcher(){
                public void beforeTextChanged(CharSequence s,int start,int count,int after){}
                public void onTextChanged(CharSequence s,int start,int before,int count){}
                public void afterTextChanged(android.text.Editable ignored){
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(!model.getText().toString().trim().isEmpty()
                        &&!key.getText().toString().trim().isEmpty()&&!input.getText().toString().trim().isEmpty());
                }
            };
            model.addTextChangedListener(validation);input.addTextChangedListener(validation);key.addTextChangedListener(validation);
            validation.afterTextChanged(null);
        }).show();
    }
}
