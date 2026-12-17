package ru.atlas.one;

import android.app.*;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import android.graphics.*;
import android.net.Uri;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import ru.tools.*;

final class Workbench {
    private final Hub h;
    private volatile File draft;
    private volatile boolean closed;
    Workbench(Hub host){h=host;}
    void map(){pick(102);}
    void edit(){
        new FieldDialog(h).setTitle("Редактировать копию SQLite").setMessage("Используйте закрытую базу без внешнего журнала WAL. Вы сможете изменить одну ячейку по rowid и сохранить копию отдельным файлом. Исходник останется на месте.")
            .setPositiveButton("Открыть копию",(d,k)->pick(103))
            .setNeutralButton("Просмотр",(d,k)->h.open(ru.atlas.SqliteViewer.class)).setNegativeButton("Отмена",null).show();
    }
    private void pick(int code){h.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),code);}
    static void copy(InputStream in,OutputStream out)throws Exception{
        if(in==null||out==null)throw new IOException();
        byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){
            if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
            out.write(buf,0,n);
        }
    }
    private File load(Uri uri)throws Exception{
        File f=File.createTempFile("atlas-work-",".db",h.getCacheDir());
        boolean keep=false;
        try(InputStream in=h.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){
            copy(in,out);keep=!closed;if(!keep)throw new IOException();return f;
        }finally{if(!keep)SQLiteDatabase.deleteDatabase(f);}
    }
    private static SQLiteDatabase db(File f,boolean write){
        return SQLiteDatabase.openDatabase(f.getPath(),null,(write?SQLiteDatabase.OPEN_READWRITE:SQLiteDatabase.OPEN_READONLY)|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
    }
    static String quoted(String id){return "\""+id.replace("\"","\"\"")+"\"";}
    void result(int code,Uri uri){
        if(code==104){
            final File f=draft;
            h.run(()->{try(InputStream in=new FileInputStream(f);OutputStream out=h.getContentResolver().openOutputStream(uri,"wt")){copy(in,out);}return f;},
                v->{drop();h.message("Копия сохранена");});return;
        }
        if(code!=102&&code!=103)return;
        drop();
        h.run(()->{File f=load(uri);draft=f;if(closed){drop();throw new IOException();}return f;},f->{
            if(code==102)openMap(f);else tables(f);
        });
    }
    private void tables(File f){
        h.run(()->{
            List<String> names=new ArrayList<>();
            try(SQLiteDatabase x=db(f,false);Cursor c=x.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND sql NOT LIKE 'CREATE VIRTUAL%' AND sql NOT LIKE '%WITHOUT ROWID%' ORDER BY name",null)){
                while(c.moveToNext())names.add(c.getString(0));
            }
            if(names.isEmpty())throw new Hub.UserError("Нет обычных таблиц с rowid");
            return names.toArray(new String[0]);
        },names->new FieldDialog(h).setTitle("Таблица").setItems(names,(d,k)->columns(f,names[k])).show());
    }
    private void columns(File f,String table){
        h.run(()->{
            List<String> names=new ArrayList<>();
            try(SQLiteDatabase x=db(f,false);Cursor c=x.rawQuery("PRAGMA table_info("+quoted(table)+")",null)){
                while(c.moveToNext()){
                    if(c.getString(1).equalsIgnoreCase("rowid"))throw new Hub.UserError("Имя rowid используется столбцом");
                    if(c.getInt(5)==0&&!"BLOB".equalsIgnoreCase(c.getString(2)))names.add(c.getString(1));
                }
            }
            if(names.isEmpty())throw new Hub.UserError("Нет редактируемых полей");
            return names.toArray(new String[0]);
        },names->new FieldDialog(h).setTitle("Поле • "+table).setItems(names,(d,k)->choose(f,table,names[k])).show());
    }
    private void choose(File f,String table,String field){
        LinearLayout l=Fields.body(h);EditText row=h.entry(l,"rowid","Например, 1",false);
        row.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED);
        new FieldDialog(h).setTitle("Строка").setView(l).setPositiveButton("Прочитать",(dlg,k)->{
            String id=row.getText().toString();
            h.run(()->{
                try(SQLiteDatabase x=db(f,false);Cursor c=x.rawQuery("SELECT "+quoted(field)+" FROM "+quoted(table)+" WHERE rowid=?",new String[]{String.valueOf(Long.parseLong(id))})){
                    if(!c.moveToFirst()||c.getType(0)==Cursor.FIELD_TYPE_BLOB)throw new Hub.UserError("Строка не найдена или поле двоичное");
                    return c.getString(0);
                }
            },old->change(f,table,field,id,old));
        }).setNegativeButton("Отмена",null).show();
    }
    static void update(SQLiteDatabase x,String table,String field,String id,String value){
        x.setForeignKeyConstraintsEnabled(true);
        x.beginTransaction();
        try{
            ContentValues cv=new ContentValues();cv.put(quoted(field),value);
            if(x.updateWithOnConflict(quoted(table),cv,"rowid=?",new String[]{id},SQLiteDatabase.CONFLICT_ABORT)!=1)throw new IllegalArgumentException();
            x.setTransactionSuccessful();
        }finally{x.endTransaction();}
    }
    private void change(File f,String table,String field,String id,String old){
        LinearLayout box=Fields.body(h);Fields.detail(box,"Таблица",table);Fields.detail(box,"rowid",id);
        EditText text=h.entry(box,field,old==null?"NULL":"Новое значение",false);text.setSingleLine(false);text.setText(old);
        new FieldDialog(h).setTitle("Изменить копию").setView(box).setPositiveButton("Сохранить как…",(d,k)->{
            String value=text.getText().toString();
            h.run(()->{try(SQLiteDatabase x=db(f,true)){update(x,table,field,id,value);}return true;},v->h.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"Atlas-copy.sqlite"),104));
        }).setNegativeButton("Отмена",null).show();
    }
    private void openMap(File f){
        h.run(()->{
            try(SQLiteDatabase x=db(f,false);Cursor c=x.rawQuery("SELECT zoom_level,min(tile_column),max(tile_column),min(tile_row),max(tile_row) FROM tiles GROUP BY zoom_level ORDER BY zoom_level LIMIT 1",null)){
                if(!c.moveToFirst()||c.getInt(0)<0||c.getInt(0)>22)throw new Hub.UserError("Не найдены растровые тайлы MBTiles");
                double z=c.getInt(0);
                try(Cursor format=x.rawQuery("SELECT value FROM metadata WHERE name='format'",null)){
                    if(format.moveToFirst()&&"pbf".equalsIgnoreCase(format.getString(0)))throw new Hub.UserError("Векторная карта. Нужна растровая MBTiles");
                }catch(SQLiteException ignored){}
                return new double[]{z,(c.getDouble(1)+c.getDouble(2)+1)/2,Math.pow(2,z)-(c.getDouble(3)+c.getDouble(4)+1)/2};
            }
        },coords->{
            LinearLayout l=Fields.body(h);TileMap view=new TileMap(h,f,coords);
            l.addView(view,-1,(int)(h.getResources().getDisplayMetrics().heightPixels*.48f));
            l.addView(Fields.note(h,"© OpenStreetMap contributors • openstreetmap.org/copyright\nПеремещайте карту пальцем. Используйте лицензированные растровые MBTiles с разметкой TMS."));
            AlertDialog d=new FieldDialog(h).setTitle("Офлайн-карта").setView(l).setPositiveButton("＋",null).setNeutralButton("−",null).setNegativeButton("Готово",null).create();d.show();
            d.getButton(-1).setOnClickListener(v->view.zoom(1));d.getButton(-3).setOnClickListener(v->view.zoom(-1));
            d.setOnDismissListener(x->{view.gone=true;drop();});
        });
    }
    void drop(){File f=draft;draft=null;if(f!=null)SQLiteDatabase.deleteDatabase(f);}
    void close(){closed=true;drop();}
    static final class TileMap extends View {
        final Hub host;final File file;int z;double cx,cy;float px,py;boolean gone;
        final int side;final android.util.LruCache<String,Bitmap> cache=new android.util.LruCache<String,Bitmap>(8192){
            protected int sizeOf(String k,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
        };
        final Set<String> jobs=new HashSet<>();final Paint pen=new Paint(Paint.FILTER_BITMAP_FLAG);
        TileMap(Hub h,File f,double[] a){super(h);host=h;file=f;z=(int)a[0];cx=a[1];cy=a[2];side=(int)(208*h.getResources().getDisplayMetrics().density);setBackgroundColor(0xffe5ecf4);pen.setColor(0xff475576);pen.setTextSize(26);}
        void zoom(int d){if(z+d>=0&&z+d<=22){z+=d;cx*=Math.pow(2,d);cy*=Math.pow(2,d);invalidate();}}
        public boolean onTouchEvent(MotionEvent e){
            getParent().requestDisallowInterceptTouchEvent(true);
            if(e.getAction()==MotionEvent.ACTION_MOVE){
                cx=Math.min(1<<z,Math.max(0,cx+(px-e.getX())/side));cy=Math.min(1<<z,Math.max(0,cy+(py-e.getY())/side));invalidate();
            }
            px=e.getX();py=e.getY();return true;
        }
        void tile(int level,int x,int y,String key){
            if(jobs.size()>20||!jobs.add(key))return;
            host.pool.execute(()->{
                Bitmap b=null;
                try(SQLiteDatabase db=Workbench.db(file,false);Cursor c=db.rawQuery("SELECT tile_data FROM tiles WHERE zoom_level=? AND tile_column=? AND tile_row=? AND length(tile_data)<=2097152 LIMIT 1",new String[]{""+level,""+x,""+((1<<level)-1-y)})){
                    if(c.moveToFirst()){
                        byte[] raw=c.getBlob(0);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(raw,0,raw.length,o);
                        if(o.outWidth<=1024&&o.outHeight<=1024)b=BitmapFactory.decodeByteArray(raw,0,raw.length);
                    }
                }catch(RuntimeException ignored){}
                Bitmap result=b;post(()->{jobs.remove(key);if(!gone){cache.put(key,result==null?Bitmap.createBitmap(1,1,Bitmap.Config.RGB_565):result);invalidate();}});
            });
        }
        protected void onDraw(Canvas c){
            super.onDraw(c);
            int r=Math.max(getWidth(),getHeight())/(2*side)+2;
            for(int x=Math.max(0,(int)cx-r);x<Math.min(1<<z,(int)cx+r);x++)for(int y=Math.max(0,(int)cy-r);y<Math.min(1<<z,(int)cy+r);y++){
                int left=(int)((x-cx)*side+getWidth()/2f),top=(int)((y-cy)*side+getHeight()/2f);
                if(left>=getWidth()||top>=getHeight()||left+side<=0||top+side<=0)continue;
                String key=z+"/"+x+"/"+y;Bitmap b=cache.get(key);
                if(b==null)tile(z,x,y,key);
                else if(b.getWidth()>1)c.drawBitmap(b,null,new Rect(left,top,left+side,top+side),pen);
                else c.drawText("Нет тайла",left+15,top+45,pen);
            }
            c.drawText("Z "+z,12,34,pen);
        }
    }
}
