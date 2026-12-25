package br.com.padstudio;

import android.Manifest;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.BatteryState;
import android.os.*;
import android.view.InputDevice;
import org.json.JSONObject;
import java.util.*;

/** Only actual driver values or the standard Bluetooth Battery Service. Never estimates charge. */
final class BatteryMonitor {
    // Protected AOSP system broadcast, optional on some Android builds. No hidden API calls.
    private static final String LEVEL="android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
    private static final String EXTRA="android.bluetooth.device.extra.BATTERY_LEVEL";
    private static final UUID BAS=UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID BATT=UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private static BatteryMonitor instance;
    static synchronized BatteryMonitor get(Context c){
        if(instance==null)instance=new BatteryMonitor(c.getApplicationContext());
        instance.register();
        return instance;
    }
    private final Context context;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Map<String,Sample> readings=new HashMap<>();
    private final Map<String,String> attempts=new HashMap<>();
    private boolean registered;
    private Query query;
    private static final class Sample{
        final int value;final String source;final long time;final int id;
        Sample(int v,String s,int i){value=v;source=s;id=i;time=SystemClock.elapsedRealtime();}
    }
    private BatteryMonitor(Context c){context=c;}
    private boolean permitted(){return Build.VERSION.SDK_INT<31||context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED;}
    private synchronized void register(){
        if(registered||!permitted())return;
        IntentFilter f=new IntentFilter(LEVEL);f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        try{
            if(Build.VERSION.SDK_INT>=33)context.registerReceiver(receiver,f,Context.RECEIVER_EXPORTED);
            else context.registerReceiver(receiver,f);
            registered=true;
        }catch(Exception ignored){}
    }
    private final BroadcastReceiver receiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){
            try{
                BluetoothDevice b=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if(b==null)return;
                String address=b.getAddress(),action=i.getAction();
                synchronized(BatteryMonitor.this){
                    if(LEVEL.equals(action)){
                        int n=i.getIntExtra(EXTRA,-1);
                        if(BatteryValues.valid(n))readings.put(address,new Sample(n,"bluetooth",-1));
                        else readings.remove(address);
                    }else{
                        readings.remove(address);attempts.remove(address);
                    }
                }
            }catch(Exception ignored){}
        }
    };
    private static boolean same(InputDevice a,InputDevice b){
        return b!=null&&!b.isVirtual()&&a.getVendorId()>0&&a.getProductId()>0&&
            a.getVendorId()==b.getVendorId()&&a.getProductId()==b.getProductId()&&BatteryValues.sameName(a.getName(),b.getName());
    }
    private static boolean primary(InputDevice d){
        return d!=null&&!d.isVirtual()&&(d.supportsSource(InputDevice.SOURCE_GAMEPAD)||d.supportsSource(InputDevice.SOURCE_JOYSTICK))
            &&!d.getName().trim().toLowerCase(Locale.ROOT).matches(".*[ :\\-]+(?:touchpad|touch pad|motion sensors?|motion|accelerometer|gyroscope)$");
    }
    private static boolean ambiguous(InputDevice d){
        int n=0;
        for(int id:InputDevice.getDeviceIds()){
            InputDevice p=InputDevice.getDevice(id);
            if(primary(p)&&BatteryValues.sameName(d.getName(),p.getName())&&++n>1)return true;
        }
        return false;
    }
    private static int[] input(InputDevice d){
        if(Build.VERSION.SDK_INT>=31)try{
            BatteryState s=d.getBatteryState();
            int p=BatteryValues.percent(s.getCapacity());
            if(s.isPresent()&&BatteryValues.valid(p))return new int[]{p,s.getStatus()};
        }catch(Exception ignored){}
        return null;
    }
    private static void put(JSONObject o,int value,int status,String source)throws Exception{
        o.put("battery",value);o.put("batterySource",source);o.put("batteryStatus",status);
    }
    private BluetoothDevice bonded(InputDevice d){
        if(!permitted()||ambiguous(d))return null;
        try{
            BluetoothManager manager=context.getSystemService(BluetoothManager.class);
            BluetoothAdapter a=manager==null?null:manager.getAdapter();
            if(a==null||!a.isEnabled())return null;
            BluetoothDevice match=null;
            for(BluetoothDevice b:a.getBondedDevices()){
                if(!BatteryValues.sameName(d.getName(),b.getName()))continue;
                if(match!=null)return null;match=b;
            }
            return match;
        }catch(Exception ex){return null;}
    }
    private boolean usb(InputDevice d){
        try{
            for(android.hardware.usb.UsbDevice u:context.getSystemService(android.hardware.usb.UsbManager.class).getDeviceList().values())
                if(d.getVendorId()>0&&d.getVendorId()==u.getVendorId()&&d.getProductId()==u.getProductId())return true;
        }catch(Exception ignored){}
        return false;
    }
    private static boolean le(BluetoothDevice b){
        try{return b!=null&&(b.getType()==BluetoothDevice.DEVICE_TYPE_LE||b.getType()==BluetoothDevice.DEVICE_TYPE_DUAL);}catch(Exception ex){return false;}
    }
    void fill(JSONObject o,InputDevice d)throws Exception{
        if(d==null){o.put("batteryReason","disconnected");return;}
        // Android's own driver is authoritative; zero is a legitimate reading.
        int[] direct=input(d);
        if(direct!=null)put(o,direct[0],direct[1],"android");
        boolean collision=ambiguous(d);
        if(direct==null&&!collision){
            int[] found=null;boolean conflict=false;
            for(int id:InputDevice.getDeviceIds()){
                if(id==d.getId())continue;
                InputDevice p=InputDevice.getDevice(id);
                if(!same(d,p))continue;
                int[] v=input(p);if(v==null)continue;
                if(found!=null&&found[0]!=v[0]){conflict=true;break;}found=v;
            }
            if(found!=null&&!conflict)put(o,found[0],found[1],"related");
        }
        boolean wired=usb(d);
        if(wired)o.put("usb",true);
        BluetoothDevice b=wired?null:bonded(d);
        if(b!=null){
            o.put("bt",true);
            o.put("batteryBle",le(b));
            String address=b.getAddress();
            synchronized(this){
                Sample s=readings.get(address);
                if(s!=null&&(SystemClock.elapsedRealtime()-s.time>(s.id<0?30*60_000L:5*60_000L)||s.id>=0&&s.id!=d.getId())){readings.remove(address);s=null;}
                if(!o.has("battery")&&s!=null){
                    put(o,s.value,1,s.source);o.put("batteryAge",Math.max(0,(SystemClock.elapsedRealtime()-s.time)/1000L));
                }
                if(query!=null&&query.address.equals(address))o.put("batteryQuery","reading");
                else if(attempts.containsKey(address))o.put("batteryQuery",attempts.get(address));
            }
        }
        if(!o.has("battery"))
            o.put("batteryReason",collision?"ambiguous":!wired&&!permitted()?"permission":"unavailable");
    }
    void suspend(){
        main.removeCallbacksAndMessages(null);
        cancelQuery();
        synchronized(this){
            if(registered){try{context.unregisterReceiver(receiver);}catch(Exception ignored){}registered=false;}
            readings.clear();attempts.clear();
        }
    }
    void cancelQuery(){
        synchronized(this){
            Query q=query;query=null;
            if(q!=null){main.removeCallbacks(q.timeout);if(q.gatt!=null){try{q.gatt.disconnect();}catch(Exception ignored){}try{q.gatt.close();}catch(Exception ignored){}}}
        }
    }
    // Explicitly requested only; no pairing/scanning and no writes or HID connections.
    void query(int id){
        main.post(()->{
            InputDevice d=InputDevice.getDevice(id);
            if(d==null||usb(d))return;
            BluetoothDevice b=bonded(d);
            if(!le(b))return;
            synchronized(this){
                if(query!=null)return;
                Query q=new Query(b.getAddress(),id);query=q;attempts.remove(q.address);
                try{
                    q.gatt=b.connectGatt(context,false,q,BluetoothDevice.TRANSPORT_LE);
                    if(q.gatt==null){q.finish("failed",-1);return;}
                    main.postDelayed(q.timeout,9000);
                }catch(Exception e){q.finish("failed",-1);}
            }
        });
    }
    private final class Query extends BluetoothGattCallback{
        final String address;final int id;BluetoothGatt gatt;
        final Runnable timeout=()->finish("failed",-1);
        Query(String a,int i){address=a;id=i;}
        void finish(String result,int value){
            main.post(()->{
                synchronized(BatteryMonitor.this){
                    if(query!=this)return;
                    query=null;main.removeCallbacks(timeout);
                    if(BatteryValues.valid(value)&&InputDevice.getDevice(id)!=null)
                        readings.put(address,new Sample(value,"ble",id));
                    attempts.put(address,result);DiagnosticLog.get(context).add("BLE battery",result+(BatteryValues.valid(value)?" "+value+"%":""));
                    if(gatt!=null){try{gatt.disconnect();}catch(Exception ignored){}try{gatt.close();}catch(Exception ignored){}}
                }
            });
        }
        @Override public void onConnectionStateChange(BluetoothGatt g,int status,int state){
            if(status==BluetoothGatt.GATT_SUCCESS&&state==BluetoothProfile.STATE_CONNECTED){
                try{if(!g.discoverServices())finish("failed",-1);}catch(Exception ex){finish("failed",-1);}
            }else if(status!=BluetoothGatt.GATT_SUCCESS||state==BluetoothProfile.STATE_DISCONNECTED)finish("failed",-1);
        }
        @Override public void onServicesDiscovered(BluetoothGatt g,int status){
            try{
                BluetoothGattService service=status==BluetoothGatt.GATT_SUCCESS?g.getService(BAS):null;
                BluetoothGattCharacteristic ch=service==null?null:service.getCharacteristic(BATT);
                if(ch==null){finish("unsupported",-1);return;}
                if((ch.getProperties()&BluetoothGattCharacteristic.PROPERTY_READ)==0||!g.readCharacteristic(ch))finish("failed",-1);
            }catch(Exception ex){finish("failed",-1);}
        }
        private void read(BluetoothGattCharacteristic ch,byte[] v,int status){
            int n=(status==BluetoothGatt.GATT_SUCCESS&&BATT.equals(ch.getUuid())&&v!=null&&v.length==1)?v[0]&255:-1;
            finish(BatteryValues.valid(n)?"success":"failed",n);
        }
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic ch,int status){read(ch,ch.getValue(),status);}
        @Override public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] value,int status){read(ch,value,status);}
    }
}
