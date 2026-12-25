package br.com.padstudio;
final class LedFramesTest {
    public static void main(String[] args){
        if(LedFrames.physicalRgb(0x80ff8000)!=0xff804000)throw new AssertionError("RGB intensity");
        if(LedFrames.physicalRgb(0x00ffffff)!=0xff000000)throw new AssertionError("off");
        if(LedFrames.physicalRgb(0xffffcc99)!=0xffffcc99)throw new AssertionError("full intensity");
        int base=0xffff4000;
        for(int i=0;i<=200;i++){
            long t=i*20;
            int pct=LedFrames.fadePercent(t,4000,true);
            int expected=Math.abs(100-i);
            if(pct!=expected)throw new AssertionError("one-percent fade "+i+" "+pct);
            int frame=LedFrames.fadeArgb(base,pct);
            if((frame&0xffffff)!=(base&0xffffff))throw new AssertionError("hue changed");
            if(i==100&&LedFrames.physicalRgb(frame)!=0xff000000)throw new AssertionError("zero");
            if(i==0||i==200)if(frame!=base)throw new AssertionError("full");
        }
        if(LedFrames.fadePercent(2000,4000,false)!=0)throw new AssertionError("visual zero");
        for(int sample:new int[]{0xffff4000,0xff0000ff,0xff003300,0x40004400,0xff111111,0x10000110}){
            int prev=0;
            for(int i=0;i<=200;i++){
                int pct=LedFrames.fadePercent(i*20L,4000,false);
                int frame=LedFrames.fadeArgb(sample,pct,false);
                int rgb=LedFrames.physicalRgb(frame)&0xffffff;
                if(rgb==0)throw new AssertionError("anti-flash sent zero "+Integer.toHexString(sample));
                if(i>0&&i<=100&&rgb>prev)throw new AssertionError("unexpected brightening");
                if(i>100&&rgb<prev)throw new AssertionError("unexpected dimming");
                prev=rgb;
            }
        }
        if(!LedFrames.differentRgb(0xffff0000,0xff0000ff,24))throw new AssertionError("mismatch");
        if(LedFrames.differentRgb(0xffff0000,0xfff51100,24))throw new AssertionError("tolerance");
        if(LedFrames.fadePercent(4000,4000,true)!=100)throw new AssertionError("repeat");
        if(LedFrames.fadeArgb(0x80ff0000,50)!=0x40ff0000)throw new AssertionError("preserve configured brightness");
        System.out.println("PASS: 100->0->100 in exact 1% steps at 20 ms, hue preserved, anti-flash floor (no zero packet), configured brightness, readback tolerance");
    }
}
