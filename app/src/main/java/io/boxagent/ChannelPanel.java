package io.boxagent;

import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.*;
import java.util.*;

final class ChannelPanel {
    private static final int[] DIR={View.FOCUS_UP,View.FOCUS_DOWN,View.FOCUS_LEFT,View.FOCUS_RIGHT};
    private final SortedSet<String> buttons=new TreeSet<>();
    private AccessibilityNodeInfo target;
    private final Set<String> duplicates=new HashSet<>();
    private int visited;

    private void scan(AccessibilityNodeInfo node,int depth,String pkg,String requested){
        if(++visited>160||depth>12||node.isPassword()||!pkg.contentEquals(String.valueOf(node.getPackageName())))return;
        if(node.isVisibleToUser()&&node.isEnabled()&&node.isClickable()){
            String key=ChannelKeys.key(node.getText());
            if(key.isEmpty())key=ChannelKeys.key(node.getContentDescription());
            // Detection needs only names. On a press, retain just the requested
            // node and keep scanning to reject ambiguous matches before acting.
            if(!key.isEmpty()&&(requested.isEmpty()||key.equals(requested))){
                if(!buttons.add(key))duplicates.add(key);
                else if(key.equals(requested))target=AccessibilityNodeInfo.obtain(node);
            }
        }
        for(int i=0;i<node.getChildCount()&&visited<160;i++){
            AccessibilityNodeInfo child=node.getChild(i);
            if(child!=null)try{scan(child,depth+1,pkg,requested);}finally{child.recycle();}
        }
    }
    JSONObject run(AccessibilityNodeInfo root,JSONObject request,String pkg)throws Exception{
        int window=root.getWindowId();
        boolean press="press".equals(request.getString("action"));
        if(press&&!ChannelKeys.matches(pkg,window,request.optString("pkg"),request.optInt("window",-1)))
            throw new LanHttp.Failure(409,"窗口已变化，请重新检测");
        String key=press?request.getString("key"):"";
        JSONObject result=new JSONObject().put("pkg",pkg).put("window",window);
        JSONArray keys=new JSONArray();
        AccessibilityNodeInfo focus=root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
        try{
            if(focus!=null&&focus.isVisibleToUser()&&!focus.isPassword()&&focus.isEnabled()&&pkg.equals(String.valueOf(focus.getPackageName()))){
                if(focus.isClickable()){
                    keys.put("确认");
                    if(key.equals("确认"))return result.put("accepted",focus.performAction(AccessibilityNodeInfo.ACTION_CLICK));
                }
                for(int i=0;i<DIR.length;i++){
                    String name=ChannelKeys.directions.get(i);
                    if(press&&!key.equals(name))continue;
                    AccessibilityNodeInfo next=focus.focusSearch(DIR[i]);
                    if(next!=null)try{
                        if(next.getWindowId()==window&&next.isEnabled()&&next.isVisibleToUser()&&next.isFocusable()&&!next.isPassword()&&pkg.equals(String.valueOf(next.getPackageName()))){
                            keys.put(name);
                            if(press)return result.put("accepted",next.performAction(AccessibilityNodeInfo.ACTION_FOCUS));
                        }
                    }finally{next.recycle();}
                }
            }
            scan(root,0,pkg,key);
            if(press){
                if(target==null||duplicates.contains(key))throw new LanHttp.Failure(409,"当前页面没有唯一匹配的按键，请重新检测");
                return result.put("accepted",target.performAction(AccessibilityNodeInfo.ACTION_CLICK));
            }
            for(String name:buttons)if(!duplicates.contains(name))keys.put(name);
            return result.put("keys",keys);
        }finally{
            if(focus!=null)focus.recycle();
            if(target!=null)target.recycle();
        }
    }
}
