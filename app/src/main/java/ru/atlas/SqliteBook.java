package ru.atlas;

import android.database.Cursor;
import android.content.ContentValues;
import android.database.sqlite.SQLiteException;
import java.nio.file.Files;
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
        final List<Long> rowIds=new ArrayList<>();
        final List<String> keys=new ArrayList<>();
        String keyExpression;
        final List<boolean[]> editable=new ArrayList<>();
        int table,first;
        boolean more,hasRowId;
    }
    Page page(int table,int first,int offset,int sort,boolean desc,String search,CancellationSignal signal)throws IOException {
        String name=quoted(names.get(table));
        Page page=new Page();
        try(Cursor c=db.rawQuery("PRAGMA table_info("+name+")",null,signal)){
            while(c.moveToNext())page.columns.add(new Column(c));
        }
        page.table=table;page.first=first;
        page.hasRowId=page.columns.stream().noneMatch(c->c.name.equalsIgnoreCase("rowid"));
        if(page.hasRowId){
            try(Cursor probe=db.rawQuery("SELECT rowid FROM "+name+" LIMIT 0",null,signal)){
                probe.moveToFirst();
            }catch(SQLiteException absent){page.hasRowId=false;}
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
        if(page.hasRowId){
            stmt.append(",rowid");
            for(int i=0;i<count;i++){
                String id=quoted(page.columns.get(first+i).name);
                stmt.append(",CASE WHEN typeof(").append(id).append(")='blob' OR length(")
                    .append(id).append(")>2048 OR instr(").append(id).append(",char(0))>0 THEN 0 ELSE 1 END");
            }
        }
        StringJoiner key=new StringJoiner("||'/'||");int parts=0;
        for(Column column:page.columns)if(column.primary){
            String id=quoted(column.name);parts++;
            key.add("(CASE WHEN "+id+" IS NOT NULL AND length(CAST("+id+" AS BLOB))<=512 THEN typeof("+id+")||':'||hex("+id+") END)");
            if(parts>16)break;
        }
        if(parts>0&&parts<=16){page.keyExpression=key.toString();stmt.append(',').append(page.keyExpression);}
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
                page.keys.add(page.keyExpression==null?null:c.getString(c.getColumnCount()-1));
                if(page.hasRowId){
                    page.rowIds.add(c.getLong(count));
                    boolean[] writable=new boolean[count];
                    for(int i=0;i<count;i++){
                        Column field=page.columns.get(first+i);
                        writable[i]=!field.primary&&!"BLOB".equalsIgnoreCase(field.type)&&c.getInt(count+1+i)==1;
                    }
                    page.editable.add(writable);
                }
            }
        }
        return page;
    }

    static class Bookmark{
        final String table,expression,key;
        Bookmark(String table,Page page,int slot){
            this.table=table;expression=page.keyExpression;key=page.keys.get(slot);
        }
    }
    String lookup(Bookmark mark,CancellationSignal signal)throws IOException{
        if(mark.key==null||!names.contains(mark.table))throw new IOException("Закладка недоступна");
        StringBuilder sql=new StringBuilder("SELECT ");List<String> labels=new ArrayList<>();
        try(Cursor schema=db.rawQuery("PRAGMA table_info("+quoted(mark.table)+")",null,signal)){
            while(schema.moveToNext()&&labels.size()<40){
                String field=schema.getString(1),id=quoted(field);
                if(!labels.isEmpty())sql.append(',');
                labels.add(field);
                sql.append("CASE WHEN typeof("+id+")='blob' THEN 'BLOB • '||length("+id+") ELSE substr("+id+",1,2048) END");
            }
        }
        sql.append(" FROM ").append(quoted(mark.table)).append(" WHERE ").append(mark.expression).append("=? LIMIT 2");
        try(Cursor c=db.rawQuery(sql.toString(),new String[]{mark.key},signal)){
            if(!c.moveToFirst())throw new IOException("Запись удалена или её ключ изменился");
            StringBuilder text=new StringBuilder();
            for(int i=0;i<labels.size();i++)text.append(labels.get(i)).append(" • ").append(c.isNull(i)?"NULL":c.getString(i)).append('\n');
            if(c.moveToNext())throw new IOException("Неоднозначный ключ");
            return text.toString();
        }
    }

    /** Every change is made on a fresh private clone. Failure leaves the open page intact. */
    SqliteBook revise(Page page,Long row,Map<String,String> changes,CancellationSignal signal)throws IOException{
        if(!page.hasRowId||row!=null&&!page.rowIds.contains(row))throw new IOException("Нет такой строки с rowid");
        if(row!=null){
            int slot=page.rowIds.indexOf(row);
            for(String key:changes.keySet()){
                boolean allowed=false;
                boolean[] editable=page.editable.get(slot);
                for(int i=0;i<editable.length;i++)
                    if(editable[i]&&page.columns.get(page.first+i).name.equals(key)){allowed=true;break;}
                if(!allowed)throw new IOException("Поле только для чтения");
            }
        }
        File file=Files.createTempDirectory(temp.getParentFile().toPath(),"sqlite-").toFile();
        File draft=new File(file,"data.db");
        try{
            Ops.copy(temp,draft,n->signal.throwIfCanceled(),0);
            try(SQLiteDatabase write=SQLiteDatabase.openDatabase(draft.getPath(),null,SQLiteDatabase.OPEN_READWRITE|SQLiteDatabase.NO_LOCALIZED_COLLATORS)){
                write.disableWriteAheadLogging();
                try(Cursor mode=write.rawQuery("PRAGMA journal_mode=DELETE",null)){
                    if(!mode.moveToFirst()||!"delete".equalsIgnoreCase(mode.getString(0)))throw new IOException("Журнал WAL не поддерживается");
                }
                try(Cursor unsafe=write.rawQuery("SELECT 1 FROM sqlite_master WHERE type='trigger' OR upper(ltrim(sql)) LIKE 'CREATE VIRTUAL%' LIMIT 1",null,signal)){
                    if(unsafe.moveToFirst())throw new IOException("Базы с триггерами или виртуальными таблицами доступны только для чтения");
                }
                write.setForeignKeyConstraintsEnabled(true);
                write.beginTransaction();
                try{
                    String table=quoted(names.get(page.table));
                    ContentValues values=new ContentValues();
                    for(Map.Entry<String,String> pair:changes.entrySet()){
                        if(page.columns.stream().noneMatch(c->c.name.equals(pair.getKey())&&!c.primary&&!"BLOB".equalsIgnoreCase(c.type)))
                            throw new IOException("Поле только для чтения");
                        values.put(quoted(pair.getKey()),pair.getValue());
                    }
                    if(row==null){
                        if(values.size()==0)throw new IOException("Заполните хотя бы одно поле");
                        write.insertWithOnConflict(table,null,values,SQLiteDatabase.CONFLICT_ABORT);
                    }else{
                        String[] args={Long.toString(row)};
                        int touched=values.size()==0?write.delete(table,"rowid=?",args)
                            :write.updateWithOnConflict(table,values,"rowid=?",args,SQLiteDatabase.CONFLICT_ABORT);
                        if(touched!=1)throw new IOException("Изменение отменено");
                    }
                    signal.throwIfCanceled();
                    write.setTransactionSuccessful();
                }finally{write.endTransaction();}
                if(!write.isDatabaseIntegrityOk())throw new IOException("Ошибка проверки целостности");
            }
            signal.throwIfCanceled();
            return copy(temp.getParentFile(),new FileInputStream(draft),signal);
        }finally{SQLiteDatabase.deleteDatabase(draft);file.delete();}
    }

    File publish(File folder,String name)throws IOException{
        if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Папка недоступна");
        File dest=Ops.child(folder,name),part=Ops.child(folder,".atlas-"+UUID.randomUUID());
        try{Ops.copy(temp,part,n->{},0);Ops.move(part,dest);return dest;}
        finally{part.delete();}
    }
}
