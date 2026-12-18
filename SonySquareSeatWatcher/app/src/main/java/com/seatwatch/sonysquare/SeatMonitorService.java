package com.seatwatch.sonysquare;

import android.app.*;
import android.content.*;
import android.os.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class SeatMonitorService extends Service {
    public static final String START="seatwatch.START", STOP="seatwatch.STOP", SCAN_ONCE="seatwatch.SCAN_ONCE";
    private static final String CHANNEL="seat_watch_monitor";
    private static final int ID=1804;
    private static final long INTERVAL=60000L;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private boolean running=false,busy=false;
    private final Runnable loop=new Runnable(){@Override public void run(){if(!running)return;scan(false);handler.postDelayed(this,INTERVAL);}};

    @Override public void onCreate(){super.onCreate();prefs=getSharedPreferences("seat_watch_prefs",MODE_PRIVATE);makeChannels();}
    @Override public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?START:intent.getAction();
        if(STOP.equals(action)){running=false;handler.removeCallbacks(loop);prefs.edit().putBoolean("monitor_running",false).apply();stopForeground(true);stopSelf();return START_NOT_STICKY;}
        if(START.equals(action)){running=true;prefs.edit().putBoolean("monitor_running",true).apply();startForeground(ID,notification("Starting first scan…"));handler.removeCallbacks(loop);handler.post(loop);return START_STICKY;}
        if(SCAN_ONCE.equals(action)){startForeground(ID,notification("Running one scan…"));scan(true);return START_NOT_STICKY;}
        return START_NOT_STICKY;
    }
    private void scan(boolean oneShot){
        if(busy)return; busy=true;
        worker.execute(()->{
            PowerManager.WakeLock lock=null;
            try{
                PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);
                lock=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,getPackageName()+":seat-scan");lock.acquire(45000L);
                ScanResult r=StarApi.scan(this);saveResult(r);
                if(!r.newlyAvailable.isEmpty()){alertLocal(r);alertTelegram(r);}
                updateNotification(r.summary);
            }catch(Exception e){
                String msg="Scan failed: "+(e.getMessage()==null?"Unknown error":e.getMessage());
                prefs.edit().putString("last_status",msg).putString("last_scan",now()).apply();updateNotification(msg);
            }finally{
                if(lock!=null&&lock.isHeld())lock.release();busy=false;
                if(oneShot&&!running)handler.postDelayed(()->{stopForeground(true);stopSelf();},1500);
            }
        });
    }
    private void saveResult(ScanResult r){
        StringBuilder body=new StringBuilder();int count=0;
        for(ShowSeats s:r.shows){
            count+=s.available.size();if(s.available.isEmpty())continue;
            body.append("\\n").append(s.date).append(" · ").append(s.time).append(" · ").append(s.hall).append(" · ").append(s.format).append("\\n");
            for(SeatInfo seat:s.available)body.append("  ").append(seat.label).append("  ").append(seat.category.isEmpty()?"":seat.category+"  ").append(seat.price).append("\\n");
        }
        if(body.length()==0)body.append("No individually available seats were returned for the monitored shows.");
        String summary=r.summary+" · "+count+" open seats reported";
        if(r.firstBaseline)summary+=" · initial inventory saved";
        if(!r.warnings.isEmpty())summary+=" · "+r.warnings.size()+" seat map(s) unavailable";
        prefs.edit().putString("last_status",summary).putString("last_inventory",body.toString()).putString("last_scan",now()).apply();
        if(r.completeInventory)prefs.edit().putStringSet("open_seat_keys",new HashSet<>(r.currentOpen)).putBoolean("has_baseline",true).apply();
        else prefs.edit().putString("last_status",summary+" (change alerts paused because some maps failed)").apply();
    }
    private void alertLocal(ScanResult r){
        String message=alertText(r);
        Notification n=new Notification.Builder(this,CHANNEL+"_alerts").setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Seats available · Sony Square").setContentText(message.length()>90?message.substring(0,87)+"…":message)
            .setStyle(new Notification.BigTextStyle().bigText(message)).setAutoCancel(true).setColor(0xFFC8F31D).build();
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID+1,n);
    }
    private void alertTelegram(ScanResult r){
        String token=prefs.getString("telegram_token","").trim(),chat=prefs.getString("telegram_chat","").trim();if(token.isEmpty()||chat.isEmpty())return;
        try{org.json.JSONObject p=new org.json.JSONObject();p.put("chat_id",chat);p.put("text",alertText(r));p.put("disable_web_page_preview",true);StarApi.postJson("https://api.telegram.org/bot"+token+"/sendMessage",p);}catch(Exception ignored){}
    }
    private String alertText(ScanResult r){
        StringBuilder b=new StringBuilder("🎟 NEW SEATS AVAILABLE\\nAvengers: Doomsday · Sony Square, Mirpur\\n\\n");
        for(ShowSeats s:r.shows){List<SeatInfo> added=new ArrayList<>();for(SeatInfo x:s.available)if(r.newlyAvailable.contains(s.id+"|"+x.id))added.add(x);if(added.isEmpty())continue;
            b.append(s.date).append(" · ").append(s.time).append(" · ").append(s.hall).append(" · ").append(s.format).append("\\n");
            for(SeatInfo x:added)b.append("• ").append(x.label).append(" — ").append(x.category.isEmpty()?"Seat":x.category).append(x.price.isEmpty()?"":" · "+x.price).append("\\n");
            b.append("\\n");
        }
        return b.append("Showtimes: https://starcineplex.com/showtimes").toString();
    }
    private void updateNotification(String text){handler.post(()->{if(running)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID,notification(text));});}
    private Notification notification(String text){
        Intent open=new Intent(this,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
        return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle("Sony Square Seat Watcher")
            .setContentText(text.length()>100?text.substring(0,97)+"…":text).setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true).setColor(0xFFC8F31D).build();
    }
    private void makeChannels(){
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Seat monitoring",NotificationManager.IMPORTANCE_LOW));
            nm.createNotificationChannel(new NotificationChannel(CHANNEL+"_alerts","New seat alerts",NotificationManager.IMPORTANCE_HIGH));
        }
    }
    private String now(){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.getDefault()).format(new Date());}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onDestroy(){handler.removeCallbacks(loop);worker.shutdownNow();super.onDestroy();}
}
