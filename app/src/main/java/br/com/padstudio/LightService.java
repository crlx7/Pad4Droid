package br.com.padstudio;

import android.app.*;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.*;
import android.view.InputDevice;
import org.json.JSONObject;
import java.util.Locale;

public final class LightService extends Service {
    public static final String ACTION_START="br.com.padstudio.START_LIGHT_MONITOR";
    public static final String ACTION_STOP="br.com.padstudio.STOP_LIGHT_MONITOR";
    private static final String CHANNEL="padstudio_connected_device";
    private static final int NOTIFICATION_ID=4211;
    private LightEngine engine;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private String last="";
    static String[] words(String lang){
        if("auto".equals(lang))lang=Locale.getDefault().getLanguage();
        lang=lang.split("[-_]")[0];
        switch(lang){
            case "pt": return new String[]{"Monitor do controle","Nenhum controle conectado","Cor solicitada","Bateria","indisponível","Parar","Luz em segundo plano","Bateria em segundo plano","Para manter a luz e automação, procure Pad4Droid nas configurações de otimização de bateria e permita execução em segundo plano. Você pode mudar isso depois.","Abrir configurações","Depois"};
            case "es": return new String[]{"Monitor del mando","Sin mando conectado","Color solicitado","Batería","no disponible","Detener","Luz en segundo plano","Batería en segundo plano","Busca Pad4Droid en las opciones de optimización de batería y permite la ejecución en segundo plano.","Abrir ajustes","Después"};
            case "fr": return new String[]{"Moniteur de manette","Aucune manette connectée","Couleur demandée","Batterie","indisponible","Arrêter","Éclairage en arrière-plan","Batterie en arrière-plan","Dans les options d’optimisation de la batterie, autorisez Pad4Droid à fonctionner en arrière-plan.","Ouvrir les réglages","Plus tard"};
            case "de": return new String[]{"Controller-Monitor","Kein Controller verbunden","Angeforderte Farbe","Akku","nicht verfügbar","Beenden","Licht im Hintergrund","Akku im Hintergrund","Erlaube Pad4Droid die Hintergrundausführung in den Einstellungen zur Akkuoptimierung.","Einstellungen öffnen","Später"};
            case "it": return new String[]{"Monitor controller","Nessun controller connesso","Colore richiesto","Batteria","non disponibile","Interrompi","Luce in background","Batteria in background","Consenti a Pad4Droid di funzionare in background dalle impostazioni di ottimizzazione della batteria.","Apri impostazioni","Dopo"};
            default: return new String[]{"Controller monitor","No controller connected","Requested color","Battery","unavailable","Stop","Background lighting","Background battery","Find Pad4Droid in battery optimization settings and allow background operation. You can change this later.","Open settings","Later"};
        }
    }
    @Override public void onCreate(){super.onCreate();BatteryMonitor.get(this);engine=LightEngine.get(this);}
    @Override public IBinder onBind(Intent intent){return null;}
    private android.graphics.Bitmap cachedLogo;
    private android.graphics.Bitmap logo(){
        if(cachedLogo!=null)return cachedLogo;
        android.graphics.Bitmap b=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.drawable.Drawable d=getApplicationInfo().loadIcon(getPackageManager());
        d.setBounds(0,0,96,96);d.draw(new android.graphics.Canvas(b));cachedLogo=b;return b;
    }
    private Notification notification(){
        String[] w=words(engine.language());
        NotificationManager manager=getSystemService(NotificationManager.class);
        NotificationChannel channel=new NotificationChannel(CHANNEL,w[0],NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(w[6]);manager.createNotificationChannel(channel);
        Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent launch=PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,LightService.class).setAction(ACTION_STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        InputDevice d=engine.notificationDevice();String title="Pad4Droid · "+w[0],body=w[1];
        if(d!=null){
            title="Pad4Droid · "+d.getName();JSONObject st=engine.status(d);
            String hex=st.optString("sent",st.optString("savedArgb",""));
            String color=hex.length()==9?"#"+hex.substring(3):w[4];
            JSONObject i=new JSONObject();try{i=new JSONObject(Rules.info(this,d.getId()));}catch(Exception ignored){}
            body=w[2]+": "+color+"  ·  "+w[3]+": "+(i.has("battery")?i.optInt("battery")+"%":w[4]);
            String app=st.optString("ruleApp","");
            if(!app.isEmpty())body+="\nApp: "+Rules.label(this,app);
        }
        last=title+"|"+body+"|"+w[5];
        return new Notification.Builder(this,CHANNEL).setSmallIcon(getResources().getIdentifier("notif_icon","drawable",getPackageName())).setContentTitle(title)
            .setLargeIcon(logo()).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setContentIntent(launch)
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .addAction(new Notification.Action.Builder(null,w[5],stop).build()).build();
    }
    private final Runnable refresh=new Runnable(){public void run(){
        try{String before=last;Notification n=notification();if(!last.equals(before))getSystemService(NotificationManager.class).notify(NOTIFICATION_ID,n);}catch(Exception ignored){}
        handler.postDelayed(this,2000);
    }};
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_STOP.equals(intent.getAction())){
            engine.setBackgroundRequested(false);engine.serviceRunning(false);stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return START_NOT_STICKY;
        }
        if(!engine.backgroundRequested()){stopSelf();return START_NOT_STICKY;}
        try{
            Notification n=notification();
            if(Build.VERSION.SDK_INT>=29)startForeground(NOTIFICATION_ID,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE);else startForeground(NOTIFICATION_ID,n);
            engine.serviceRunning(true);handler.removeCallbacks(refresh);handler.post(refresh);return START_STICKY;
        }catch(Exception ex){engine.setBackgroundRequested(false);engine.serviceRunning(false);stopSelf();return START_NOT_STICKY;}
    }
    @Override public void onDestroy(){handler.removeCallbacks(refresh);if(engine!=null)engine.serviceRunning(false);super.onDestroy();}
}
