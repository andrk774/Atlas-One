package ru.lab;

import android.app.ActivityManager;
import android.content.Context;
import android.opengl.*;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.util.Locale;
import static android.opengl.EGL14.*;

final class Diagnostics {
    static String gpu(){
        EGLDisplay d=eglGetDisplay(EGL_DEFAULT_DISPLAY);
        if(d==null||d==EGL_NO_DISPLAY||!eglInitialize(d,new int[2],0,new int[2],0))return "EGL недоступен";
        EGLSurface s=EGL_NO_SURFACE;
        EGLContext c=EGL_NO_CONTEXT;
        try{
            int[] cfg={EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_ES2_BIT,EGL_NONE};
            EGLConfig[] list=new EGLConfig[1];int[] n={0};
            if(!eglChooseConfig(d,cfg,0,list,0,1,n,0)||n[0]==0)return "Нет конфигурации EGL";
            c=eglCreateContext(d,list[0],EGL_NO_CONTEXT,new int[]{EGL_CONTEXT_CLIENT_VERSION,2,EGL_NONE},0);
            s=eglCreatePbufferSurface(d,list[0],new int[]{EGL_WIDTH,1,EGL_HEIGHT,1,EGL_NONE},0);
            if(c==EGL_NO_CONTEXT||s==EGL_NO_SURFACE||!eglMakeCurrent(d,s,s,c))return "Контекст OpenGL ES недоступен";
            int[] max={0};GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE,max,0);
            return GLES20.glGetString(GLES20.GL_RENDERER)+"\n"+GLES20.glGetString(GLES20.GL_VENDOR)+"\n"+
                GLES20.glGetString(GLES20.GL_VERSION)+"\nЛимит стороны текстуры  "+max[0]+" px";
        }finally{
            eglMakeCurrent(d,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
            if(s!=EGL_NO_SURFACE)eglDestroySurface(d,s);
            if(c!=EGL_NO_CONTEXT)eglDestroyContext(d,c);
            eglTerminate(d);eglReleaseThread();
        }
    }
    static String device(Context context){
        ActivityManager manager=context.getSystemService(ActivityManager.class);
        ActivityManager.MemoryInfo info=new ActivityManager.MemoryInfo();manager.getMemoryInfo(info);
        String renderer;
        try{renderer=gpu();}catch(RuntimeException|LinkageError e){renderer="Данные EGL недоступны";}
        return Build.MANUFACTURER+" "+Build.MODEL+"\nAndroid "+Build.VERSION.RELEASE+"  •  API "+Build.VERSION.SDK_INT+
            "\n"+android.text.TextUtils.join(", ",Build.SUPPORTED_ABIS)+"\n\nGPU\n"+renderer+
            "\n\nОПЕРАТИВНАЯ ПАМЯТЬ\nСвободно около "+(info.availMem>>20)+" из "+(info.totalMem>>20)+" МиБ\nЛимит Java  "+
            (Runtime.getRuntime().maxMemory()>>20)+" МиБ\n\nCUDA, PyTorch, llama.cpp и .NET проверяются скриптом diagnose.py на компьютере.";
    }
    static String report(String text)throws Exception{
        JSONObject o=new JSONObject(text);
        StringBuilder s=new StringBuilder();
        switch(o.getString("schema")){
            case "atlas.diagnostics.1":
                s.append("Система  ").append(o.optString("system")).append("\n");
                JSONObject tools=o.getJSONObject("checks");
                for(String name:new String[]{"NVIDIA GPU","CUDA Toolkit","PyTorch","llama.cpp",".NET SDK",".NET runtimes"}){
                    JSONObject a=tools.optJSONObject(name);String label;
                    switch(a==null?"":a.optString("state")){
                        case "ok":label="Получен ответ";break;
                        case "not_found":label="Не найдено в выбранной среде";break;
                        case "failed":label="Команда вернула ошибку";break;
                        case "timeout":label="Истекло время проверки";break;
                        default:label="Нет надёжных данных";
                    }
                    s.append("\n").append(name).append("\n").append(label).append("\n");
                    if(a!=null&&a.has("details")){
                        Object details=a.get("details");s.append(details instanceof JSONObject?((JSONObject)details).toString(2):details).append("\n");
                    }
                }
                break;
            case "atlas.inventory.1":
                JSONArray files=o.getJSONArray("files");
                s.append("Файлы  ").append(files.length()).append("    Ошибки  ").append(o.optInt("failures")).append("\n").append(o.getJSONObject("types").toString(2));
                for(int i=0;i<files.length()&&s.length()<100000;i++){
                    JSONObject f=files.getJSONObject(i);
                    s.append("\n\n").append(f.getString("file")).append("\n").append(f.optString("sha256")).append("\n").append(f.optString("error"));
                    JSONArray objects=f.getJSONArray("objects");
                    for(int j=0;j<objects.length()&&s.length()<100000;j++){
                        JSONObject obj=objects.getJSONObject(j);
                        s.append("\n#").append(obj.getString("id")).append("  ").append(obj.getString("kind")).append("  ")
                         .append(obj.optString("name")).append("  ·  ").append(obj.optLong("bytes")).append(" Б");
                    }
                }
                if(s.length()>=100000)s.append("\nСписок на экране сокращён");
                break;
            default:throw new IOException("Нужен отчёт inventory.py или diagnose.py");
        }
        return s.toString();
    }
}
