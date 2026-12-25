package br.com.padstudio;
public final class BatteryValuesTest {
    public static void main(String[] args){
        check(BatteryValues.percent(0f)==0);
        check(BatteryValues.percent(.75f)==75);
        check(BatteryValues.percent(1f)==100);
        check(BatteryValues.percent(Float.NaN)==-1);
        check(BatteryValues.percent(Float.POSITIVE_INFINITY)==-1);
        check(BatteryValues.percent(-1f)==-1);
        check(BatteryValues.percent(1.01f)==-1);
        check(!BatteryValues.valid(-1)&&!BatteryValues.valid(101));
        check(BatteryValues.sameName("Wireless Controller Touchpad","Wireless Controller"));
        check(BatteryValues.sameName("Wireless Controller Motion Sensors","Wireless Controller"));
        check(!BatteryValues.sameName("Wireless Controller","Wireless Controller 2"));
        check(!BatteryValues.sameName(null,null));
        System.out.println("BatteryValues tests passed");
    }
    static void check(boolean v){if(!v)throw new AssertionError();}
}
