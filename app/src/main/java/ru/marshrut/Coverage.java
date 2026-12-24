package ru.marshrut;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import java.io.*;
import java.util.*;

/** Rectangular extents of each TMS level. Missing tiles inside the rectangle are not inferred. */
final class Coverage {
    final int level;
    final double west,east,south,north;
    Coverage(int zoom,long x0,long x1,long y0,long y1)throws IOException{
        if(zoom<0||zoom>22)throw new IOException("Неизвестный уровень MBTiles");
        level=zoom;
        double count=1<<zoom;
        if(x0<0||y0<0||x1>=count||y1>=count||x0>x1||y0>y1)throw new IOException("Некорректные границы MBTiles");
        west=x0*360.0/count-180;east=(x1+1)*360.0/count-180;
        south=latitude(y0/count);north=latitude((y1+1)/count);
    }
    private static double latitude(double y){return Math.toDegrees(Math.atan(Math.sinh(Math.PI*(2*y-1))));}
    boolean contains(double lat,double lon){return lat>=south&&lat<=north&&lon>=west&&lon<=east;}
    private int absent,unverified,outside;
    private long took;
    private static int tile(double v,int count){return Math.max(0,Math.min(count-1,(int)Math.floor(v*count)));}
    long cell(double lat,double lon){
        int n=1<<level;
        int x=tile((lon+180)/360,n);
        double r=Math.toRadians(lat);
        int y=n-1-tile((1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2,n);
        return ((long)x<<32)|(y&0xffffffffL);
    }
    String label(){
        return "Масштаб "+level+" • вне границ "+outside+" • без тайла "+absent+
            (unverified==0?"":" • не проверено "+unverified);
    }
    long millis(){return took;}
    static final String FIND="SELECT 1 FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=? AND length(tile_data)>0 LIMIT 1";
    static boolean indexed(SQLiteDatabase db){
        try(Cursor q=db.rawQuery("EXPLAIN QUERY PLAN "+FIND,new String[]{"0","0","0"})){
            while(q.moveToNext()){
                String plan=q.getString(3).toUpperCase(Locale.ROOT);
                if(plan.contains("SEARCH ")&&plan.contains("TILE_COLUMN")&&plan.contains("TILE_ROW"))return true;
            }
        }
        return false;
    }
    int inspect(SQLiteDatabase db,org.json.JSONArray points,int budget)throws IOException{
        Map<Long,Boolean> cells=new HashMap<>();
        for(int i=0;i<points.length();i++){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            org.json.JSONArray point=points.optJSONArray(i);
            if(point==null){unverified++;continue;}
            double lat=point.optDouble(1),lon=point.optDouble(2);
            if(!Double.isFinite(lat)||!Double.isFinite(lon)){unverified++;continue;}
            if(!contains(lat,lon)){outside++;continue;}
            long packed=cell(lat,lon);
            Boolean exists=cells.get(packed);
            if(exists==null){
                if(budget<=0){unverified++;continue;}
                String[] args={Integer.toString(level),Long.toString(packed>>>32),Integer.toString((int)packed)};
                try(Cursor tile=db.rawQuery(FIND,args)){exists=tile.moveToFirst();}
                cells.put(packed,exists);budget--;
            }
            if(!exists)absent++;
        }
        return budget;
    }
    static List<Coverage> read(Main host,Uri uri,String snapshot)throws Exception{
        long started=android.os.SystemClock.elapsedRealtime();
        org.json.JSONArray points=new org.json.JSONArray(snapshot);
        File cache=File.createTempFile("route-",".mbtiles",host.getCacheDir());
        List<Coverage> levels=new ArrayList<>();
        try{
            try(InputStream input=host.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(cache)){
                if(input==null)throw new IOException("Носитель недоступен. Подключите его и выберите карту заново");
                TripBundle.copy(input,out,(int)Math.max(0,Math.min(1024L<<20,cache.getUsableSpace()-(16L<<20))));
            }catch(FileNotFoundException unavailable){
                throw new IOException("Не удалось открыть карту. Проверьте носитель и доступ к файлу",unavailable);
            }
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(cache.getPath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
                Cursor rows=db.rawQuery("SELECT zoom_level, min(tile_column),max(tile_column),min(tile_row),max(tile_row) FROM tiles GROUP BY zoom_level ORDER BY zoom_level LIMIT 24",null)){
                while(rows.moveToNext())levels.add(new Coverage(rows.getInt(0),rows.getLong(1),rows.getLong(2),rows.getLong(3),rows.getLong(4)));
                int remaining=indexed(db)?4096:0;
                for(Coverage area:levels)remaining=area.inspect(db,points,remaining);
                long elapsed=android.os.SystemClock.elapsedRealtime()-started;
                for(Coverage area:levels)area.took=elapsed;
            }
            if(levels.isEmpty())throw new IOException("В MBTiles нет тайлов");
            return levels;
        }finally{SQLiteDatabase.deleteDatabase(cache);}
    }
}
