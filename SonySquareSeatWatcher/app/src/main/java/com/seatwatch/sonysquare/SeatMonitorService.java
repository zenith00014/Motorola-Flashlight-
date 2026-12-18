package com.seatwatch.sonysquare;

import android.app.*;
import android.content.*;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class SeatMonitorService extends Service {
  public static final String START="seatwatch.START",STOP="seatwatch.STOP",SCAN_ONCE="seatwatch.SCAN_ONCE";
  static final String CHANNEL="seat_watch_low",ALERTS="seat_watch_alerts";static final int ID=1804;static final long INTERVAL=60000L;
  Handler handler=new Handler(Looper.getMainLooper());ExecutorService worker=Executors.newSingleThreadExecutor();
  SharedPreferences prefs;boolean running=false,busy=false;
  Runnable loop=new Runnable(){public void run(){if(running){scan(false);handler.postDelayed(this,INTERVAL);}}};
  public void onCreate(){super.onCreate();prefs=getSharedPreferences("seat_watch_prefs",MODE_PRIVATE);channels();}
  public int onStartCommand(Intent intent,int flags,int id){
    String a=intent==null?START:intent.getAction();
    if(STOP.equals(a)){running=false;handler.removeCallbacks(loop);prefs.edit().putBoolean("monitor_running",false).apply();stopForeground(true);stopSelf();return START_NOT_STICKY;}
    if(START.equals(a)){running=true;prefs.edit().putBoolean("monitor_running",true).apply();startForeground(ID,notice("Monitoring ticket releases…"));handler.removeCallbacks(loop);handler.post(loop);return START_STICKY;}
    if(SCAN_ONCE.equals(a)){startForeground(ID,notice("Checking show inventory…"));scan(true);return START_NOT_STICKY;}
    return START_NOT_STICKY;
  }
  void scan(boolean oneShot){
    if(busy)return;busy=true;
    worker.execute(()->{
      PowerManager.WakeLock wl=null;
      try{
        PowerManager pm=(PowerManager)getSystemService(POWER_SERVICE);wl=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,getPackageName()+":ticket-scan");wl.acquire(50000L);
        ScanResult r=StarApi.scan(this);persist(r);
        if(r.completeInventory&&!r.newEvents.isEmpty()){notifyNew(r);telegram(r);}
        updateNotice(r.summary);
      }catch(Exception e){String msg="Scan failed: "+(e.getMessage()==null?"Unknown response":e.getMessage());prefs.edit().putString("last_status",msg).putString("last_scan",now()).apply();updateNotice(msg);}
      finally{if(wl!=null&&wl.isHeld())wl.release();busy=false;if(oneShot&&!running)handler.postDelayed(()->{stopForeground(true);stopSelf();},1200);}
    });
  }
  void persist(ScanResult r){
    SharedPreferences.Editor ed=prefs.edit();
    ed.putString("last_shows",r.showsJson.toString()).putString("last_status",r.summary+(r.completeInventory?"":" · alert comparison paused: incomplete seat data")).putString("last_scan",now());
    if(r.completeInventory){
      Set<String> knownShows=new HashSet<>(prefs.getStringSet("known_show_ids",new HashSet<>()));
      Set<String> knownSeats=new HashSet<>(prefs.getStringSet("known_seat_keys",new HashSet<>()));
      Set<String> checked=new HashSet<>(prefs.getStringSet("checked_show_ids",new HashSet<>()));
      Set<String> notified=new HashSet<>(prefs.getStringSet("notified_event_keys",new HashSet<>()));
      if(!prefs.getBoolean("ticket_baseline_done",false)){
        knownShows.addAll(r.currentShowIds);knownSeats.addAll(r.currentSeatKeys);
        // Existing inventory is a quiet baseline: never alert for anything already listed.
        ed.putBoolean("ticket_baseline_done",true);
      }else{
        for(String show:r.currentShowIds){
          if(!knownShows.contains(show)&&!checked.contains(show)&&!notified.contains("show:"+show)){
            r.newEvents.add("show:"+show);notified.add("show:"+show);
          }
        }
        for(String seat:r.currentSeatKeys){
          String showId=seat.substring(0,seat.indexOf("|"));
          if(!knownSeats.contains(seat)&&!checked.contains(showId)&&!notified.contains("seat:"+seat)){
            r.newEvents.add("seat:"+seat);notified.add("seat:"+seat);
          }
        }
        knownShows.addAll(r.currentShowIds);knownSeats.addAll(r.currentSeatKeys);
      }
      ed.putStringSet("known_show_ids",knownShows).putStringSet("known_seat_keys",knownSeats).putStringSet("notified_event_keys",notified);
    }
    ed.apply();
    if(!r.newEvents.isEmpty()){
      StringBuilder msg=new StringBuilder("NEW TICKETS / SEATS AVAILABLE\\nAvengers: Doomsday · Sony Square\\n\\n");
      for(String event:r.newEvents){
        String[] bits=event.split(":",2);String kind=bits[0],key=bits.length>1?bits[1]:"";String showId=kind.equals("seat")&&key.contains("|")?key.substring(0,key.indexOf("|")):key;
        for(int i=0;i<r.showsJson.length();i++){
          org.json.JSONObject show=r.showsJson.optJSONObject(i);if(show==null||!show.optString("id","").equals(showId))continue;
          msg.append(show.optString("date","")).append(" · ").append(show.optString("time","")).append(" · ").append(show.optString("hall","")).append(" · ").append(show.optString("format","")).append("\\n");
          if(kind.equals("seat")){
            String seatId=key.substring(key.indexOf("|")+1);org.json.JSONArray seats=show.optJSONArray("seats");
            if(seats!=null)for(int j=0;j<seats.length();j++){org.json.JSONObject seat=seats.optJSONObject(j);if(seat!=null&&seat.optString("id","").equals(seatId)){msg.append("• Seat ").append(seat.optString("label",seatId)).append(" · ").append(seat.optString("category","")).append(" ").append(seat.optString("price","")).append("\\n");break;}}
          }else msg.append("• New show listing published\\n");
          break;
        }
      }
      r.alertMessage=msg.append("\\nhttps://starcineplex.com/showtimes").toString();
    }
  }
  void notifyNew(ScanResult r){
    String body=r.alertMessage;
    Notification n=new Notification.Builder(this,ALERTS).setSmallIcon(R.drawable.ic_notification)
      .setContentTitle("New Avengers: Doomsday tickets").setContentText(body.length()>90?body.substring(0,87)+"…":body)
      .setStyle(new Notification.BigTextStyle().bigText(body)).setColor(0xFFC8F31D).setAutoCancel(true).build();
    ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID+1,n);
  }
  void telegram(ScanResult r){
    String token=prefs.getString("telegram_token","").trim(),chat=prefs.getString("telegram_chat","").trim();if(token.isEmpty()||chat.isEmpty())return;
    try{org.json.JSONObject j=new org.json.JSONObject();j.put("chat_id",chat);j.put("text",r.alertMessage);j.put("disable_web_page_preview",true);StarApi.postJson("https://api.telegram.org/bot"+token+"/sendMessage",j);}catch(Exception ignored){}
  }
  Notification notice(String s){
    Intent i=new Intent(this,MainActivity.class);PendingIntent pi=PendingIntent.getActivity(this,1,i,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=23?PendingIntent.FLAG_IMMUTABLE:0));
    return new Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.ic_notification).setContentTitle("Sony Square Ticket Watcher").setContentText(s).setContentIntent(pi).setOngoing(true).setOnlyAlertOnce(true).setColor(0xFFC8F31D).build();
  }
  void updateNotice(String s){handler.post(()->{if(running)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(ID,notice(s));});}
  void channels(){
    if(Build.VERSION.SDK_INT<26)return;NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    nm.createNotificationChannel(new NotificationChannel(CHANNEL,"Seat monitoring",NotificationManager.IMPORTANCE_LOW));
    NotificationChannel alert=new NotificationChannel(ALERTS,"New ticket alerts",NotificationManager.IMPORTANCE_HIGH);
    alert.setDescription("Only new ticket or seat releases that have not been checked.");
    alert.setSound(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI,new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
    nm.createNotificationChannel(alert);
  }
  String now(){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.getDefault()).format(new Date());}
  public IBinder onBind(Intent i){return null;}
  public void onDestroy(){running=false;handler.removeCallbacks(loop);worker.shutdownNow();super.onDestroy();}
}
