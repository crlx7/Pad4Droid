package br.com.padstudio;

import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Locale;

final class TouchpadProbe {
    private int lastDevice=-1;
    private float lastX,lastY;
    private long lastTime;
    void reset(){lastDevice=-1;lastTime=0;}
    static boolean eligible(InputDevice d){
        if(d==null||d.isVirtual())return false;
        boolean pointing=d.supportsSource(InputDevice.SOURCE_TOUCHPAD)||d.supportsSource(InputDevice.SOURCE_MOUSE)||d.supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE)||d.supportsSource(InputDevice.SOURCE_TOUCH_NAVIGATION);
        String n=d.getName().toLowerCase(Locale.ROOT);
        return pointing||(d.supportsSource(InputDevice.SOURCE_TOUCHSCREEN)&&n.contains("touchpad"));
    }
    static boolean associated(InputDevice pad,InputDevice node){
        if(pad==null||!eligible(node))return false;
        if(pad.getId()==node.getId())return true;
        String p=pad.getName().toLowerCase(Locale.ROOT),n=node.getName().toLowerCase(Locale.ROOT);
        boolean named=n.equals(p)||n.startsWith(p+" ")||n.startsWith(p+"-")||n.startsWith(p+":");
        boolean sameIds=pad.getVendorId()==node.getVendorId()&&pad.getProductId()==node.getProductId()&&(pad.getVendorId()!=0||pad.getProductId()!=0);
        if(!named&&!sameIds)return false;
        int count=0;
        for(int id:InputDevice.getDeviceIds()){
            InputDevice d=InputDevice.getDevice(id);if(LightEngine.isPad(d)&&d.getVendorId()==pad.getVendorId()&&d.getProductId()==pad.getProductId()&&d.getName().equalsIgnoreCase(pad.getName()))count++;
        }
        return count<=1&&(sameIds||named);
    }
    static String sourceName(InputDevice d){
        if(d.supportsSource(InputDevice.SOURCE_TOUCHPAD))return "Touchpad";
        if(d.supportsSource(InputDevice.SOURCE_MOUSE_RELATIVE))return "Mouse relativo";
        if(d.supportsSource(InputDevice.SOURCE_MOUSE))return "Mouse/pointer";
        if(d.supportsSource(InputDevice.SOURCE_TOUCH_NAVIGATION))return "Navegação tátil";
        return "Toque";
    }
    static JSONObject scan(InputDevice pad){
        JSONObject result=new JSONObject();JSONArray nodes=new JSONArray();boolean auto=false;
        try{
            for(int id:InputDevice.getDeviceIds()){
                InputDevice d=InputDevice.getDevice(id);if(!eligible(d))continue;
                JSONObject o=new JSONObject();boolean match=associated(pad,d);auto|=match;
                o.put("id",id);o.put("name",d.getName());o.put("source",sourceName(d));o.put("associated",match);o.put("vendor",d.getVendorId());o.put("product",d.getProductId());nodes.put(o);
            }
            result.put("nodes",nodes);result.put("detected",auto);result.put("padId",pad==null?-1:pad.getId());
        }catch(Exception ignored){}
        return result;
    }
    JSONObject motion(InputDevice pad,MotionEvent e,int explicitNode){
        InputDevice node=e.getDevice();
        if(pad==null||!eligible(node))return null;
        if(explicitNode>=0?node.getId()!=explicitNode:!associated(pad,node))return null;
        int source=e.getSource(),action=e.getActionMasked();
        boolean pointer=e.isFromSource(InputDevice.SOURCE_MOUSE)||e.isFromSource(InputDevice.SOURCE_MOUSE_RELATIVE)||e.isFromSource(InputDevice.SOURCE_TOUCHPAD)||e.isFromSource(InputDevice.SOURCE_TOUCH_NAVIGATION)||(e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)&&node.getName().toLowerCase(Locale.ROOT).contains("touchpad"));
        if(!pointer)return null;
        try{
            long time=e.getEventTime();float x=e.getX(),y=e.getY();
            float dx=e.getAxisValue(MotionEvent.AXIS_RELATIVE_X),dy=e.getAxisValue(MotionEvent.AXIS_RELATIVE_Y);
            boolean reset=lastDevice!=node.getId()||time-lastTime>1000||action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_HOVER_ENTER;
            boolean moving=action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_HOVER_MOVE;
            if(moving&&dx==0&&dy==0&&!reset){dx=x-lastX;dy=y-lastY;}
            if(!moving){dx=0;dy=0;}
            lastDevice=node.getId();lastX=x;lastY=y;lastTime=time;
            JSONObject o=new JSONObject();o.put("id",pad.getId());o.put("node",node.getId());o.put("name",node.getName());o.put("source",sourceName(node));o.put("action",action);
            o.put("dx",Math.max(-2000,Math.min(2000,dx)));o.put("dy",Math.max(-2000,Math.min(2000,dy)));
            o.put("x",(double)x);o.put("y",(double)y);o.put("buttons",e.getButtonState());o.put("actionButton",e.getActionButton());o.put("pointers",e.getPointerCount());
            o.put("scrollX",(double)e.getAxisValue(MotionEvent.AXIS_HSCROLL));o.put("scrollY",(double)e.getAxisValue(MotionEvent.AXIS_VSCROLL));
            o.put("time",SystemClock.elapsedRealtime());
            if(e.isFromSource(InputDevice.SOURCE_TOUCHPAD)||e.isFromSource(InputDevice.SOURCE_TOUCHSCREEN)){
                InputDevice.MotionRange mx=node.getMotionRange(MotionEvent.AXIS_X,source),my=node.getMotionRange(MotionEvent.AXIS_Y,source);
                if(mx!=null&&my!=null&&mx.getRange()>0&&my.getRange()>0){o.put("nx",Math.max(0,Math.min(1,(x-mx.getMin())/mx.getRange())));o.put("ny",Math.max(0,Math.min(1,(y-my.getMin())/my.getRange())));}
            }
            return o;
        }catch(Exception ex){return null;}
    }
}
