package io.boxagent;
import android.content.*;
import android.database.*;
import android.database.sqlite.*;
import org.json.*;
final class History extends SQLiteOpenHelper {
 History(Context c){super(c,"tasks.db",null,1);}
 public void onCreate(SQLiteDatabase db){db.execSQL("CREATE TABLE tasks(id TEXT PRIMARY KEY, prompt TEXT, state TEXT, answer TEXT, stamp INTEGER)");}
 public void onUpgrade(SQLiteDatabase db,int a,int b){throw new IllegalStateException();}
 synchronized void recover(){getWritableDatabase().execSQL("UPDATE tasks SET state='已中断' WHERE state IN ('等待中','执行中')");}
 synchronized void add(String id,String prompt){SQLiteDatabase db=getWritableDatabase();ContentValues v=new ContentValues();v.put("id",id);v.put("prompt",prompt);v.put("state","等待中");v.put("answer","");v.put("stamp",System.currentTimeMillis());db.insertOrThrow("tasks",null,v);db.execSQL("DELETE FROM tasks WHERE id IN (SELECT id FROM tasks WHERE state NOT IN ('等待中','执行中') ORDER BY stamp DESC LIMIT -1 OFFSET 80)");}
 synchronized void update(String id,String state,String answer){ContentValues v=new ContentValues();v.put("state",state);v.put("answer",answer);getWritableDatabase().update("tasks",v,"id=? AND state IN ('等待中','执行中')",new String[]{id});}
 synchronized JSONArray list()throws JSONException{JSONArray a=new JSONArray();try(Cursor r=getReadableDatabase().rawQuery("SELECT id,prompt,state,answer,stamp FROM tasks ORDER BY stamp DESC LIMIT 80",null)){while(r.moveToNext())a.put(BoxApi.obj("id",r.getString(0)).put("prompt",r.getString(1)).put("state",r.getString(2)).put("answer",r.getString(3)).put("time",r.getLong(4)));}return a;}
}
