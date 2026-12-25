package br.com.padstudio;
/** Pure envelope math, independent of clocks, hardware and Android APIs. */
final class LedFrames {
    private LedFrames(){}
    // LightState RGB controls use actual R/G/B intensities; do not rely on a driver
    // interpreting the high ARGB byte as brightness.
    static int physicalRgb(int argb){
        int a=argb>>>24,r=(argb>>>16)&255,g=(argb>>>8)&255,b=argb&255;
        return 0xff000000|(((r*a+127)/255)<<16)|(((g*a+127)/255)<<8)|((b*a+127)/255);
    }
    // Start at 100%, fade to zero, then return to 100%. Quantize to 1%.
    static int fadePercent(long millis,long period,boolean blackout){
        if(period<=0)throw new IllegalArgumentException("period");
        double phase=Math.floorMod(millis,period)/(double)period;
        int p=(int)Math.round(100*Math.abs(1-2*phase));
        return p;
    }
    static int fadeArgb(int base,int percent){return fadeArgb(base,percent,true);}
    static int fadeArgb(int base,int percent,boolean blackout){
        int a=base>>>24,alpha=(a*Math.max(0,Math.min(100,percent))+50)/100;
        // Avoid a zero RGB packet, even if a dark color quantizes to black at 1-2%.
        // This keeps the driver's light session active at the darkest representable hue.
        if(!blackout&&a>0&&(base&0xffffff)!=0){
            int maximum=Math.max((base>>>16)&255,Math.max((base>>>8)&255,base&255));
            alpha=Math.max(alpha,(128+maximum-1)/maximum);
        }
        return (alpha<<24)|(base&0xffffff);
    }
    static boolean differentRgb(int wanted,int read,int tolerance){
        return Math.abs(((wanted>>>16)&255)-((read>>>16)&255))>tolerance||
            Math.abs(((wanted>>>8)&255)-((read>>>8)&255))>tolerance||
            Math.abs((wanted&255)-(read&255))>tolerance;
    }
}
