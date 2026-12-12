package io.boxagent;

import java.util.*;
import java.util.regex.Pattern;

final class ChannelKeys {
    static final List<String> directions=Arrays.asList("上","下","左","右");
    private static final Pattern CHANNEL=Pattern.compile("(?i)CCTV-?[0-9]{1,2}\\+?|[一-龥]{2,6}卫视");

    static String key(CharSequence raw){
        if(raw==null)return "";
        String text=raw.toString().trim().replace(" ","").replace('＋','+').replace('－','-');
        if(text.length()==1&&text.charAt(0)>='0'&&text.charAt(0)<='9')return text;
        switch(text){
            case "下一频道":case "下一个频道":case "下一个台":case "下一台":case "频道+":case "CH+":return "频道+";
            case "上一频道":case "上一个频道":case "上一个台":case "上一台":case "频道-":case "CH-":return "频道-";
            case "频道列表":case "选台":return "选台";
            default:return CHANNEL.matcher(text).matches()?text:"";
        }
    }
    static boolean up(int mode,boolean plus){
        if(mode!=1&&mode!=2)throw new IllegalArgumentException();
        return (mode==1)==plus;
    }
    static boolean matches(String pkg,int window,String expected,int id){
        return !pkg.isEmpty()&&pkg.equals(expected)&&window==id;
    }
}
