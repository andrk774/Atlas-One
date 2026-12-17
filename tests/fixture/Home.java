package demo.atlas.sample;
import android.app.Activity;
import android.widget.TextView;
public class Home extends Activity {
    @Override protected void onCreate(android.os.Bundle b){
        super.onCreate(b);
        String value=Welcome.title()+" / "+Answer.value()+" / "+getTitle();
        TextView tv=new TextView(this);tv.setText(value);tv.setTextSize(21);tv.setGravity(17);setContentView(tv);
        android.util.Log.i("AtlasFixture",value);
    }
}
