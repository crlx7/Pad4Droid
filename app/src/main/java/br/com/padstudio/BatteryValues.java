package br.com.padstudio;
import java.util.Locale;

final class BatteryValues {
    private BatteryValues(){}
    static int percent(float capacity){return capacity>=0f&&capacity<=1f?Math.round(capacity*100f):-1;}
    static boolean valid(int n){return n>=0&&n<=100;}
    static String baseName(String name){
        if(name==null)return "";
        String n=name.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
        return n.replaceFirst("(?i)(?:[ :\\-]+)(?:touchpad|touch pad|motion sensors?|motion|accelerometer|gyroscope|gamepad|joystick)$","").trim();
    }
    static boolean sameName(String a,String b){String x=baseName(a);return !x.isEmpty()&&x.equals(baseName(b));}
}
