package ru.tools;

import android.graphics.Rect;
import android.os.Build;
import android.view.Window;
import android.view.WindowInsets;

public final class SystemBars {
    private SystemBars(){}
    @SuppressWarnings("deprecation") // API 26–34 only, see guard below.
    public static void colors(Window w,int top,int bottom){
        // Target 35 draws edge to edge. On older releases keep the legacy bar surfaces.
        if(Build.VERSION.SDK_INT<35){
            w.setStatusBarColor(top);
            w.setNavigationBarColor(bottom);
        }
    }
    public static void lightIconsOnDark(Window window,boolean darkStatus,boolean darkNavigation){
        // Change only the icon contrast. Preserve the other layout and visibility flags.
        androidx.core.view.WindowInsetsControllerCompat controller=
            androidx.core.view.WindowCompat.getInsetsController(window,window.getDecorView());
        controller.setAppearanceLightStatusBars(!darkStatus);
        controller.setAppearanceLightNavigationBars(!darkNavigation);
    }
    public static Rect edges(WindowInsets in){
        if(Build.VERSION.SDK_INT>=30){
            android.graphics.Insets r=in.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
            return new Rect(r.left,r.top,r.right,r.bottom);
        }
        return olderEdges(in);
    }
    @SuppressWarnings("deprecation")
    private static Rect olderEdges(WindowInsets in){
        return new Rect(in.getSystemWindowInsetLeft(),in.getSystemWindowInsetTop(),in.getSystemWindowInsetRight(),in.getSystemWindowInsetBottom());
    }
}
