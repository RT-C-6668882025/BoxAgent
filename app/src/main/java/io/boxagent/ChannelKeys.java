package io.boxagent;

import java.util.*;

final class ChannelKeys {
    static final List<String> directions=Arrays.asList("上","下","左","右");
    static String key(CharSequence raw){
        if(raw==null)return "";
        String text=raw.toString().trim().replace(" ","").replace('＋','+').replace('－','-');
        if(text.matches("[0-9]"))return text;
        if(text.matches("下一频道|下一个频道|下一个台|下一台|频道\\+|CH\\+"))return "频道+";
        if(text.matches("上一频道|上一个频道|上一个台|上一台|频道-|CH-"))return "频道-";
        if(text.equals("频道列表")||text.equals("选台"))return "选台";
        if(text.matches("(?i)CCTV-?[0-9]{1,2}\\+?|[一-龥]{2,6}卫视"))return text;
        return "";
    }
    static boolean up(int mode,boolean plus){
        if(mode!=1&&mode!=2)throw new IllegalArgumentException();
        return (mode==1)==plus;
    }
    static boolean matches(String pkg,int window,String expected,int id){
        return !pkg.isEmpty()&&pkg.equals(expected)&&window==id;
    }
}
