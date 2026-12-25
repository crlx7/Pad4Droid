package br.com.padstudio;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.hardware.input.InputManager;
import android.hardware.lights.Light;
import android.hardware.lights.LightState;
import android.hardware.lights.LightsManager;
import android.hardware.lights.LightsRequest;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.InputDevice;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/** Single owner of input-light sessions, shared by the UI and the opt-in foreground service. */
public final class LightEngine implements InputManager.InputDeviceListener {
    public interface Observer {
        void onLightState(JSONObject state);
        void onLightResult(boolean ok,String text);
        void onBackgroundState(JSONObject state);
    }
    private static LightEngine singleton;
    public static synchronized LightEngine get(Context c) {
        if(singleton==null)singleton=new LightEngine(c.getApplicationContext());
        return singleton;
    }
    private final SharedPreferences prefs;
    private final InputManager input;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ArrayList<Observer> observers=new ArrayList<>();
    private final ConcurrentHashMap<Integer,Slot> slots=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer,Runnable> pending=new ConcurrentHashMap<>();
    private boolean attached=false,foreground=false;
    private volatile boolean service=false;
    private static final long CHECK_MS=250, MIN_WRITE_MS=240;
    private final Context context;
    private String activePackage="",windowPackage="",detection="none";
    private long lastResume=0,lastQuery=0,windowAt=0;
    private boolean hasRules=false;
    private int testId=-1;private long testUntil=0;private String testPkg="";
    public void windowPackage(String pkg){
        // Only keep a package in memory while automations are running.
        if(!service||!hasRules)return;
        windowPackage=pkg;windowAt=System.currentTimeMillis();updateApp();checkConnected(false);
    }
    public void clearWindowPackage(){windowPackage="";windowAt=0;lastQuery=0;}
    private void updateApp(){
        if(!service||!hasRules){activePackage="";detection="none";return;}
        if(foreground){activePackage=context.getPackageName();detection="local";return;}
        try{
            android.os.PowerManager pm=context.getSystemService(android.os.PowerManager.class);
            if(pm!=null&&!pm.isInteractive()){activePackage="";lastResume=0;lastQuery=0;clearWindowPackage();return;}
            long now=System.currentTimeMillis();
            if(lastResume>now){lastResume=0;lastQuery=0;}
            if(AppWindowService.connected&&!windowPackage.isEmpty()&&windowAt>=lastResume){
                activePackage=windowPackage;detection="window";
            }
            if(!Rules.allowed(context)){if(!"window".equals(detection)){activePackage="";detection="none";}return;}
            if(now-lastQuery<650)return;
            android.app.usage.UsageStatsManager mgr=context.getSystemService(android.app.usage.UsageStatsManager.class);
            android.app.usage.UsageEvents events=mgr.queryEvents(lastQuery==0?now-3600000L:Math.min(lastQuery-5000,now-5000),now);
            lastQuery=now;
            android.app.usage.UsageEvents.Event e=new android.app.usage.UsageEvents.Event();
            while(events!=null&&events.hasNextEvent()){
                events.getNextEvent(e);
                if(e.getEventType()==1&&e.getTimeStamp()>=lastResume){
                    lastResume=e.getTimeStamp();
                    if(lastResume>=windowAt||!AppWindowService.connected){
                        activePackage=e.getPackageName();detection="usage";
                    }
                }
            }
            // Some OEMs delay individual events. Fall back to recent last-used timestamps
            // only if no foreground event was available, never to old historical usage.
            if((activePackage.isEmpty()||context.getPackageName().equals(activePackage))&&now-lastResume>2000&&!AppWindowService.connected){
                java.util.List<android.app.usage.UsageStats> stats=mgr.queryUsageStats(android.app.usage.UsageStatsManager.INTERVAL_DAILY,now-20000,now);
                long latest=0;String pkg="";
                if(stats!=null)for(android.app.usage.UsageStats st:stats)if(st.getLastTimeUsed()>latest){latest=st.getLastTimeUsed();pkg=st.getPackageName();}
                if(latest>lastResume&&now-latest<10000){activePackage=pkg;lastResume=latest;detection="usage";}
            }
        }catch(Exception ignored){}
    }
    public void rules(int id,String json){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d))return;
        try{new JSONObject(json);}catch(Exception ex){return;}
        prefs.edit().putString("rules."+descriptor(d),json).apply();
        Config base=config(d);
        if(!base.hasColor&&json.length()>2){base.hasColor=true;base.argb=Color.rgb(0,0,255);base.restore=true;persist(d,base);}
        hasRules=true;lastQuery=0;updateApp();
        // Never cancel a pending manual color write when syncing the rule table.
        if(!pending.containsKey(id))checkOne(d,false);
    }
    public void testRule(int id,String pkg){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d)||!foreground)return;
        try{
            String raw=prefs.getString("rules."+descriptor(d),"{}");
            if(!new JSONObject(raw).optString(pkg).matches("#[0-9a-fA-F]{6}")){notifyResult(false,"Salve a regra antes de testar.");return;}
            testId=id;testPkg=pkg;testUntil=SystemClock.elapsedRealtime()+5000;
            Config c=effective(d);apply(d,c,false,false,false);
            handler.postDelayed(()->{if(SystemClock.elapsedRealtime()>=testUntil){testId=-1;testPkg="";checkConnected(false);}},5100);
            notifyResult(true,"Teste da regra iniciado por cinco segundos.");
        }catch(Exception ex){notifyResult(false,"Não foi possível testar a regra.");}
    }
    public void effect(int id,String effect){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d)||rgbCount(d)==0)return;
        Config c=config(d);
        String oldEffect=c.effect;
        c.effect=java.util.Arrays.asList("steady","breath","charge","christmas","pulse","heartbeat","rainbow","ocean","sunset","police","candle","beacon").contains(effect)?effect:"steady";
        persist(d,c);Slot slot=slots.get(id);if(slot!=null&&!oldEffect.equals(c.effect)){stopFade(slot);slot.effectStart=SystemClock.elapsedRealtime();}
        if(!pending.containsKey(id))checkOne(d,false);
    }
    public void fadeOptions(int id,int period,int interval,boolean blackout){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d))return;
        Config c=config(d);int oldPeriod=c.fadePeriod,oldInterval=c.fadeInterval;boolean oldBlackout=c.fadeBlackout;
        c.fadePeriod=Math.max(4000,Math.min(8000,period));
        c.fadeInterval=interval<=20?20:interval<=40?40:80;c.fadeBlackout=blackout;
        persist(d,c);Slot slot=slots.get(id);if(slot!=null&&(oldPeriod!=c.fadePeriod||oldInterval!=c.fadeInterval||oldBlackout!=c.fadeBlackout))stopFade(slot);
        if(!pending.containsKey(id))checkOne(d,false);
    }
    private boolean isFade(Config c){
        return c.ruleApp.isEmpty()&&c.hasColor&&c.restore&&Color.alpha(c.argb)>0
            &&(c.argb&0xffffff)!=0&&("breath".equals(c.effect)||"charge".equals(c.effect))
            &&(foreground||service);
    }
    private void stopFade(Slot slot){
        if(slot==null)return;
        if(slot.fadeTask!=null){handler.removeCallbacks(slot.fadeTask);slot.fadeTask=null;}
        slot.fadeActive=false;
    }
    private void startFade(InputDevice d,Slot slot,Config c){
        if(slot.failed||slot.session==null||slot.lights==null)return;
        if(slot.fadeActive&&slot.fadeBase==c.argb&&slot.fadePeriod==c.fadePeriod
                &&slot.fadeRequestedInterval==c.fadeInterval&&slot.fadeBlackout==c.fadeBlackout)return;
        stopFade(slot);
        final int id=d.getId();
        slot.fadeBase=c.argb;slot.fadePeriod=c.fadePeriod;slot.fadeRequestedInterval=c.fadeInterval;
        slot.fadeFrameInterval=Math.max(c.fadeInterval,c.fadePeriod/200);slot.fadeBlackout=c.fadeBlackout;
        slot.fadeStart=SystemClock.uptimeMillis();slot.fadeStep=0;slot.fadePercent=100;slot.fadeActive=true;slot.slowFrames=0;
        slot.fadeTask=new Runnable(){public void run(){
            if(slots.get(id)!=slot||slot.fadeTask!=this)return;
            if(!slot.fadeActive||!attached||(!foreground&&!service)){stopFade(slot);return;}
            long now=SystemClock.uptimeMillis();
            // Advance exactly one percentage point, even if Android delays a frame.
            int percent=LedFrames.fadePercent(slot.fadeStep*(slot.fadePeriod/200L),slot.fadePeriod,slot.fadeBlackout);
            slot.fadeStep=(slot.fadeStep+1)%200;
            int frame=LedFrames.fadeArgb(slot.fadeBase,percent,slot.fadeBlackout);
            slot.fadePercent=percent;
            // Wait at least one frame interval. Never queue a backlog, reopen a session,
            // read the driver, or persist application preferences on the animation path.
            if(LedFrames.physicalRgb(frame)!=LedFrames.physicalRgb(slot.argb)){
                try{
                    long before=SystemClock.uptimeMillis();
                    LightsRequest req=request(slot.lights,slot.target,frame);
                    if(req==null)throw new IllegalStateException("No RGB lights");
                    slot.session.requestLights(req);
                    slot.lastWrite=SystemClock.elapsedRealtime();slot.argb=frame;
                    long cost=SystemClock.uptimeMillis()-before;
                    if(cost>slot.fadeFrameInterval/2){
                        if(++slot.slowFrames>=3){slot.fadeFrameInterval=Math.min(160,Math.max(40,slot.fadeFrameInterval*2));slot.slowFrames=0;}
                    }else slot.slowFrames=0;
                }catch(Exception ex){
                    stopFade(slot);slot.failed=true;slot.applied=false;
                    // Do not keep hammering a driver which rejected a frame. Persist a safe
                    // steady fallback and attempt recovery once, only if this device/session still exists.
                    Config safe=config(d);safe.effect="steady";safe.fadeInterval=80;safe.fadeBlackout=false;persist(d,safe);
                    InputDevice live=InputDevice.getDevice(id);if(live!=null)publish(live);
                    notifyResult(false,"A animação falhou. Modo fixo e compatibilidade ativados. Se a luz travar, desligue e ligue o controle.");
                    handler.postDelayed(()->{
                        InputDevice connected=InputDevice.getDevice(id);
                        if(slots.get(id)!=slot||!slot.failed||!isPad(connected)||!descriptor(connected).equals(slot.descriptor)||(!foreground&&!service))return;
                        Config latest=effective(connected);
                        if(latest.hasColor&&latest.restore&&"steady".equals(latest.effect)){
                            close(id);apply(connected,latest,false,false,false);
                        }
                    },750);
                    return;
                }
            }
            long wait=Math.max(5,slot.fadeFrameInterval-(SystemClock.uptimeMillis()-now));
            handler.postDelayed(this,wait);
        }};
        handler.post(slot.fadeTask);
    }
    private int scaled(int argb,double gain){
        if(Color.alpha(argb)==0)return argb;
        int r=(int)Math.round(Color.red(argb)*gain),g=(int)Math.round(Color.green(argb)*gain),b=(int)Math.round(Color.blue(argb)*gain);
        if((r|g|b)==0&&((argb&0xffffff)!=0)){if(Color.red(argb)>=Color.green(argb)&&Color.red(argb)>=Color.blue(argb))r=1;else if(Color.green(argb)>=Color.blue(argb))g=1;else b=1;}
        return Color.argb(Color.alpha(argb),r,g,b);
    }
    private Config effective(InputDevice d){
        Config c=config(d);
        String json=prefs.getString("rules."+descriptor(d),"{}");
        if(json.length()>2)hasRules=true;
        boolean testing=foreground&&testId==d.getId()&&SystemClock.elapsedRealtime()<testUntil;
        String pkg=testing?testPkg:activePackage;
        if(c.restore&&(service||testing)&&!pkg.isEmpty())try{
            String hex=new JSONObject(json).optString(pkg,"");
            if(hex.matches("#[0-9a-fA-F]{6}")){
                c.argb=pack(hex,Color.alpha(c.argb)==0?255:Color.alpha(c.argb));c.hasColor=true;c.ruleApp=pkg;return c;
            }
        }catch(Exception ignored){}
        if(c.hasColor&&c.restore&&Color.alpha(c.argb)>0&&(foreground||service)){
            Slot slot=slots.get(d.getId());
            long t=slot==null?0:Math.max(0,SystemClock.elapsedRealtime()-slot.effectStart);
            double phase=(t%6400)/6400.0;
            int alpha=Color.alpha(c.argb);
            // Fade effects use the dedicated fast frame scheduler; other effects keep the conservative polling cadence.
            switch(c.effect){
                case "breath":case "charge":break;
                case "christmas":c.argb=Color.argb(alpha,(t/3000)%2==0?255:0,(t/3000)%2==0?0:160,0);break;
                case "pulse":c.argb=scaled(c.argb,(t%2400<1200)?1:.08);break;
                case "heartbeat":{long m=t%3200;c.argb=scaled(c.argb,(m<360||(m>=720&&m<1080))?1:.12);break;}
                case "beacon":c.argb=scaled(c.argb,t%4000<700?1:.08);break;
                case "rainbow":c.argb=Color.HSVToColor(alpha,new float[]{(t%14000)*360f/14000f,1,1});break;
                case "ocean":c.argb=Color.HSVToColor(alpha,new float[]{190f+35f*(float)Math.sin(phase*2*Math.PI),1,.85f});break;
                case "sunset":c.argb=Color.HSVToColor(alpha,new float[]{25f+22f*(float)Math.sin(phase*2*Math.PI),1,.9f});break;
                case "police":c.argb=(t/1800)%2==0?Color.argb(alpha,255,0,0):Color.argb(alpha,0,0,255);break;
                case "candle":c.argb=Color.argb(alpha,200+(int)(40*Math.sin(t/420.0)),45+(int)(18*Math.sin(t/300.0)),1);break;
            }
        }
        return c;
    }
    private static final class Slot {
        LightsManager.LightsSession session;
        String descriptor="",target="",ruleApp="";
        long effectStart=SystemClock.elapsedRealtime(),lastStatus=0;
        volatile int argb=0;
        volatile boolean applied=false;
        int generation=0; boolean failed=false,readbackMismatch=false,reasserted=false;int mismatchCount=0;
        volatile long lastWrite=0;
        List<Light> lights;
        Runnable fadeTask;boolean fadeActive=false,fadeBlackout=false;
        int fadeBase,fadePeriod=4000,fadeRequestedInterval=20,fadeFrameInterval=20,fadePercent=100,slowFrames,fadeStep;
        long fadeStart;
        String baseline="";
        String lastPublished="";
    }
    private static final class Config {
        int argb;boolean hasColor;boolean restore=true;String target="",effect="steady",ruleApp="";
        int fadePeriod=4000,fadeInterval=20;boolean fadeBlackout=false;
        Config(){}
    }
    private LightEngine(Context c) {
        context=c; prefs=c.getSharedPreferences("padstudio_light_v2",Context.MODE_PRIVATE);
        for(String k:prefs.getAll().keySet())if(k.startsWith("rules."))hasRules=true;
        input=(InputManager)c.getSystemService(Context.INPUT_SERVICE);
    }
    static boolean isPad(InputDevice d) {
        return d!=null&&!d.isVirtual()&&(d.supportsSource(InputDevice.SOURCE_GAMEPAD)||d.supportsSource(InputDevice.SOURCE_JOYSTICK));
    }
    private String descriptor(InputDevice d){return d.getDescriptor()==null?d.getName()+":"+d.getVendorId()+":"+d.getProductId():d.getDescriptor();}
    private String prefKey(InputDevice d){return "color."+descriptor(d);}
    private Config config(InputDevice d){
        Config c=new Config();if(d==null)return c;
        try{String raw=prefs.getString(prefKey(d),null);if(raw!=null){
            JSONObject o=new JSONObject(raw);c.hasColor=o.optBoolean("hasColor");c.argb=o.optInt("argb");c.restore=o.optBoolean("restore",true);c.target=o.optString("target","");c.effect=o.optString("effect","steady");c.fadePeriod=o.optInt("fadePeriod",4000);c.fadeInterval=o.optInt("fadeInterval",20);c.fadeBlackout=o.optInt("fadePolicyVersion",0)>=2&&o.optBoolean("fadeBlackout",false);
        }}catch(Exception ignored){}
        return c;
    }
    private void persist(InputDevice d,Config c){
        try{JSONObject o=new JSONObject();o.put("hasColor",c.hasColor);o.put("argb",c.argb);o.put("restore",c.restore);o.put("target",c.target);o.put("effect",c.effect);o.put("fadePeriod",c.fadePeriod);o.put("fadeInterval",c.fadeInterval);o.put("fadeBlackout",c.fadeBlackout);o.put("fadePolicyVersion",2);prefs.edit().putString(prefKey(d),o.toString()).apply();}catch(Exception ignored){}
    }
    public boolean backgroundRequested(){return prefs.getBoolean("background",false);}
    public void setBackgroundRequested(boolean value){prefs.edit().putBoolean("background",value).apply();publishBackground();}
    /** Stop the monitor and close driver sessions without discarding saved colors or profiles. */
    public void shutdownForExit(Observer observer){
        prefs.edit().putBoolean("background",false).commit();
        foreground=false;service=false;testId=-1;testPkg="";testUntil=0;activePackage="";lastResume=0;
        clearWindowPackage();
        observers.remove(observer);
        updateOwner();
    }
    public JSONObject backgroundState(){
        JSONObject o=new JSONObject();try{o.put("requested",backgroundRequested());o.put("running",service);}catch(Exception ignored){}return o;
    }
    private void publishBackground(){JSONObject o=backgroundState();for(Observer observer:new ArrayList<>(observers))observer.onBackgroundState(o);}
    public void addObserver(Observer o){if(!observers.contains(o))observers.add(o);updateOwner();}
    public void removeObserver(Observer o){observers.remove(o);if(observers.isEmpty())foreground=false;updateOwner();}
    public void setForeground(boolean value){foreground=value;lastQuery=0;if(value){activePackage=context.getPackageName();updateOwner();checkConnected(true);}else{testId=-1;testPkg="";testUntil=0;activePackage="";lastResume=0;clearWindowPackage();if(!service)checkConnected(false);}}
    public void serviceRunning(boolean value){DiagnosticLog.get(context).add("monitor",value?"START":"STOP");service=value;updateApp();publishBackground();updateOwner();checkConnected(true);}
    private void updateOwner(){
        boolean needed=service||!observers.isEmpty();
        if(needed&&!attached){
            attached=true;
            if(input!=null)input.registerInputDeviceListener(this,handler);
            handler.post(poll);
            checkConnected(false);
        }else if(!needed&&attached){
            attached=false;
            if(input!=null)input.unregisterInputDeviceListener(this);
            handler.removeCallbacks(poll);
            for(Runnable r:pending.values())handler.removeCallbacks(r);pending.clear();
            for(Integer id:new ArrayList<>(slots.keySet()))close(id);
        }
    }
    private final Runnable poll=new Runnable(){public void run(){
        if(!attached)return;
        // Without background permission, do not repeatedly wake/check the hardware when hidden.
        if(foreground||service){updateApp();checkConnected(false);}
        handler.postDelayed(this,CHECK_MS);
    }};
    private void notifyResult(boolean ok,String text){DiagnosticLog.get(context).add("RGB", (ok?"OK ":"FAILED ")+text);for(Observer o:new ArrayList<>(observers))o.onLightResult(ok,text);}
    private void publish(InputDevice d){if(d==null)return;JSONObject o=status(d);for(Observer observer:new ArrayList<>(observers))observer.onLightState(o);}
    private void publishIfChanged(InputDevice d,Slot s){
        JSONObject o=status(d);String key=o.toString();
        if(s==null||!key.equals(s.lastPublished)){if(s!=null)s.lastPublished=key;for(Observer observer:new ArrayList<>(observers))observer.onLightState(o);}
    }
    private void close(int id){
        Slot s=slots.remove(id);if(s!=null){stopFade(s);s.generation++;if(Build.VERSION.SDK_INT>=31&&s.session!=null)try{s.session.close();}catch(Exception ignored){}}
    }
    private void cancelPending(int id){Runnable r=pending.remove(id);if(r!=null)handler.removeCallbacks(r);}
    public static int monoChannel(Light l){
        if(l.hasRgbControl()||!l.hasBrightnessControl()||l.getType()!=Light.LIGHT_TYPE_INPUT)return -1;
        String name=l.getName().toLowerCase(Locale.ROOT);
        if(name.matches(".*(^|[^a-z])red([^a-z]|$).*"))return 0;
        if(name.matches(".*(^|[^a-z])green([^a-z]|$).*"))return 1;
        if(name.matches(".*(^|[^a-z])blue([^a-z]|$).*"))return 2;
        return -1;
    }
    private static boolean controllable(Light l){return l.hasRgbControl()||monoChannel(l)>=0;}
    public static int rgbCount(InputDevice d){
        if(Build.VERSION.SDK_INT<31||d==null)return 0;
        try {int n=0;for(Light l:d.getLightsManager().getLights())if(controllable(l))n++;return n;}catch(Exception ex){return 0;}
    }
    public static JSONArray lightInfo(InputDevice d){
        JSONArray arr=new JSONArray();if(Build.VERSION.SDK_INT<31||d==null)return arr;
        try{
            LightsManager manager=d.getLightsManager();
            for(Light l:manager.getLights()){
                JSONObject o=new JSONObject();o.put("id",l.getId());o.put("name",l.getName());o.put("type",l.getType());
                o.put("rgb",l.hasRgbControl());o.put("brightness",l.hasBrightnessControl());o.put("channel",monoChannel(l));
                try{o.put("state",String.format(Locale.ROOT,"#%08X",manager.getLightState(l).getColor()));}catch(Exception ignored){}
                arr.put(o);
            }
        }catch(Exception ignored){}
        return arr;
    }
    private static int parseState(String state){return (int)Long.parseLong(state.substring(1),16);}
    private boolean matches(JSONObject l,String target){return target.isEmpty()||target.equals(l.optString("name"));}
    private String fingerprint(JSONArray all,String target){
        StringBuilder fp=new StringBuilder();
        for(int i=0;i<all.length();i++){JSONObject l=all.optJSONObject(i);if(l==null||!matches(l,target)||(!l.optBoolean("rgb")&&l.optInt("channel",-1)<0)||!l.has("state"))continue;
            fp.append(l.optInt("id")).append(':').append(l.optString("state")).append(';');
        }return fp.toString();
    }
    /** Status reports driver readback separately from the persisted/requested color. */
    public JSONObject status(InputDevice d){
        JSONObject out=new JSONObject();
        if(d==null)return out;
        Config c=config(d);Slot slot=slots.get(d.getId());JSONArray all=lightInfo(d);
        try{
            out.put("id",d.getId());out.put("lights",all);out.put("restore",c.restore);out.put("saved",c.hasColor);
            out.put("targetName",c.target);out.put("effect",c.effect);out.put("activePackage",activePackage);out.put("detection",detection);out.put("ruleApp",slot==null||!slot.applied?"":slot.ruleApp);out.put("failed",slot!=null&&slot.failed);out.put("applied",slot!=null&&slot.applied);
            out.put("session",slot!=null&&slot.session!=null);
            out.put("fadePeriod",c.fadePeriod);out.put("fadeInterval",c.fadeInterval);out.put("fadeBlackout",c.fadeBlackout);out.put("fadePolicyVersion",2);out.put("readbackMismatch",slot!=null&&slot.readbackMismatch);out.put("fadeActive",slot!=null&&slot.fadeActive);
            if(slot!=null&&slot.fadeActive){out.put("fadePercent",slot.fadePercent);out.put("fadeActualInterval",slot.fadeFrameInterval);}
            if(c.hasColor)out.put("savedArgb",String.format(Locale.ROOT,"#%08X",c.argb));
            if(slot!=null&&slot.applied)out.put("sent",String.format(Locale.ROOT,"#%08X",slot.argb));
            String target=slot!=null?slot.target:c.target;
            int[] mono={0,0,0};boolean anyMono=false;
            Integer rgb=null;
            for(int i=0;i<all.length();i++){
                JSONObject l=all.optJSONObject(i);if(l==null||!matches(l,target)||!l.has("state"))continue;
                int color;try{color=parseState(l.getString("state"));}catch(Exception ex){continue;}
                if(l.optBoolean("rgb")&&rgb==null)rgb=color;
                int ch=l.optInt("channel",-1);
                if(ch>=0&&ch<3){int gray=Math.max(Color.red(color),Math.max(Color.green(color),Color.blue(color)));mono[ch]=gray;anyMono=true;}
            }
            // If a target name disappeared after a driver change, show actual available RGB state.
            if(rgb==null&&!anyMono&&!target.isEmpty()){
                for(int i=0;i<all.length();i++){JSONObject l=all.optJSONObject(i);if(l!=null&&l.optBoolean("rgb")&&l.has("state"))try{rgb=parseState(l.getString("state"));break;}catch(Exception ignored){}}
            }
            if(rgb!=null){
                int col=rgb;int alpha=255;
                out.put("actual",String.format(Locale.ROOT,"#%06X",alpha==0?0:col&0xffffff));
                out.put("actualBrightness",alpha);out.put("actualSource","driver");
            }else if(anyMono){
                out.put("actual",String.format(Locale.ROOT,"#%02X%02X%02X",mono[0],mono[1],mono[2]));out.put("actualBrightness",255);out.put("actualSource","driver");
            }else if(slot!=null&&slot.applied){
                int alpha=Color.alpha(slot.argb);out.put("actual",String.format(Locale.ROOT,"#%06X",alpha==0?0:slot.argb&0xffffff));out.put("actualBrightness",alpha);out.put("actualSource","command");
            }
        }catch(Exception ignored){}
        return out;
    }
    private String resolveTarget(InputDevice d,int id){
        if(id<0||Build.VERSION.SDK_INT<31)return "";
        try{for(Light l:d.getLightsManager().getLights())if(l.getId()==id&&controllable(l))return l.getName();}catch(Exception ignored){}
        return "";
    }
    private String usableTarget(List<Light> lights,String preferred){
        if(preferred.isEmpty())return "";
        for(Light l:lights)if(controllable(l)&&preferred.equals(l.getName()))return preferred;
        return "";
    }
    private LightsRequest request(List<Light> lights,String target,int argb){
        LightsRequest.Builder req=new LightsRequest.Builder();int count=0;
        int[] rgb={Color.red(argb),Color.green(argb),Color.blue(argb)};
        for(Light l:lights){
            if(!target.isEmpty()&&!target.equals(l.getName()))continue;
            if(l.hasRgbControl()){req.addLight(l,new LightState.Builder().setColor(LedFrames.physicalRgb(argb)).build());count++;}
            else{int ch=monoChannel(l);if(ch>=0){int level=(int)Math.round(rgb[ch]*Color.alpha(argb)/255.0);req.addLight(l,new LightState.Builder().setColor(Color.rgb(level,level,level)).build());count++;}}
        }
        return count==0?null:req.build();
    }
    private int pack(String hex,int brightness){
        int rgb=Color.parseColor(hex);int alpha=Math.max(0,Math.min(255,brightness));if((rgb&0xffffff)==0)alpha=0;
        return Color.argb(alpha,Color.red(rgb),Color.green(rgb),Color.blue(rgb));
    }
    public void command(int id,String hex,int brightness,int target,boolean clearFirst,boolean restore,boolean manualSelection){
        DiagnosticLog.get(context).add("RGB request",(hex!=null&&hex.matches("#[0-9a-fA-F]{6}")?hex:"invalid")+" brightness="+brightness+" "+DiagnosticLog.pad(InputDevice.getDevice(id)));
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d)){notifyResult(false,"Conecte um controle primeiro.");return;}
        if(rgbCount(d)==0){notifyResult(false,"O Android não expõe luz RGB para este controle.");return;}
        try{
            Config c=config(d);c.hasColor=true;c.argb=pack(hex,brightness);c.target=resolveTarget(d,target);c.restore=restore;
            if(manualSelection&&java.util.Arrays.asList("christmas","rainbow","ocean","sunset","police","candle").contains(c.effect))c.effect="steady";
            persist(d,c);
            cancelPending(id);apply(d,c,false,true,false);
        }catch(Exception ex){notifyResult(false,"Cor inválida: "+ex.getClass().getSimpleName());}
    }
    // Migrate a saved WebView profile once. Existing native records remain authoritative.
    public void migrate(int id,String hex,int brightness,int target,boolean restore,boolean hasLegacy){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d)||rgbCount(d)==0)return;
        Config c=config(d);
        if(!c.hasColor&&hasLegacy){try{c.hasColor=true;c.argb=pack(hex,brightness);c.target=resolveTarget(d,target);c.restore=restore;persist(d,c);}catch(Exception ignored){}}
        if(c.hasColor&&c.restore&&slots.get(id)==null)schedule(id,250,false);
        publish(d);
    }
    public void setRestore(int id,boolean restore){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d))return;
        Config c=config(d);c.restore=restore;persist(d,c);if(restore&&c.hasColor)schedule(id,80,true);else{cancelPending(id);stopFade(slots.get(id));}publish(d);
    }
    public void release(int id){
        InputDevice d=InputDevice.getDevice(id);if(d==null)return;Config c=config(d);c.restore=false;persist(d,c);cancelPending(id);close(id);publish(d);notifyResult(true,"Controle da luz liberado; restauração automática desligada.");
    }
    public void reset(int id){
        InputDevice d=InputDevice.getDevice(id);if(d==null)return;prefs.edit().remove(prefKey(d)).apply();cancelPending(id);close(id);publish(d);
    }
    public void read(int id){InputDevice d=InputDevice.getDevice(id);if(d!=null)publish(d);}
    private void schedule(int id,long delay,boolean force){
        if(!attached||pending.containsKey(id))return;
        Runnable r=()->{pending.remove(id);InputDevice d=InputDevice.getDevice(id);if(isPad(d))checkOne(d,force);};pending.put(id,r);handler.postDelayed(r,delay);
    }
    private void checkConnected(boolean force){
        if(Build.VERSION.SDK_INT<31)return;
        for(Integer id:new ArrayList<>(slots.keySet())){InputDevice d=InputDevice.getDevice(id);if(!isPad(d))close(id);}
        for(int id:InputDevice.getDeviceIds()){InputDevice d=InputDevice.getDevice(id);if(isPad(d)&&rgbCount(d)>0){
            if(force)schedule(id,350,true);else if(!pending.containsKey(id))checkOne(d,false);
        }}
    }
    private void checkOne(InputDevice d,boolean force){
        if(Build.VERSION.SDK_INT<31||rgbCount(d)==0)return;
        Config c=effective(d);Slot slot=slots.get(d.getId());
        if(slot!=null&&!descriptor(d).equals(slot.descriptor)){close(d.getId());slot=null;}
        if(!c.hasColor||!c.restore){stopFade(slot);publishIfChanged(d,slot);return;}
        boolean fade=isFade(c);
        if(fade&&slot!=null&&slot.applied&&slot.ruleApp.isEmpty()&&slot.target.equals(usableTarget(slot.lights==null?java.util.Collections.emptyList():slot.lights,c.target))){
            startFade(d,slot,c);
        }else{
            stopFade(slot);
            long elapsed=slot==null?Long.MAX_VALUE:SystemClock.elapsedRealtime()-slot.lastWrite;
            if(slot==null||(slot.applied&&(slot.argb!=c.argb||!slot.ruleApp.equals(c.ruleApp)||!slot.target.equals(usableTarget(slot.lights==null?java.util.Collections.emptyList():slot.lights,c.target)))&&elapsed>=MIN_WRITE_MS)){
                apply(d,c,false,false,false);return;
            }
        }
        long statusInterval=fade?500:1000;
        if(slot==null||SystemClock.elapsedRealtime()-slot.lastStatus>=statusInterval){
            if(slot!=null){slot.lastStatus=SystemClock.elapsedRealtime();
                if(!fade&&slot.applied&&("steady".equals(c.effect)||!c.ruleApp.isEmpty()))verifyReadback(d,slot);
                else{slot.readbackMismatch=false;slot.mismatchCount=0;}
            }
            publishIfChanged(d,slot);
        }
    }
    private void verifyReadback(InputDevice d,Slot slot){
        if(SystemClock.elapsedRealtime()-slot.lastWrite<650||slot.lights==null||slot.session==null)return;
        try{
            JSONObject state=status(d);
            if(!"driver".equals(state.optString("actualSource")))return;
            String raw=state.optString("actual","");
            if(!raw.matches("#[0-9a-fA-F]{6}"))return;
            boolean mismatch=LedFrames.differentRgb(LedFrames.physicalRgb(slot.argb),Color.parseColor(raw),24);
            if(!mismatch){slot.readbackMismatch=false;slot.mismatchCount=0;return;}
            if(++slot.mismatchCount<2)return;
            slot.readbackMismatch=true;
            if(!slot.reasserted){
                slot.reasserted=true;
                LightsRequest req=request(slot.lights,slot.target,slot.argb);
                if(req!=null){slot.session.requestLights(req);slot.lastWrite=SystemClock.elapsedRealtime();}
            }
        }catch(Exception ignored){}
    }
    private void apply(InputDevice d,Config c,boolean ignoredClear,boolean user,boolean ignoredReopen){
        if(Build.VERSION.SDK_INT<31)return;
        int id=d.getId();Slot slot=slots.get(id);
        if(slot!=null&&!descriptor(d).equals(slot.descriptor)){close(id);slot=null;}
        stopFade(slot);
        if(slot!=null&&SystemClock.elapsedRealtime()-slot.lastWrite<MIN_WRITE_MS){
            cancelPending(id);
            Runnable r=()->{pending.remove(id);InputDevice live=InputDevice.getDevice(id);
                if(isPad(live)&&descriptor(live).equals(descriptor(d))){
                    Config latest=effective(live);if(latest.hasColor)apply(live,latest,false,user,false);
                }};
            pending.put(id,r);handler.postDelayed(r,MIN_WRITE_MS);return;
        }
        if(slot==null){slot=new Slot();slot.descriptor=descriptor(d);slots.put(id,slot);}
        slot.lastWrite=SystemClock.elapsedRealtime();
        try{
            LightsManager manager=d.getLightsManager();List<Light> lights=manager.getLights();String target=usableTarget(lights,c.target);
            LightsRequest req=request(lights,target,c.argb);if(req==null)throw new IllegalStateException("RGB unavailable");
            if(slot.session==null)slot.session=manager.openSession();
            // All channels are updated in one request; never close the session or clear the bar
            // when changing colors. Do not fight the kernel on driver readback disagreement.
            if(user||slot.argb!=c.argb||!slot.ruleApp.equals(c.ruleApp)||!slot.target.equals(target)){
                slot.reasserted=false;slot.readbackMismatch=false;slot.mismatchCount=0;
            }
            slot.session.requestLights(req);slot.lights=lights;slot.argb=c.argb;slot.target=target;slot.ruleApp=c.ruleApp;slot.applied=true;slot.failed=false;
            if(user)notifyResult(true,Color.alpha(c.argb)==0?"Comando para apagar enviado.":"Cor solicitada e salva para reconexão.");
            if(isFade(c))startFade(d,slot,c);
            publish(d);
        }catch(Exception ex){
            stopFade(slot);slot.applied=false;slot.failed=true;
            if(!user)DiagnosticLog.get(context).add("RGB driver",ex.getClass().getSimpleName());
            if(user)notifyResult(false,"O driver recusou a luz: "+ex.getClass().getSimpleName());
            publish(d);
        }
    }
    public void retry(int id){
        InputDevice d=InputDevice.getDevice(id);if(!isPad(d))return;Config c=effective(d);
        if(c.hasColor){Slot slot=slots.get(id);if(slot!=null&&(slot.failed||slot.readbackMismatch))close(id);apply(d,c,false,true,false);}
    }
    public String language(){return prefs.getString("language","auto");}
    public void language(String value){prefs.edit().putString("language",value).apply();}
    public int preferredId(){return prefs.getInt("preferredId",-1);}
    public void prefer(int id){prefs.edit().putInt("preferredId",id).apply();}
    public InputDevice notificationDevice(){
        InputDevice best=null;
        for(int id:InputDevice.getDeviceIds()){
            InputDevice d=InputDevice.getDevice(id);if(!isPad(d))continue;
            if(id==preferredId())return d;
            if(best==null||score(d)>score(best))best=d;
        }return best;
    }
    static int score(InputDevice d){
        String n=d.getName().toLowerCase(Locale.ROOT);
        return (rgbCount(d)>0?120:0)+(n.contains("touchpad")||n.contains("motion sensor")?-30:0)+(d.supportsSource(InputDevice.SOURCE_GAMEPAD)?20:0)+d.getMotionRanges().size();
    }
    @Override public void onInputDeviceAdded(int id){InputDevice d=InputDevice.getDevice(id);if(isPad(d))DiagnosticLog.get(context).connected(d);if(foreground||service)schedule(id,500,false);}
    @Override public void onInputDeviceRemoved(int id){DiagnosticLog.get(context).disconnected(id);
        Slot slot=slots.get(id);
        // A removal at real blackout might be intentional or firmware instability.
        // Choose a conservative next connection without attempting to reconnect on our own.
        if(slot!=null&&slot.fadeActive&&slot.fadeBlackout&&slot.fadePercent<=5){
            try{
                String key="color."+slot.descriptor;String raw=prefs.getString(key,null);
                if(raw!=null){JSONObject o=new JSONObject(raw);o.put("fadeBlackout",false);o.put("fadePolicyVersion",2);o.put("fadeInterval",80);prefs.edit().putString(key,o.toString()).apply();}
                notifyResult(false,"Controle desconectado próximo de 0%. Na próxima conexão, o modo antiflash compatível será usado.");
            }catch(Exception ignored){}
        }
        cancelPending(id);close(id);
    }
    @Override public void onInputDeviceChanged(int id){if(foreground||service)schedule(id,400,false);}
}
