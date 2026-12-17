package ru.atlas;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.CancellationSignal;
import java.io.*;
import java.util.*;

/** Confined to the viewer's single worker. No connection is ever made to the user's file. */
final class SqliteBook implements Closeable {
    static final int ROWS=30, COLS=10, MAX_BYTES=256*1024*1024;
    private static final byte[] HEADER="SQLite format 3\0".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
    private final File temp;
    private final SQLiteDatabase db;
    final List<String> names=new ArrayList<>();
    final long size;
    private SqliteBook(File file, SQLiteDatabase db){
        this.temp=file;this.db=db;this.size=file.length();
    }
    static SqliteBook copy(File cache,InputStream input,CancellationSignal signal)throws IOException {
        File temp=null;
        SQLiteDatabase db=null;
        boolean success=false;
        try{
            if(input==null)throw new IOException("Нет доступа к документу");
            try(InputStream in=input){
                temp=File.createTempFile("atlas-view-",".sqlite",cache);
                try(OutputStream out=new FileOutputStream(temp)){
                    byte[] block=new byte[65536];int count=0;
                    for(int n;(n=in.read(block))!=-1;){
                        signal.throwIfCanceled();
                        if(n>MAX_BYTES-count)throw new IOException("Размер базы превышает 256 МиБ");
                        for(int i=0;i<n && count+i<HEADER.length;i++)
                            if(block[i]!=HEADER[count+i])throw new IOException("Нужна незашифрованная база SQLite 3");
                        out.write(block,0,n);count+=n;
                    }
                    if(count<100)throw new IOException("Неполный заголовок SQLite");
                }
            }
            signal.throwIfCanceled();
            db=SQLiteDatabase.openDatabase(temp.getPath(),null,SQLiteDatabase.OPEN_READONLY|SQLiteDatabase.NO_LOCALIZED_COLLATORS);
            SqliteBook book=new SqliteBook(temp,db);
            try(Cursor c=db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND lower(name)<>'android_metadata' AND lower(substr(name,1,7))<>'sqlite_' AND upper(ltrim(sql)) NOT LIKE 'CREATE VIRTUAL%' ORDER BY name COLLATE NOCASE LIMIT 1001",null,signal)){
                while(c.moveToNext())book.names.add(c.getString(0));
            }
            if(book.names.size()>1000)throw new IOException("В базе больше 1000 таблиц");
            success=true;
            return book;
        }finally{
            if(!success){
                if(db!=null)db.close();
                if(temp!=null)SQLiteDatabase.deleteDatabase(temp);
            }
        }
    }
    public void close(){try{db.close();}finally{SQLiteDatabase.deleteDatabase(temp);}}
    private static String quoted(String name){return "\""+name.replace("\"","\"\"")+"\"";}
    static final class Column {
        final String name,type;final boolean primary,required;
        Column(Cursor c){name=c.getString(1);type=c.getString(2);required=c.getInt(3)!=0;primary=c.getInt(5)!=0;}
        String detail(){return name+"   "+(type==null?"":type)+(primary?"   PK":"")+(required?"   NOT NULL":"");}
    }
    static final class Page {
        final List<Column> columns=new ArrayList<>();
        final List<String[]> rows=new ArrayList<>();
        boolean more;
    }
    Page page(int table,int first,int offset,int sort,boolean desc,String search,CancellationSignal signal)throws IOException {
        String name=quoted(names.get(table));
        Page page=new Page();
        try(Cursor c=db.rawQuery("PRAGMA table_info("+name+")",null,signal)){
            while(c.moveToNext())page.columns.add(new Column(c));
        }
        int total=page.columns.size();
        if(first<0||first>=total||offset<0||sort>=total)throw new IOException("Не удалось прочитать столбцы");
        int count=Math.min(COLS,total-first);
        StringBuilder stmt=new StringBuilder("SELECT ");
        StringJoiner filter=new StringJoiner(" OR ");
        for(int i=0;i<count;i++){
            String id=quoted(page.columns.get(first+i).name);
            if(i!=0)stmt.append(',');
            // Avoid loading large fields or raw binary values into CursorWindow.
            stmt.append("CASE typeof(").append(id).append(") WHEN 'blob' THEN 'BLOB · '||length(")
                .append(id).append(")||' Б' WHEN 'text' THEN substr(").append(id)
                .append(",1,2048)||CASE WHEN length(").append(id).append(")>2048 THEN '…' ELSE '' END ELSE ")
                .append(id).append(" END");
            filter.add("(typeof("+id+")<>'blob' AND instr(CAST("+id+" AS TEXT),?1)>0)");
        }
        stmt.append(" FROM ").append(name);
        String[] args=null;
        if(!search.isEmpty()){stmt.append(" WHERE ").append(filter);args=new String[]{search};}
        if(sort>=0)stmt.append(" ORDER BY ").append(quoted(page.columns.get(sort).name)).append(desc?" DESC":" ASC");
        stmt.append(" LIMIT ").append(ROWS+1).append(" OFFSET ").append(offset);
        try(Cursor c=db.rawQuery(stmt.toString(),args,signal)){
            while(c.moveToNext()){
                if(page.rows.size()==ROWS){page.more=true;break;}
                String[] row=new String[count];
                for(int i=0;i<count;i++)row[i]=c.isNull(i)?null:c.getString(i);
                page.rows.add(row);
            }
        }
        return page;
    }
}
