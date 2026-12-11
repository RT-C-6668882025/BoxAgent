package io.boxagent;
import static org.junit.Assert.*;
import org.junit.Test;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
public class StreamTest {
 private static JSONObject parse(String s)throws Exception{return ChatStream.read(new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8)),ignore->{});}
 private static String event(JSONObject delta)throws Exception{return "data: "+new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("delta",delta)))+"\n\n";}
 @Test public void textAndUsageSurviveStreaming()throws Exception{
  String stream=event(new JSONObject().put("content","设备"))+event(new JSONObject().put("content","在线"))+"data: {\"usage\":{\"total_tokens\":9},\"choices\":[]}\n\ndata: [DONE]\n\n";
  JSONObject r=parse(stream);assertEquals(9,r.getJSONObject("usage").getInt("total_tokens"));assertEquals("设备在线",r.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"));
 }
 @Test public void reconstructsToolCallFragments()throws Exception{
  JSONObject a=new JSONObject().put("index",0).put("id","call1").put("function",new JSONObject().put("name","device_").put("arguments","{"));
  JSONObject b=new JSONObject().put("index",0).put("function",new JSONObject().put("name","status").put("arguments","}"));
  String stream=event(new JSONObject().put("tool_calls",new JSONArray().put(a)))+event(new JSONObject().put("tool_calls",new JSONArray().put(b)))+"data: [DONE]\n\n";
  JSONObject call=parse(stream).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getJSONArray("tool_calls").getJSONObject(0);
  assertEquals("call1",call.getString("id"));assertEquals("device_status",call.getJSONObject("function").getString("name"));assertEquals("{}",call.getJSONObject("function").getString("arguments"));
 }
 @Test public void incompleteOutputIsNotSuccess(){assertThrows(IOException.class,()->parse(event(new JSONObject().put("content","半句"))));}
 @Test public void tooManyToolCallsFail(){assertThrows(IOException.class,()->parse(event(new JSONObject().put("tool_calls",new JSONArray().put(new JSONObject().put("index",4))))));}
}
