package br.com.padstudio;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.content.Intent;

/** Opt-in event-only detector; does not request window content or perform actions. */
public final class AppWindowService extends AccessibilityService {
    static volatile boolean connected=false;
    private static AppWindowService active;
    static void stopForExit(){if(active!=null)active.disableSelf();}
    @Override protected void onServiceConnected(){active=this;connected=true;}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){
        if(e==null||e.getEventType()!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED||e.getPackageName()==null)return;
        String pkg=e.getPackageName().toString();
        if(pkg.equals("com.android.systemui")||pkg.equals("android")||pkg.contains("inputmethod"))return;
        // Ignore non-application windows such as keyboards, system permission panels and overlays.
        try{
            android.content.pm.PackageManager pm=getPackageManager();
            if(!pkg.equals(getPackageName())&&pm.getLaunchIntentForPackage(pkg)==null)return;
        }catch(Exception ignored){return;}
        LightEngine engine=LightEngine.get(this);
        if(engine.backgroundRequested())engine.windowPackage(pkg);
    }
    @Override public void onInterrupt(){}
    @Override public boolean onUnbind(Intent intent){active=null;connected=false;LightEngine.get(this).clearWindowPackage();return super.onUnbind(intent);}
    @Override public void onDestroy(){active=null;connected=false;LightEngine.get(this).clearWindowPackage();super.onDestroy();}
}