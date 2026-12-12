package io.boxagent;
import org.junit.Test;
import static org.junit.Assert.*;
public class ChannelKeysTest {
    @Test public void swipeDirections(){assertTrue(ChannelKeys.up(1,true));assertFalse(ChannelKeys.up(1,false));assertFalse(ChannelKeys.up(2,true));assertTrue(ChannelKeys.up(2,false));}
    @Test(expected=IllegalArgumentException.class) public void disabled(){ChannelKeys.up(0,true);}
    @Test public void channelLabels(){
        assertEquals("频道+",ChannelKeys.key("频道 ＋"));
        assertEquals("频道-",ChannelKeys.key("上一台"));
        assertEquals("选台",ChannelKeys.key("频道列表"));
        assertEquals("CCTV-5",ChannelKeys.key("CCTV-5"));
        assertEquals("湖北卫视",ChannelKeys.key("湖北卫视"));
        assertEquals("0",ChannelKeys.key("0"));
    }
    @Test public void normalizedAliasesStayExact(){
        for(String s:new String[]{"下一频道","下一个频道","下一个台","下一台","频道 +","CH＋"})assertEquals("频道+",ChannelKeys.key(s));
        for(String s:new String[]{"上一频道","上一个频道","上一个台","上一台","频道 －","CH-"})assertEquals("频道-",ChannelKeys.key(s));
        for(String s:new String[]{"选台","频道列表"})assertEquals("选台",ChannelKeys.key(s));
        for(String s:new String[]{"cctv-5+","CCTV10","湖南卫视","9"})assertEquals(s,ChannelKeys.key(s));
        for(String s:new String[]{"","ch+","CCTV123","ＣＨ＋","１","5+","第5台"})assertEquals("",ChannelKeys.key(s));
    }
    @Test public void unknownLabels(){
        for(String s:new String[]{null,"支付","确认购买","123","下一集","频道+会员"})assertEquals("",ChannelKeys.key(s));
    }
    @Test public void staleWindow(){
        assertTrue(ChannelKeys.matches("tv",4,"tv",4));
        assertFalse(ChannelKeys.matches("tv",4,"tv",5));
        assertFalse(ChannelKeys.matches("tv",4,"other",4));
    }
}
