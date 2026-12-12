package io.boxagent;
import org.json.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class AutoTuneTest {
    JSONObject request()throws Exception{
        return new JSONObject().put("pkg","test.tv").put("window",9).put("mode",0).put("plus",true).put("seconds",30);
    }
    JSONObject panel()throws Exception{return request().put("keys",new JSONArray().put("频道+"));}
    @Test public void direct()throws Exception{
        JSONObject command=new AutoTune(request(),panel()).action();
        assertEquals("press",command.getString("action"));
        assertEquals("频道+",command.getString("key"));
    }
    @Test public void down()throws Exception{
        JSONObject cmd=new AutoTune(request().put("mode",2),panel()).action();
        assertFalse(ChannelKeys.up(cmd.getInt("mode"),cmd.getBoolean("plus")));
        assertEquals(9,cmd.getInt("window"));
    }
    @Test(expected=LanHttp.Failure.class) public void unavailable()throws Exception{new AutoTune(request().put("plus",false),panel());}
    @Test(expected=LanHttp.Failure.class) public void changed()throws Exception{new AutoTune(request(),panel().put("window",10));}
    @Test(expected=LanHttp.Failure.class) public void tooFast()throws Exception{new AutoTune(request().put("seconds",4),panel());}
    @Test(expected=LanHttp.Failure.class) public void tooSlow()throws Exception{new AutoTune(request().put("seconds",3601),panel());}
}
