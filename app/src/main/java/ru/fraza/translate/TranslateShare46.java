package ru.fraza.translate;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.WindowManager;

/** Only a text/plain value crosses this boundary. Never forward caller-supplied intents, URIs or grants. */
public final class TranslateShare46 extends Activity {
    private static final int TEXT=46;
    static String plain(Intent i){
        if(i==null||!"text/plain".equals(i.getType()))return "";
        String type=i.getAction();
        if(!Intent.ACTION_PROCESS_TEXT.equals(type)&&!Intent.ACTION_SEND.equals(type))return "";
        CharSequence s=i.getCharSequenceExtra(Intent.ACTION_PROCESS_TEXT.equals(type)?Intent.EXTRA_PROCESS_TEXT:Intent.EXTRA_TEXT);
        return s==null||s.length()>3500?"":s.toString().trim();
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(state!=null)return;
        try{
            Intent src=getIntent();
            String s=plain(src);
            if(s.isEmpty()){
                android.widget.Toast.makeText(this,"Выберите от 1 до 3 500 знаков текста",android.widget.Toast.LENGTH_LONG).show();
                finish();return;
            }
            if(Intent.ACTION_PROCESS_TEXT.equals(src.getAction())&&!src.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY,true)){
                TranslatorActivity.request(this,s,TEXT);
            }else{
                TranslatorActivity.open(this,s,"",0,"",0,0);finish();
            }
        }catch(RuntimeException rejected){finish();}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){
        super.onActivityResult(req,result,data);
        if(req!=TEXT)return;
        if(result==RESULT_OK&&data!=null){
            String s=data.getStringExtra("translation");
            if(s!=null&&!s.isEmpty())setResult(RESULT_OK,new Intent().putExtra(Intent.EXTRA_PROCESS_TEXT,s));
        }
        finish();
    }
}
