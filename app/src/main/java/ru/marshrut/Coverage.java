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
    static List<Coverage> read(Main host,Uri uri)throws Exception{
        File cache=File.createTempFile("route-",".mbtiles",host.getCacheDir());
        List<Coverage> levels=new ArrayList<>();
        try{
            try(InputStream input=host.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(cache)){
                TripBundle.copy(input,out,(int)Math.max(0,Math.min(1024L<<20,cache.getUsableSpace()-(16L<<20))));
            }
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(cache.getPath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
                Cursor rows=db.rawQuery("SELECT zoom_level, min(tile_column),max(tile_column),min(tile_row),max(tile_row) FROM tiles GROUP BY zoom_level ORDER BY zoom_level LIMIT 24",null)){
                while(rows.moveToNext())levels.add(new Coverage(rows.getInt(0),rows.getLong(1),rows.getLong(2),rows.getLong(3),rows.getLong(4)));
            }
            if(levels.isEmpty())throw new IOException("В MBTiles нет тайлов");
            return levels;
        }finally{SQLiteDatabase.deleteDatabase(cache);}
    }
}
