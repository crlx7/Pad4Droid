package br.com.padstudio;
import android.app.*;
import android.app.usage.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import org.json.*;
import java.util.*;

final class Rules {
 static boolean allowed(Context c){
  try{return c.getSystemService(AppOpsManager.class).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),c.getPackageName())==AppOpsManager.MODE_ALLOWED;}catch(Exception ex){return false;}
 }
 static String apps(Context c){
  JSONObject list=new JSONObject();
  PackageManager pm=c.getPackageManager();
  for(ResolveInfo r:pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)){
   String pkg=r.activityInfo.packageName;
   if(!pkg.equals(c.getPackageName()))try{list.put(pkg,r.loadLabel(pm).toString());}catch(Exception ignored){}
  }
  return list.toString();
 }
 static String label(Context c,String pkg){
  if(pkg==null||pkg.isEmpty())return "";
  try{return c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg,0)).toString();}catch(Exception ex){return pkg;}
 }
 static String icon(Context c,String pkg){
  try{
   android.graphics.drawable.Drawable d=c.getPackageManager().getApplicationIcon(pkg);
   android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(64,64,android.graphics.Bitmap.Config.ARGB_8888);
   android.graphics.Canvas canvas=new android.graphics.Canvas(b);d.setBounds(0,0,64,64);d.draw(canvas);
   java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);b.recycle();
   return "data:image/png;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);
  }catch(Exception ex){return "";}
 }
 static boolean windowAvailable(Context c){
  try{c.getPackageManager().getServiceInfo(new ComponentName(c,AppWindowService.class),0);return true;}catch(Exception ex){return false;}
 }
 static String info(Context c,int id){
  JSONObject o=new JSONObject();
  try{
   InputDevice d=InputDevice.getDevice(id);
   o.put("access",allowed(c));o.put("windowAccess",AppWindowService.connected);o.put("windowAvailable",windowAvailable(c));
   o.put("batteryExempt",c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()));
   o.put("notifications",c.getSystemService(NotificationManager.class).areNotificationsEnabled());
   try{BatteryMonitor.get(c).fill(o,d);}catch(Exception ignored){}
   Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
   if(i!=null&&i.hasExtra("temperature"))o.put("phoneTemp",i.getIntExtra("temperature",0)/10.0);
  }catch(Exception ignored){}
  return o.toString();
 }
}
