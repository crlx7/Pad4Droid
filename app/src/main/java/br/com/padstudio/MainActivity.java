package br.com.padstudio;

import android.app.Activity;
import android.os.Bundle;
import android.os.Build;
import android.os.Vibrator;
import android.os.VibrationEffect;
import android.content.Intent;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.Manifest;
import android.os.Handler;
import android.os.Looper;
import android.media.AudioManager;
import android.media.AudioDeviceInfo;
import android.media.AudioDeviceCallback;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaRouter2;
import android.graphics.Color;
import android.hardware.input.InputManager;
import android.provider.Settings;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebResourceResponse;
import android.webkit.WebChromeClient;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayInputStream;

public class MainActivity extends Activity implements InputManager.InputDeviceListener,LightEngine.Observer {
    private WebView web;
    private InputManager input;
    private volatile int selectedId = -1;
    private LightEngine lights;
    private final TouchpadProbe touchProbe=new TouchpadProbe();
    private boolean touchEnabled=true,touchTesting=false;
    private int touchNode=-1;
    private static final int BACKGROUND_PERMISSIONS=104;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private AudioManager audio;
    private AudioTrack tone;
    private final AudioDeviceCallback audioCallback = new AudioDeviceCallback() {
        @Override public void onAudioDevicesAdded(AudioDeviceInfo[] devices) { emit("audio",audioSnapshot()); }
        @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] devices) { emit("audio",audioSnapshot()); }
    };
    private Vibrator activeVibrator;
    private boolean pageReady = false;
    private boolean exiting = false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        BatteryMonitor.get(this);
        DiagnosticLog.get(this).add("app","Opened");
        getWindow().setStatusBarColor(Color.rgb(13,18,28));
        getWindow().setNavigationBarColor(Color.rgb(13,18,28));
        input = (InputManager)getSystemService(INPUT_SERVICE);
        audio = (AudioManager)getSystemService(AUDIO_SERVICE);
        lights=LightEngine.get(this);
        lights.addObserver(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(13,18,28));
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setBlockNetworkLoads(true);
        settings.setDefaultTextEncodingName("UTF-8");
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(),"PadNative");
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                String destination=req.getUrl().toString();
                if ("padstudio://bluetooth".equals(destination)) {openBluetoothSettings();return true;}
                if (isAllowedExternalLink(destination)) {openExternalLink(destination);return true;}
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                if ("padstudio://bluetooth".equals(url)) {openBluetoothSettings();return true;}
                if (isAllowedExternalLink(url)) {openExternalLink(url);return true;}
                return true;
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                String url = req.getUrl().toString();
                if (url.startsWith("file:///android_asset/")||url.startsWith("data:image/png;base64,")) return null;
                return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));
            }
            @Override public void onPageFinished(WebView view,String url) {
                pageReady=true;
                emit("devices",snapshot());
                emit("audio",audioSnapshot());
                emit("background",lights.backgroundState());
                emitTouchpad();
            }
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private static boolean isAllowedExternalLink(String url) {
        try {
            android.net.Uri u=android.net.Uri.parse(url);
            if (!"https".equalsIgnoreCase(u.getScheme())) return false;
            String host=u.getHost();
            if (host==null) return false;
            host=host.toLowerCase(java.util.Locale.ROOT);
            return host.equals("github.com")||host.equals("discord.gg")||host.equals("developer.android.com")||("www.paypal.com".equals(host)&&"/".equals(u.getPath()));
        } catch(Exception e) {return false;}
    }
    private void openExternalLink(String url) {
        try {startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(Exception ignored) {}
    }
    @Override protected void onResume() {
        super.onResume();
        if(exiting)return;
        if (input!=null) input.registerInputDeviceListener(this,null);
        if(audio!=null) audio.registerAudioDeviceCallback(audioCallback,mainHandler);
        lights.setForeground(true);
        if(lights.backgroundRequested()&&!lights.backgroundState().optBoolean("running"))startBackground(false);
        if (pageReady) { emit("devices",snapshot());emit("audio",audioSnapshot());emit("background",lights.backgroundState());emitTouchpad(); }
    }
    @Override protected void onPause() {
        if (input!=null) input.unregisterInputDeviceListener(this);
        if(!exiting)lights.setForeground(false);touchProbe.reset();
        if(audio!=null) audio.unregisterAudioDeviceCallback(audioCallback);
        stopAudio();
        cancelVibration();
        emit("clear",new JSONObject());
        super.onPause();
    }
    @Override protected void onDestroy() {
        if(lights!=null)lights.removeObserver(this);
        stopAudio();
        cancelVibration();
        if(web!=null) { pageReady=false; web.removeJavascriptInterface("PadNative"); web.destroy(); }
        super.onDestroy();
    }
    private boolean isPad(InputDevice d) {
        return d!=null && !d.isVirtual() && (d.supportsSource(InputDevice.SOURCE_GAMEPAD) || d.supportsSource(InputDevice.SOURCE_JOYSTICK));
    }
    private JSONObject snapshot() {
        JSONObject result=new JSONObject(); JSONArray arr=new JSONArray();
        try {
            java.util.ArrayList<InputDevice> ordered=new java.util.ArrayList<>();
            for(int id:InputDevice.getDeviceIds()){InputDevice d=InputDevice.getDevice(id);if(isPad(d))ordered.add(d);}
            ordered.sort((a,b)->Integer.compare(LightEngine.score(b),LightEngine.score(a)));
            for (InputDevice d:ordered) {
                int id=d.getId();
                if(!isPad(d)) continue;
                JSONObject p=new JSONObject();
                p.put("id",id); p.put("name",d.getName()); p.put("descriptor",d.getDescriptor());
                p.put("vendor",d.getVendorId()); p.put("product",d.getProductId());
                p.put("vibration",hasVibration(d));
                p.put("rgb",LightEngine.rgbCount(d));p.put("lights",LightEngine.lightInfo(d));p.put("lightStatus",lights.status(d));p.put("touchpad",TouchpadProbe.scan(d));p.put("android",Build.VERSION.SDK_INT);
                JSONArray axes=new JSONArray();
                java.util.HashSet<Integer> seen=new java.util.HashSet<Integer>();
                for (InputDevice.MotionRange m:d.getMotionRanges()) {
                    if ((m.getSource() & InputDevice.SOURCE_JOYSTICK)!=InputDevice.SOURCE_JOYSTICK || !seen.add(m.getAxis())) continue;
                    JSONObject a=new JSONObject();
                    a.put("axis",m.getAxis()); a.put("name",MotionEvent.axisToString(m.getAxis()).replace("AXIS_",""));
                    a.put("min",m.getMin()); a.put("max",m.getMax()); a.put("flat",m.getFlat());
                    axes.put(a);
                }
                p.put("axes",axes); arr.put(p);
            }
            result.put("devices",arr); result.put("sdk",Build.VERSION.SDK_INT);
        } catch(Exception ignored) {}
        return result;
    }
    private void batterySettings(){
        android.os.PowerManager pm=getSystemService(android.os.PowerManager.class);
        if(pm!=null&&pm.isIgnoringBatteryOptimizations(getPackageName())){
            launchSetting(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));return;
        }
        try{if(checkSelfPermission("android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS")!=PackageManager.PERMISSION_GRANTED){launchSetting(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));return;}startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.net.Uri.parse("package:"+getPackageName())));}
        catch(Exception ex){launchSetting(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
    }
    private void firstSetup(){
        android.content.SharedPreferences p=getSharedPreferences("setup",MODE_PRIVATE);
        if(p.getBoolean("background_v6",false))return;
        p.edit().putBoolean("background_v6",true).apply();
        startBackground(true);
    }
    private void batteryPrompt(){
        android.content.SharedPreferences p=getSharedPreferences("setup",MODE_PRIVATE);
        if(p.getBoolean("battery_v6",false))return;
        p.edit().putBoolean("battery_v6",true).apply();
        android.os.PowerManager pm=getSystemService(android.os.PowerManager.class);
        if(pm!=null&&!pm.isIgnoringBatteryOptimizations(getPackageName()))batterySettings();
    }
    private boolean hasVibration(InputDevice d) {
        try { return d.getVibrator().hasVibrator(); } catch(Exception ex) { return false; }
    }
    @Override public void onLightState(JSONObject state){emit("lightState",state);}
    @Override public void onLightResult(boolean ok,String message){result("light",ok,message);}
    @Override public void onBackgroundState(JSONObject state){emit("background",state);}
    private void emitTouchpad(){emit("touchDevices",TouchpadProbe.scan(InputDevice.getDevice(selectedId)));}
    private void startBackground(boolean askPermissions){
        if(exiting)return;
        if(Build.VERSION.SDK_INT>=31 && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){
            if(!askPermissions){lights.setBackgroundRequested(false);return;}
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)
                requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT,Manifest.permission.POST_NOTIFICATIONS},BACKGROUND_PERMISSIONS);
            else requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},BACKGROUND_PERMISSIONS);
            return;
        }
        if(askPermissions&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},BACKGROUND_PERMISSIONS);return;
        }
        try{
            lights.setBackgroundRequested(true);
            startForegroundService(new Intent(this,LightService.class).setAction(LightService.ACTION_START));
            if(askPermissions)batteryPrompt();
        }catch(Exception e){lights.setBackgroundRequested(false);result("background",false,"O Android bloqueou o serviço: "+e.getClass().getSimpleName());}
    }
    private void stopAndExit(){
        if(exiting)return;
        exiting=true;
        DiagnosticLog.get(this).add("app","Stop and exit");
        // Persist the stop request and shut down all app-owned light sessions and callbacks.
        lights.shutdownForExit(this);
        stopService(new Intent(this,LightService.class));
        stopAudio();
        cancelVibration();
        BatteryMonitor.get(this).suspend();
        AppWindowService.stopForExit();
        mainHandler.removeCallbacksAndMessages(null);
        pageReady=false;
        finishAndRemoveTask();
    }
    private static final int SAVE_LOG=108;
    private String pendingLog;
    private void saveDiagnosticLog(){
        pendingLog=DiagnosticLog.get(this).report();
        try{
            Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE,"Pad4Droid-log-"+new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",java.util.Locale.ROOT).format(new java.util.Date())+".txt");
            startActivityForResult(i,SAVE_LOG);
        }catch(Exception e){pendingLog=null;result("diagnostic",false,"Não foi possível abrir o seletor de arquivos.");}
    }
    @Override protected void onActivityResult(int request,int code,Intent data){
        super.onActivityResult(request,code,data);
        if(request!=SAVE_LOG)return;
        String report=pendingLog==null?DiagnosticLog.get(this).report():pendingLog;pendingLog=null;
        if(code!=RESULT_OK||data==null||data.getData()==null)return;
        try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
            if(out==null)throw new java.io.IOException();
            out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            result("diagnostic",true,"Log salvo.");
        }catch(Exception ex){result("diagnostic",false,"Não foi possível salvar o log.");}
    }
    private void shareDiagnosticLog(){
        try{
            java.io.File dir=new java.io.File(getCacheDir(),"diagnostic_exports");dir.mkdirs();
            java.io.File[] old=dir.listFiles();if(old!=null)for(java.io.File f:old)if(System.currentTimeMillis()-f.lastModified()>86400000L)f.delete();
            String name="Pad4Droid-log-"+java.util.UUID.randomUUID()+".txt";
            java.io.File file=new java.io.File(dir,name);
            try(java.io.FileOutputStream out=new java.io.FileOutputStream(file)){out.write(DiagnosticLog.get(this).report().getBytes(java.nio.charset.StandardCharsets.UTF_8));}
            android.net.Uri uri=android.net.Uri.parse("content://"+getPackageName()+".diagnostics/"+name);
            Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            i.setClipData(android.content.ClipData.newRawUri("Pad4Droid log",uri));
            startActivity(Intent.createChooser(i,"Pad4Droid"));
        }catch(Exception e){result("diagnostic",false,"Não foi possível compartilhar o log.");}
    }
    private void stopBackground(){
        lights.setBackgroundRequested(false);
        stopService(new Intent(this,LightService.class));
        result("background",true,"Monitor em segundo plano desativado.");
    }
    @Override public void onRequestPermissionsResult(int req,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(req,permissions,grants);
        if(req==BACKGROUND_PERMISSIONS){
            if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED){
                lights.setBackgroundRequested(false);result("background",false,"Permita dispositivos próximos para manter o monitor de controle ativo.");return;
            }
            startBackground(false);batteryPrompt();
        }
    }
    private boolean handleTouchpad(MotionEvent event){
        JSONObject o=touchProbe.motion(InputDevice.getDevice(selectedId),event,touchNode);
        if(o==null)return false;
        emit("touch",o);
        return !touchEnabled||touchTesting;
    }
    private void emit(String type,JSONObject payload) {
        if(pageReady && web!=null) web.evaluateJavascript("window.nativeEvent && window.nativeEvent("+JSONObject.quote(type)+","+payload.toString()+")",null);
    }
    @Override public void onInputDeviceAdded(int id) { emit("devices",snapshot());emitTouchpad(); }
    @Override public void onInputDeviceRemoved(int id) {
        if(selectedId==id){selectedId=-1;cancelVibration();touchProbe.reset();}
        if(touchNode==id)touchNode=-1;
        emit("devices",snapshot());emitTouchpad();
    }
    @Override public void onInputDeviceChanged(int id) { emit("devices",snapshot());emitTouchpad(); }
    @Override public boolean dispatchTouchEvent(MotionEvent event){
        if(handleTouchpad(event))return true;
        return super.dispatchTouchEvent(event);
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if(isPad(e.getDevice()) && (e.getAction()==KeyEvent.ACTION_DOWN || e.getAction()==KeyEvent.ACTION_UP)) {
            if(selectedId==-1 || selectedId==e.getDeviceId()) {
                try {
                    JSONObject o=new JSONObject(); o.put("id",e.getDeviceId());o.put("code",e.getKeyCode());o.put("delay",Math.max(0,android.os.SystemClock.uptimeMillis()-e.getEventTime()));o.put("scan",e.getScanCode());
                    o.put("down",e.getAction()==KeyEvent.ACTION_DOWN);o.put("repeat",e.getRepeatCount());
                    o.put("name",KeyEvent.keyCodeToString(e.getKeyCode()));emit("key",o);
                } catch(Exception ignored) {}
                return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if(handleTouchpad(e))return true;
        if(isPad(e.getDevice()) && e.isFromSource(InputDevice.SOURCE_JOYSTICK) && e.getAction()==MotionEvent.ACTION_MOVE
          && (selectedId==-1 || selectedId==e.getDeviceId())) {
            try {
                JSONObject o=new JSONObject(), axes=new JSONObject();
                for(InputDevice.MotionRange r:e.getDevice().getMotionRanges()) {
                    if((r.getSource() & InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK)
                        axes.put(String.valueOf(r.getAxis()),(double)e.getAxisValue(r.getAxis()));
                }
                o.put("id",e.getDeviceId());o.put("axes",axes);emit("motion",o);
            }catch(Exception ignored){}
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }
    private void result(String type, boolean ok, String message) {
        // Do not save arbitrary message text: audio routes can contain user-defined names.
        if("vibration".equals(type)||"audio".equals(type)||"background".equals(type))
            DiagnosticLog.get(this).add(type,ok?"OK":"FAILED");

        try { JSONObject o=new JSONObject();o.put("type",type);o.put("ok",ok);o.put("message",message);emit("result",o); } catch(Exception ignored){}
    }
    private void cancelVibration() {
        if(activeVibrator!=null) try {activeVibrator.cancel();}catch(Exception ignored){}
        activeVibrator=null;
    }
    private boolean launchSetting(Intent intent){
        try{startActivity(intent);return true;}catch(Exception ignored){return false;}
    }
    private void openBluetoothSettings(){
        // Try the public system settings action without a package-visibility pre-check.
        if(launchSetting(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)))return;
        if(launchSetting(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS).setPackage("com.android.settings")))return;
        if(launchSetting(new Intent().setComponent(new ComponentName("com.android.settings","com.android.settings.Settings$BluetoothSettingsActivity"))))return;
        if(launchSetting(new Intent("android.settings.BLUETOOTH_PAIRING_SETTINGS")))return;
        if(launchSetting(new Intent(Settings.ACTION_WIRELESS_SETTINGS)))return;
        if(launchSetting(new Intent(Settings.ACTION_SETTINGS)))return;
        result("connection",false,"Este sistema bloqueou a abertura das configurações.");
    }
    private String audioType(int t){
        switch(t){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return "Alto-falante";
            case AudioDeviceInfo.TYPE_BUILTIN_EARPIECE:return "Auricular";
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return "Fone com fio";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:return "Headset com fio";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:return "Bluetooth mídia (A2DP)";
            case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return "Bluetooth voz (SCO)";
            case AudioDeviceInfo.TYPE_USB_DEVICE:return "Áudio USB";
            case AudioDeviceInfo.TYPE_USB_ACCESSORY:return "Acessório USB";
            case AudioDeviceInfo.TYPE_USB_HEADSET:return "Headset USB";
            case AudioDeviceInfo.TYPE_BLE_HEADSET:return "Bluetooth LE headset";
            case AudioDeviceInfo.TYPE_BLE_SPEAKER:return "Bluetooth LE caixa";
            case AudioDeviceInfo.TYPE_HDMI:return "HDMI";
            default:return "Saída de áudio ("+t+")";
        }
    }
    private JSONObject audioSnapshot(){
        JSONObject result=new JSONObject();JSONArray outputs=new JSONArray();
        try{
            if(audio!=null)for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                JSONObject o=new JSONObject();
                o.put("id",d.getId());o.put("name",String.valueOf(d.getProductName()));o.put("type",audioType(d.getType()));o.put("typeId",d.getType());
                o.put("usb",d.getType()==AudioDeviceInfo.TYPE_USB_DEVICE||d.getType()==AudioDeviceInfo.TYPE_USB_HEADSET||d.getType()==AudioDeviceInfo.TYPE_USB_ACCESSORY);
                o.put("bluetooth",d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_A2DP||d.getType()==AudioDeviceInfo.TYPE_BLUETOOTH_SCO||d.getType()==AudioDeviceInfo.TYPE_BLE_HEADSET||d.getType()==AudioDeviceInfo.TYPE_BLE_SPEAKER);
                outputs.put(o);
            }
            result.put("outputs",outputs);
            result.put("sdk",Build.VERSION.SDK_INT);
        }catch(Exception ignored){}
        return result;
    }
    private void stopAudio(){
        if(tone!=null){
            try{tone.stop();}catch(Exception ignored){}
            try{tone.release();}catch(Exception ignored){}
            tone=null;
        }
    }
    private void testAudio(int id,String kind){
        stopAudio();
        if(audio==null){result("audio",false,"Gerenciador de áudio não disponível.");return;}
        AudioDeviceInfo target=null;
        try{
            for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS))if(d.getId()==id)target=d;
            if(target==null){result("audio",false,"A saída escolhida não está mais conectada.");return;}
            int type=target.getType();
            if(type!=AudioDeviceInfo.TYPE_USB_DEVICE&&type!=AudioDeviceInfo.TYPE_USB_HEADSET&&type!=AudioDeviceInfo.TYPE_USB_ACCESSORY&&type!=AudioDeviceInfo.TYPE_BLUETOOTH_A2DP&&type!=AudioDeviceInfo.TYPE_BLUETOOTH_SCO&&type!=AudioDeviceInfo.TYPE_BLE_HEADSET&&type!=AudioDeviceInfo.TYPE_BLE_SPEAKER){
                result("audio",false,"Escolha uma saída Bluetooth ou USB do controle.");return;
            }
            final int rate=44100;
            short[] pcm=new short[rate*2];
            for(int i=0;i<pcm.length;i++){
                // Quiet single-frequency tone with short fades, not a song.
                double envelope=Math.min(1,Math.min(i/1100.0,(pcm.length-1-i)/2200.0));
                pcm[i]=(short)(2200*envelope*Math.sin(2*Math.PI*440*i/rate));
            }
            tone=new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.length*2).build();
            if(tone.getState()!=AudioTrack.STATE_INITIALIZED || !tone.setPreferredDevice(target)){
                stopAudio();result("audio",false,"O Android não aceitou a saída selecionada.");return;
            }
            final AudioTrack playing=tone;
            long wrote=tone.write(pcm,0,pcm.length);
            if(wrote<pcm.length){stopAudio();result("audio",false,"Não foi possível preparar o som.");return;}
            tone.setVolume(0f);
            tone.play();
            mainHandler.postDelayed(()->{
                if(tone!=playing)return;
                AudioDeviceInfo routed=playing.getRoutedDevice();
                if(routed!=null&&routed.getId()==id){
                    playing.setVolume(0.8f);
                    result("audio",true,"Rota real ("+("speaker".equals(kind)?"alto-falante":"P2")+"): "+String.valueOf(routed.getProductName())+" · "+audioType(routed.getType())+". Confirme fisicamente onde o som saiu.");
                }else{
                    stopAudio();
                    result("audio",false,routed==null?"O Android não confirmou a rota. Teste cancelado.":"O Android escolheu outra saída ("+String.valueOf(routed.getProductName())+"). Teste cancelado.");
                }
            },500);
            mainHandler.postDelayed(()->{if(tone==playing)stopAudio();},2500);
        }catch(Exception ex){stopAudio();result("audio",false,"Teste de áudio indisponível: "+ex.getClass().getSimpleName());}
    }
    private void openAudioSwitcher(){
        if(Build.VERSION.SDK_INT>=34){
            try{if(MediaRouter2.getInstance(this).showSystemOutputSwitcher())return;}catch(Exception ignored){}
        }
        if(launchSetting(new Intent(Settings.ACTION_SOUND_SETTINGS)))return;
        if(launchSetting(new Intent(Settings.ACTION_SETTINGS)))return;
        result("audio",false,"O Android não disponibilizou a tela de áudio.");
    }
    private void testVibration(int id,int intensity) {
        InputDevice d=InputDevice.getDevice(id);
        if(!isPad(d) || !hasVibration(d)){result("vibration",false,"Vibração não disponível para este controle.");return;}
        if(intensity<1){result("vibration",false,"A vibração está desativada no perfil.");return;}
        try {
            cancelVibration();
            activeVibrator=d.getVibrator();
            int amplitude=Math.max(1,Math.min(255,(int)Math.round(intensity*2.55)));
            activeVibrator.vibrate(VibrationEffect.createOneShot(500,amplitude));
            result("vibration",true,"Pulso de teste enviado ao controle.");
        }catch(Exception ex){result("vibration",false,"Não foi possível vibrar: "+ex.getClass().getSimpleName());}
    }
    public final class Bridge {
        @JavascriptInterface public String diagnosticState(){return DiagnosticLog.get(MainActivity.this).state();}
        @JavascriptInterface public void diagnosticEnabled(boolean enabled){runOnUiThread(()->{
            DiagnosticLog log=DiagnosticLog.get(MainActivity.this);log.setEnabled(enabled);
            if(enabled)for(int id:InputDevice.getDeviceIds()){InputDevice d=InputDevice.getDevice(id);if(isPad(d))log.connected(d);}
        });}
        @JavascriptInterface public void clearDiagnostic(){DiagnosticLog.get(MainActivity.this).clear();}
        @JavascriptInterface public void saveDiagnostic(){runOnUiThread(()->saveDiagnosticLog());}
        @JavascriptInterface public void shareDiagnostic(){runOnUiThread(()->shareDiagnosticLog());}
        @JavascriptInterface public void stopAndExit(){runOnUiThread(()->MainActivity.this.stopAndExit());}
        @JavascriptInterface public void copyDonationKey(){runOnUiThread(()->{
            android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Pad4Droid donation","vinizd7@gmail.com"));
            result("donation",true,"Chave de doação copiada.");
        });}
        @JavascriptInterface public void setup(){runOnUiThread(()->firstSetup());}
        @JavascriptInterface public void locale(String lang){runOnUiThread(()->lights.language(lang));}
        @JavascriptInterface public void batterySettings(){runOnUiThread(()->MainActivity.this.batterySettings());}
        @JavascriptInterface public void fadeOptions(int id,int period,int interval,boolean blackout){runOnUiThread(()->lights.fadeOptions(id,period,interval,blackout));}
        @JavascriptInterface public void effect(int id,String effect){runOnUiThread(()->lights.effect(id,effect));}
        @JavascriptInterface public String appList(){return Rules.apps(MainActivity.this);}
        @JavascriptInterface public String appIcon(String pkg){return Rules.icon(MainActivity.this,pkg);}
        @JavascriptInterface public void appSettings(){runOnUiThread(()->launchSetting(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+getPackageName()))));}
        @JavascriptInterface public void windowAccess(){runOnUiThread(()->{if(Rules.windowAvailable(MainActivity.this))launchSetting(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));});}
        @JavascriptInterface public void notificationSettings(){runOnUiThread(()->{
            if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},BACKGROUND_PERMISSIONS);
            else launchSetting(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
        });}
        @JavascriptInterface public void testRule(int id,String pkg){runOnUiThread(()->lights.testRule(id,pkg));}
        @JavascriptInterface public void retryLight(int id){runOnUiThread(()->lights.retry(id));}
        @JavascriptInterface public String info(int id){return Rules.info(MainActivity.this,id);}
        @JavascriptInterface public void queryBattery(int id){BatteryMonitor.get(MainActivity.this).query(id);}
        @JavascriptInterface public void batteryPermission(){runOnUiThread(()->{if(Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},105);});}
        @JavascriptInterface public void usage(){runOnUiThread(()->launchSetting(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));}
        @JavascriptInterface public void rules(int id,String json){runOnUiThread(()->lights.rules(id,json));}

        @JavascriptInterface public String devices(){return snapshot().toString();}
        @JavascriptInterface public void select(int id){runOnUiThread(()->{
            if(selectedId!=id){DiagnosticLog.get(MainActivity.this).connected(InputDevice.getDevice(id));lights.prefer(id);cancelVibration();selectedId=id;touchNode=-1;touchProbe.reset();emitTouchpad();if(id>=0)lights.read(id);}
        });}
        @JavascriptInterface public void bluetooth(){runOnUiThread(()->openBluetoothSettings());}
        @JavascriptInterface public void refresh(){runOnUiThread(()->emit("devices",snapshot()));}
        @JavascriptInterface public void color(int id,String hex,int brightness,int target,boolean clearFirst,boolean restore,boolean manualSelection){runOnUiThread(()->lights.command(id,hex,brightness,target,clearFirst,restore,manualSelection));}
        @JavascriptInterface public void syncLight(int id,String hex,int brightness,int target,boolean restore,boolean hasLegacy){runOnUiThread(()->lights.migrate(id,hex,brightness,target,restore,hasLegacy));}
        @JavascriptInterface public void setRestore(int id,boolean restore){runOnUiThread(()->lights.setRestore(id,restore));}
        @JavascriptInterface public void resetLight(int id){runOnUiThread(()->lights.reset(id));}
        @JavascriptInterface public void readLights(int id){runOnUiThread(()->lights.read(id));}
        @JavascriptInterface public String backgroundStatus(){return lights.backgroundState().toString();}
        @JavascriptInterface public void setBackground(boolean enable){runOnUiThread(()->{if(enable)startBackground(true);else stopBackground();});}
        @JavascriptInterface public String touchDevices(int id){return TouchpadProbe.scan(InputDevice.getDevice(id)).toString();}
        @JavascriptInterface public void touchMode(boolean enabled,boolean testing,int node){runOnUiThread(()->{touchEnabled=enabled;touchTesting=testing;touchNode=node;touchProbe.reset();});}
        @JavascriptInterface public void touchSettings(){runOnUiThread(()->{
            if(launchSetting(new Intent("android.settings.TOUCHPAD_SETTINGS")))return;
            if(launchSetting(new Intent("android.settings.MOUSE_SETTINGS")))return;
            if(launchSetting(new Intent("android.settings.PHYSICAL_KEYBOARD_SETTINGS")))return;
            launchSetting(new Intent(Settings.ACTION_SETTINGS));
        });}
        @JavascriptInterface public String audioDevices(){return audioSnapshot().toString();}
        @JavascriptInterface public void refreshAudio(){runOnUiThread(()->emit("audio",audioSnapshot()));}
        @JavascriptInterface public void audioTest(int id,String kind){runOnUiThread(()->testAudio(id,kind));}
        @JavascriptInterface public void audioStop(){runOnUiThread(()->{stopAudio();result("audio",true,"Teste de áudio encerrado.");});}
        @JavascriptInterface public void audioSettings(){runOnUiThread(()->openAudioSwitcher());}
        @JavascriptInterface public void restoreLight(){runOnUiThread(()->lights.release(selectedId));}
        @JavascriptInterface public void vibrate(int id,int intensity){runOnUiThread(()->testVibration(id,intensity));}
        @JavascriptInterface public void stopVibration(){runOnUiThread(()->{cancelVibration();result("vibration",true,"Vibração do Pad4Droid interrompida.");});}
        @JavascriptInterface public void share(String profile){runOnUiThread(()->{
            Intent i=new Intent(Intent.ACTION_SEND);i.setType("application/json");i.putExtra(Intent.EXTRA_TEXT,profile);
            startActivity(Intent.createChooser(i,"Exportar perfil"));
        });}
    }
}
