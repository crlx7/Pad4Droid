package br.com.padstudio;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.InputDevice;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import org.json.JSONObject;

/** Opt-in, local and bounded journal. No key presses, app history, Bluetooth addresses or serial numbers. */
final class DiagnosticLog {
    private static final int MAX=48000;
    private static DiagnosticLog singleton;
    private final SharedPreferences prefs;
    private String journal;
    private boolean enabled;
    private final java.util.Set<Integer> connected=new java.util.HashSet<>();
    private DiagnosticLog(Context c){prefs=c.getSharedPreferences("diagnostic_log",Context.MODE_PRIVATE);enabled=prefs.getBoolean("enabled",false);journal=prefs.getString("journal","");}
    static synchronized DiagnosticLog get(Context c){if(singleton==null)singleton=new DiagnosticLog(c.getApplicationContext());return singleton;}
    synchronized boolean enabled(){return enabled;}
    synchronized void setEnabled(boolean value){enabled=value;connected.clear();prefs.edit().putBoolean("enabled",value).apply();if(value)add("logging","START");}
    synchronized void clear(){journal="";prefs.edit().remove("journal").apply();}
    synchronized void add(String category,String detail){
        if(!enabled)return;
        String time=new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z",Locale.ROOT).format(new Date());
        String clean=detail.replaceAll("[\\r\\n\\t]"," ");
        if(clean.length()>350)clean=clean.substring(0,350);
        journal+=time+" ["+category+"] "+clean+"\n";
        if(journal.length()>MAX){int start=journal.indexOf('\n',journal.length()-MAX);journal=journal.substring(start<0?journal.length()-MAX:start+1);}
        prefs.edit().putString("journal",journal).apply();
    }
    synchronized void connected(InputDevice d){
        if(enabled&&d!=null&&connected.add(d.getId()))add("controller","CONNECTED "+pad(d));
    }
    synchronized void disconnected(int id){if(connected.remove(id))add("controller","DISCONNECTED");}
    static String pad(InputDevice d){
        if(d==null)return "none";
        return String.format(Locale.ROOT,"VID=%04X PID=%04X RGB=%d",d.getVendorId(),d.getProductId(),LightEngine.rgbCount(d));
    }
    synchronized String report(){
        return "Pad4Droid 1.0 | build 12 | Android API "+Build.VERSION.SDK_INT+"\n"+
            "Opt-in diagnostic journal. No button history, device name, Bluetooth address or app usage history.\n"+
            "Review before sharing.\n\n"+(journal.isEmpty()?"No recorded events.\n":journal);
    }
    synchronized String state(){
        JSONObject o=new JSONObject();try{o.put("enabled",enabled);o.put("report",report());}catch(Exception ignored){}return o.toString();
    }
}
