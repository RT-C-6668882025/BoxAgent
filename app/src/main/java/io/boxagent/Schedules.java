package io.boxagent;
import android.content.*;
import java.util.*;
import org.json.*;
final class Schedules {
 private final SharedPreferences prefs;private final Agent agent;private final BoxApi api;private boolean first=true;
 Schedules(BoxApi a){api=a;agent=a.agent;prefs=a.c.getSharedPreferences("schedules",0);}
 synchronized JSONArray list()throws JSONException{return new JSONArray(prefs.getString("items","[]"));}
 synchronized void edit(JSONObject b)throws Exception{
  JSONArray items=list();if(b.has("remove")){for(int i=items.length()-1;i>=0;i--)if(items.getJSONObject(i).getString("id").equals(b.getString("remove")))items.remove(i);}
  else{String prompt=b.getString("prompt").trim(),profile=b.getString("profile"),kind=b.getString("kind");int minutes=b.optInt("minutes",60);
   if(items.length()>=12||prompt.isEmpty()||prompt.length()>2000||(!kind.equals("start")&&!kind.equals("interval"))||minutes<5||minutes>43200||!api.vault.load().has(profile)||profile.startsWith("$"))throw new LanHttp.Failure(400,"计划参数无效");
   items.put(BoxApi.obj("id",UUID.randomUUID().toString()).put("prompt",prompt).put("profile",profile).put("kind",kind).put("minutes",minutes).put("next",System.currentTimeMillis()+minutes*60000L));}
  save(items);
 }
 private void save(JSONArray items)throws java.io.IOException{if(!prefs.edit().putString("items",items.toString()).commit())throw new java.io.IOException();}
 synchronized void tick()throws Exception{JSONArray items=list();long now=System.currentTimeMillis();boolean startup=first;first=false;
  for(int i=0;i<items.length();i++){JSONObject s=items.getJSONObject(i);boolean interval=s.getString("kind").equals("interval");
   if(interval?now<s.getLong("next"):!startup)continue;
   if(interval){s.put("next",now+s.getInt("minutes")*60000L);save(items);}
   try{agent.submit(s);api.log("已提交计划任务");}catch(Exception e){api.log("计划任务未提交 · "+e.getClass().getSimpleName());}
  }
 }
 synchronized void clear(){prefs.edit().clear().commit();}
}
