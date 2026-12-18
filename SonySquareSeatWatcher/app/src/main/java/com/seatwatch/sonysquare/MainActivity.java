package com.seatwatch.sonysquare;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private EditText token, chat;
    private TextView service, status, inventory, updated;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { render(); ui.postDelayed(this, 2500); }
    };

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("seat_watch_prefs", MODE_PRIVATE);
        build();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 402);
    }

    private void build() {
        getWindow().setStatusBarColor(0xFF090D0B);
        getWindow().setNavigationBarColor(0xFF090D0B);
        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(0xFF090D0B);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(20),dp(22),dp(20),dp(28)); scroll.addView(root);
        root.addView(text("STAR CINEPLEX  /  LIVE INVENTORY",11,0xFFC8F31D,true));
        TextView title=text("Seat Watch",31,Color.WHITE,true); LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(7); root.addView(title,lp);
        TextView desc=text("Avengers: Doomsday · Sony Square, Mirpur",14,0xFFB4BDB7,false); root.addView(desc);
        LinearLayout card=new LinearLayout(this); card.setOrientation(1); card.setPadding(dp(16),dp(16),dp(16),dp(16)); card.setBackgroundColor(0xFF151D18);
        lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(22); root.addView(card,lp);
        service=text("● NOT MONITORING",12,0xFFB4BDB7,true); card.addView(service);
        status=text("Ready to scan Star Cineplex.",15,Color.WHITE,true); lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(10); card.addView(status,lp);
        updated=text("No scan yet",12,0xFF8B9690,false); lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(6); card.addView(updated,lp);
        TextView heading=text("AVAILABLE SEATS",11,0xFFC8F31D,true); lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(25); root.addView(heading,lp);
        inventory=text("Seat inventory will appear after the first successful scan.",13,0xFFDCE3DE,false); inventory.setPadding(dp(2),dp(12),dp(2),dp(2)); root.addView(inventory);
        TextView tg=text("TELEGRAM ALERTS",11,0xFFC8F31D,true); lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(24); root.addView(tg,lp);
        TextView hint=text("Optional. Create a bot with @BotFather, then enter its token and your chat ID.",12,0xFF8B9690,false); root.addView(hint);
        token=edit("Telegram bot token",true); lp=new LinearLayout.LayoutParams(-1,dp(52)); lp.topMargin=dp(12); root.addView(token,lp);
        chat=edit("Telegram chat ID",false); lp=new LinearLayout.LayoutParams(-1,dp(52)); lp.topMargin=dp(8); root.addView(chat,lp);
        token.setText(prefs.getString("telegram_token","")); chat.setText(prefs.getString("telegram_chat",""));
        Button save=button("SAVE TELEGRAM SETTINGS",false); lp=new LinearLayout.LayoutParams(-1,dp(48)); lp.topMargin=dp(10); root.addView(save,lp); save.setOnClickListener(v->save());
        Button start=button("START MONITORING",true); lp=new LinearLayout.LayoutParams(-1,dp(54)); lp.topMargin=dp(23); root.addView(start,lp);
        start.setOnClickListener(v->{save(); Intent i=new Intent(this,SeatMonitorService.class).setAction(SeatMonitorService.START); if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);});
        Button scan=button("SCAN NOW",false); lp=new LinearLayout.LayoutParams(-1,dp(48)); lp.topMargin=dp(8); root.addView(scan,lp);
        scan.setOnClickListener(v->{save(); Intent i=new Intent(this,SeatMonitorService.class).setAction(SeatMonitorService.SCAN_ONCE); if(Build.VERSION.SDK_INT>=26) startForegroundService(i); else startService(i);});
        Button stop=button("STOP MONITORING",false); lp=new LinearLayout.LayoutParams(-1,dp(48)); lp.topMargin=dp(8); root.addView(stop,lp);
        stop.setOnClickListener(v->startService(new Intent(this,SeatMonitorService.class).setAction(SeatMonitorService.STOP)));
        TextView note=text("Read-only monitoring. The app never holds seats, books tickets or opens payment. For best reliability, set this app's battery usage to Unrestricted.",11,0xFF7F8B84,false);
        lp=new LinearLayout.LayoutParams(-1,-2); lp.topMargin=dp(20); root.addView(note,lp);
        Button open=button("OPEN STAR CINEPLEX SHOWTIMES",false); lp=new LinearLayout.LayoutParams(-1,dp(46)); lp.topMargin=dp(16); root.addView(open,lp);
        open.setOnClickListener(v->startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://starcineplex.com/showtimes"))));
        setContentView(scroll);
    }

    private void save() {
        prefs.edit().putString("telegram_token",token.getText().toString().trim()).putString("telegram_chat",chat.getText().toString().trim()).apply();
        try { ((InputMethodManager)getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(chat.getWindowToken(),0); } catch(Exception ignored) {}
    }
    private void render() {
        boolean running=prefs.getBoolean("monitor_running",false);
        service.setText(running?"● MONITORING":"● NOT MONITORING"); service.setTextColor(running?0xFFC8F31D:0xFFB4BDB7);
        status.setText(prefs.getString("last_status","Ready to scan Star Cineplex."));
        inventory.setText(prefs.getString("last_inventory","Seat inventory will appear after the first successful scan."));
        String time=prefs.getString("last_scan",""); updated.setText(time.isEmpty()?"No scan yet":"Last checked: "+time);
    }
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private EditText edit(String hint,boolean password){EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(14);e.setHint(hint);e.setHintTextColor(0xFF77837C);e.setTextColor(Color.WHITE);e.setPadding(dp(13),0,dp(13),0);e.setBackgroundColor(0xFF18221B);e.setInputType(password?129:2);return e;}
    private Button button(String label,boolean primary){Button b=new Button(this);b.setText(label);b.setTextSize(12);b.setAllCaps(false);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?0xFF10150D:Color.WHITE);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(primary?0xFFC8F31D:0xFF26332A));return b;}
    private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+0.5f);}
    @Override protected void onResume(){super.onResume();ui.post(refresh);}
    @Override protected void onPause(){super.onPause();ui.removeCallbacks(refresh);}
}
