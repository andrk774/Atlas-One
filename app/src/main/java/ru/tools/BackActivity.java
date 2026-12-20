package ru.tools;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;

/** Single navigation path for system gestures, hardware buttons and toolbar actions. */
public abstract class BackActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(Build.VERSION.SDK_INT>=33)Modern.register(this);
    }
    private static final class Modern {
        static void register(BackActivity owner) {
            owner.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, owner::navigateBack);
        }
    }
    // Hardware back dispatch on API 26–32. Keep legacy callers on this same path.
    @SuppressWarnings("deprecation")
    @Override public final void onBackPressed(){navigateBack();}
    public void navigateBack(){
        if(isTaskRoot()&&getIntent()!=null&&android.content.Intent.ACTION_MAIN.equals(getIntent().getAction())&&
                getIntent().hasCategory(android.content.Intent.CATEGORY_LAUNCHER)&&Build.VERSION.SDK_INT>=31&&moveTaskToBack(false))return;
        finishAfterTransition();
    }
}
