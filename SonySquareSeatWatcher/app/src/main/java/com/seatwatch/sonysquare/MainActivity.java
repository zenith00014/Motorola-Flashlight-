package com.seatwatch.sonysquare;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.util.*;

public class MainActivity extends Activity {
  static final int BG=0xFF080B09,PANEL=0xFF141A16,PANEL2=0xFF1B231D,LINE=0xFF29342C,TXT=0xFFF1F5F1,MUTED=0xFF9DA89F,LIME=0xFFC8F31D;
  SharedPreferences prefs; Handler handler=new Handler(Looper.getMainLooper());
  LinearLayout feed; EditText search,token,chat; Spinner sort; TextView live,status,updated,count;
  JSONArray shows=new JSONArray(); String filter="ALL";
  Runnable tick=new Runnable(){public void run(){render();handler.postDelayed(this,2500);}};
  public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("seat_watch_prefs",MODE_PRIVATE);build();
    if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},402);}
  void build(){
    getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
    ScrollView sc=new ScrollView(this);sc.setFillViewport(true);sc.setBackgroundColor(BG);
    LinearLayout root=col();root.setPadding(d(16),d(14),d(16),d(28));sc.addView(root);
    LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);root.addView(top);
    TextView logo=txt("S",18,LIME,true);logo.setGravity(17);logo.setBackground(round(LIME,9));logo.setTextColor(BG);top.addView(logo,new LinearLayout.LayoutParams(d(34),d(32)));
    LinearLayout brand=col();LinearLayout.LayoutParams bl=new LinearLayout.LayoutParams(0,-2,1);bl.leftMargin=d(9);top.addView(brand,bl);
    brand.addView(txt("STAR CINEPLEX",13,TXT,true));brand.addView(txt("SONY SQUARE  /  MIRPUR",10,MUTED,true));
    live=txt("● LIVE WATCH",10,LIME,true);live.setPadding(d(9),d(7),d(9),d(7));live.setBackground(round(0x2231E17A,18));top.addView(live);
    TextView title=txt("Avengers: Doomsday",25,TXT,true);LinearLayout.LayoutParams tt=new LinearLayout.LayoutParams(-1,-2);tt.topMargin=d(20);root.addView(title,tt);
    root.addView(txt("Ticket drops & seat availability",13,MUTED,false));
    LinearLayout hero=col();hero.setPadding(d(14),d(14),d(14),d(13));hero.setBackground(grad(new int[]{0xFF1B251D,0xFF111612},14));
    LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=d(17);root.addView(hero,hp);
    LinearLayout rowHero=row();rowHero.setGravity(Gravity.CENTER_VERTICAL);hero.addView(rowHero);
    LinearLayout poster=col();poster.setGravity(17);poster.setBackground(grad(new int[]{0xFF2A302B,0xFF090D0A},8));poster.setPadding(d(7),d(7),d(7),d(7));
    rowHero.addView(poster,new LinearLayout.LayoutParams(d(75),d(98)));poster.addView(txt("MARVEL",8,0xFFB9C2BB,true));poster.addView(txt("AVENGERS",11,TXT,true));poster.addView(txt("DOOMSDAY",10,LIME,true));
    LinearLayout target=col();LinearLayout.LayoutParams tar=new LinearLayout.LayoutParams(0,-2,1);tar.leftMargin=d(13);rowHero.addView(target,tar);
    target.addView(txt("MONITORING TARGET",9,MUTED,true));target.addView(txt("Sony Square",20,TXT,true));target.addView(txt("Future shows · All formats",11,MUTED,false));
    LinearLayout meta=row();meta.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams ml=new LinearLayout.LayoutParams(-1,-2);ml.topMargin=d(12);hero.addView(meta,ml);
    meta.addView(txt("STAR CINEPLEX · DHAKA",9,MUTED,true));View fill=new View(this);meta.addView(fill,new LinearLayout.LayoutParams(0,1,1));updated=txt("NO SCAN YET",9,MUTED,true);meta.addView(updated);
    LinearLayout buttons=row();LinearLayout.LayoutParams bu=new LinearLayout.LayoutParams(-1,d(43));bu.topMargin=d(12);hero.addView(buttons,bu);
    Button start=btn("START",true),scan=btn("SCAN NOW",false),stop=btn("STOP",false);
    buttons.addView(start,new LinearLayout.LayoutParams(0,-1,1));LinearLayout.LayoutParams b2=new LinearLayout.LayoutParams(0,-1,1);b2.leftMargin=d(6);buttons.addView(scan,b2);LinearLayout.LayoutParams b3=new LinearLayout.LayoutParams(0,-1,1);b3.leftMargin=d(6);buttons.addView(stop,b3);
    start.setOnClickListener(v->{save();service(SeatMonitorService.START);});scan.setOnClickListener(v->{save();service(SeatMonitorService.SCAN_ONCE);});stop.setOnClickListener(v->service(SeatMonitorService.STOP));
    TextView section=txt("SHOWS & SEAT MAPS",12,LIME,true);LinearLayout.LayoutParams sl=new LinearLayout.LayoutParams(-1,-2);sl.topMargin=d(24);root.addView(section,sl);
    status=txt("Waiting for first successful scan.",12,MUTED,false);root.addView(status);
    search=new EditText(this);search.setSingleLine(true);search.setTextSize(13);search.setTextColor(TXT);search.setHintTextColor(MUTED);search.setHint("Search time, hall, format or seat");search.setPadding(d(12),0,d(12),0);search.setBackground(round(PANEL2,9));
    LinearLayout.LayoutParams se=new LinearLayout.LayoutParams(-1,d(46));se.topMargin=d(13);root.addView(search,se);
    LinearLayout filters=row();filters.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams fr=new LinearLayout.LayoutParams(-1,d(38));fr.topMargin=d(7);root.addView(filters,fr);
    for(String f:new String[]{"ALL","AVAILABLE","UNCHECKED","CHECKED"}){Button c=btn(f,false);c.setTextSize(9);c.setPadding(d(4),0,d(4),0);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(0,-1,1);if(!f.equals("ALL"))cp.leftMargin=d(4);filters.addView(c,cp);c.setOnClickListener(v->{filter=f;drawFeed();});}
    sort=new Spinner(this);sort.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Soonest first","Latest first","Most seats","Lowest price"}));
    LinearLayout.LayoutParams so=new LinearLayout.LayoutParams(-1,d(42));so.topMargin=d(6);root.addView(sort,so);sort.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){drawFeed();}public void onNothingSelected(android.widget.AdapterView<?> p){}});
    count=txt("0 SHOWS",10,MUTED,true);LinearLayout.LayoutParams cn=new LinearLayout.LayoutParams(-1,-2);cn.topMargin=d(13);root.addView(count,cn);
    feed=col();LinearLayout.LayoutParams fl=new LinearLayout.LayoutParams(-1,-2);fl.topMargin=d(8);root.addView(feed,fl);
    TextView alert=txt("ALERT SETTINGS",11,LIME,true);LinearLayout.LayoutParams al=new LinearLayout.LayoutParams(-1,-2);al.topMargin=d(25);root.addView(alert,al);
    root.addView(txt("Android alerts work without Telegram. Checked shows are permanently muted.",11,MUTED,false));
    token=edit("Telegram bot token",true);chat=edit("Telegram chat ID",false);token.setText(prefs.getString("telegram_token",""));chat.setText(prefs.getString("telegram_chat",""));
    LinearLayout.LayoutParams ep=new LinearLayout.LayoutParams(-1,d(45));ep.topMargin=d(9);root.addView(token,ep);LinearLayout.LayoutParams ep2=new LinearLayout.LayoutParams(-1,d(45));ep2.topMargin=d(6);root.addView(chat,ep2);
    Button save=btn("SAVE SETTINGS",false);LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,d(42));sp.topMargin=d(7);root.addView(save,sp);save.setOnClickListener(v->save());
    TextView note=txt("Read-only watcher. No seat holds, bookings, checkout or payments. Set battery use to Unrestricted for background monitoring.",10,0xFF718077,false);LinearLayout.LayoutParams np=new LinearLayout.LayoutParams(-1,-2);np.topMargin=d(14);root.addView(note,np);
    setContentView(sc);search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int b,int c){drawFeed();}public void afterTextChanged(Editable e){}});
  }
  void service(String action){Intent i=new Intent(this,SeatMonitorService.class).setAction(action);if(SeatMonitorService.STOP.equals(action))startService(i);else if(Build.VERSION.SDK_INT>=26)startForegroundService(i);else startService(i);}
  void save(){prefs.edit().putString("telegram_token",token.getText().toString().trim()).putString("telegram_chat",chat.getText().toString().trim()).apply();try{((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(chat.getWindowToken(),0);}catch(Exception ignored){}}
  void render(){live.setText(prefs.getBoolean("monitor_running",false)?"● MONITORING":"● NOT MONITORING");live.setTextColor(prefs.getBoolean("monitor_running",false)?LIME:MUTED);status.setText(prefs.getString("last_status","Waiting for first successful scan."));String t=prefs.getString("last_scan","");updated.setText(t.isEmpty()?"NO SCAN YET":"UPDATED "+t);try{shows=new JSONArray(prefs.getString("last_shows","[]"));}catch(Exception e){shows=new JSONArray();}drawFeed();}
  void drawFeed(){
    if(feed==null)return;feed.removeAllViews();List<JSONObject> list=new ArrayList<>();Set<String> checked=prefs.getStringSet("checked_show_ids",new HashSet<>());String q=search==null?"":search.getText().toString().toLowerCase(Locale.ROOT).trim();
    for(int i=0;i<shows.length();i++){JSONObject s=shows.optJSONObject(i);if(s==null)continue;String id=s.optString("id","");boolean ck=checked.contains(id);int avail=s.optInt("available_count",0);
      if(filter.equals("AVAILABLE")&&avail==0||filter.equals("CHECKED")&&!ck||filter.equals("UNCHECKED")&&ck)continue;
      String hay=(s.optString("date","")+" "+s.optString("time","")+" "+s.optString("hall","")+" "+s.optString("format","")+" "+s.optString("search_text","")).toLowerCase(Locale.ROOT);if(!q.isEmpty()&&!hay.contains(q))continue;list.add(s);}
    int order=sort==null?0:sort.getSelectedItemPosition();
    if(order==1)list.sort((a,b)->key(b).compareTo(key(a)));else if(order==2)list.sort((a,b)->Integer.compare(b.optInt("available_count",0),a.optInt("available_count",0)));else if(order==3)list.sort((a,b)->Double.compare(price(a),price(b)));else list.sort((a,b)->key(a).compareTo(key(b)));
    count.setText(list.size()+" SHOW"+(list.size()==1?"":"S")+" · "+checked.size()+" CHECKED");
    if(list.isEmpty()){TextView e=txt("No matching shows yet. Try another filter or check again later.",12,MUTED,false);e.setGravity(17);e.setPadding(d(18),d(26),d(18),d(26));e.setBackground(round(PANEL,12));feed.addView(e);return;}
    for(JSONObject s:list)feed.addView(card(s,checked.contains(s.optString("id",""))));
  }
  String key(JSONObject s){return s.optString("date","")+s.optString("time","");}
  double price(JSONObject s){JSONArray a=s.optJSONArray("seats");double p=Double.MAX_VALUE;if(a!=null)for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x!=null&&x.optDouble("price_value",0)>0)p=Math.min(p,x.optDouble("price_value"));}return p;}
  View card(JSONObject s,boolean checked){
    LinearLayout c=col();c.setPadding(d(12),d(12),d(12),d(12));c.setBackground(round(PANEL,12));LinearLayout.LayoutParams cpar=new LinearLayout.LayoutParams(-1,-2);cpar.bottomMargin=d(10);c.setLayoutParams(cpar);
    LinearLayout h=row();h.setGravity(Gravity.CENTER_VERTICAL);c.addView(h);TextView badge=txt(checked?"CHECKED":"SHOW LISTING",9,checked?MUTED:LIME,true);badge.setPadding(d(7),d(5),d(7),d(5));badge.setBackground(round(checked?0xFF252D27:0x2231E17A,8));h.addView(badge);View gap=new View(this);h.addView(gap,new LinearLayout.LayoutParams(0,1,1));TextView format=txt(s.optString("format","FORMAT TBA").toUpperCase(Locale.ROOT),9,TXT,true);format.setPadding(d(7),d(5),d(7),d(5));format.setBackground(round(PANEL2,6));h.addView(format);
    TextView time=txt(s.optString("time","Time TBA"),24,TXT,true);LinearLayout.LayoutParams tm=new LinearLayout.LayoutParams(-1,-2);tm.topMargin=d(8);c.addView(time,tm);c.addView(txt(s.optString("date","Date TBA")+"  ·  "+s.optString("hall","Hall TBA"),12,MUTED,false));
    LinearLayout m=row();m.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams mm=new LinearLayout.LayoutParams(-1,-2);mm.topMargin=d(9);c.addView(m,mm);m.addView(txt(s.optInt("available_count",0)+" AVAILABLE",10,LIME,true));View gap2=new View(this);m.addView(gap2,new LinearLayout.LayoutParams(0,1,1));m.addView(txt(s.optString("price_summary","Price unavailable"),11,TXT,true));
    View line=new View(this);line.setBackgroundColor(LINE);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,d(1));lp.topMargin=d(10);lp.bottomMargin=d(9);c.addView(line,lp);
    c.addView(txt("HALL SEAT MAP",10,MUTED,true));JSONArray seats=s.optJSONArray("seats");if(seats!=null&&seats.length()>0){SeatMap map=new SeatMap(this,seats);LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,d(180));mp.topMargin=d(5);c.addView(map,mp);}else{TextView no=txt("Seat map not supplied by ticket provider.",10,MUTED,false);no.setPadding(0,d(12),0,d(12));c.addView(no);}
    LinearLayout legend=row();legend.setGravity(Gravity.CENTER_VERTICAL);legend.addView(swatch(0xFFFFD15C));legend.addView(txt(" Gold",9,MUTED,false));legend.addView(space(d(7)));legend.addView(swatch(0xFFB8C4CE));legend.addView(txt(" Silver",9,MUTED,false));legend.addView(space(d(7)));legend.addView(swatch(0xFFC98A54));legend.addView(txt(" Bronze",9,MUTED,false));legend.addView(space(d(7)));legend.addView(txt("●",10,TXT,true));legend.addView(txt(" Occupied",9,MUTED,false));c.addView(legend);
    LinearLayout foot=row();foot.setGravity(Gravity.CENTER_VERTICAL);LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(-1,d(39));fp.topMargin=d(8);c.addView(foot,fp);TextView seatInfo=txt(s.optString("seat_summary","Availability provided by ticket API"),9,MUTED,false);foot.addView(seatInfo,new LinearLayout.LayoutParams(0,-2,1));Button seen=btn(checked?"CHECKED ✓":"MARK CHECKED",false);seen.setTextSize(9);foot.addView(seen);seen.setEnabled(!checked);seen.setOnClickListener(v->{Set<String> set=new HashSet<>(prefs.getStringSet("checked_show_ids",new HashSet<>()));set.add(s.optString("id",""));prefs.edit().putStringSet("checked_show_ids",set).apply();drawFeed();});return c;
  }
  View swatch(int color){View v=new View(this);v.setBackground(round(color,3));v.setLayoutParams(new LinearLayout.LayoutParams(d(7),d(7)));return v;}
  View space(int w){View v=new View(this);v.setLayoutParams(new LinearLayout.LayoutParams(w,1));return v;}
  LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;} LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);return l;}
  TextView txt(String s,int z,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(z);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
  EditText edit(String hint,boolean pass){EditText e=new EditText(this);e.setSingleLine(true);e.setTextSize(13);e.setHint(hint);e.setHintTextColor(MUTED);e.setTextColor(TXT);e.setPadding(d(12),0,d(12),0);e.setBackground(round(PANEL2,8));e.setInputType(pass?129:2);return e;}
  Button btn(String label,boolean primary){Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setTextSize(11);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setTextColor(primary?BG:TXT);b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(primary?LIME:0xFF29332B));return b;}
  GradientDrawable round(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(d(radius));return d;}
  GradientDrawable grad(int[] colors,int radius){GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,colors);d.setCornerRadius(d(radius));d.setStroke(d(1),LINE);return d;}
  int d(int x){return (int)(x*getResources().getDisplayMetrics().density+.5f);}
  public void onResume(){super.onResume();handler.post(tick);}public void onPause(){super.onPause();handler.removeCallbacks(tick);}

  class SeatMap extends View{
    JSONArray data;Paint p=new Paint(3);RectF r=new RectF();SeatMap(Context c,JSONArray a){super(c);data=a;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
    protected void onDraw(Canvas cv){super.onDraw(cv);float w=getWidth(),h=getHeight();p.setStyle(Paint.Style.FILL);p.setColor(0xFF0D120E);cv.drawRoundRect(0,0,w,h,d(9),d(9),p);
      p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(1));p.setColor(0xFF687469);r.set(w*.25f,d(5),w*.75f,d(21));cv.drawRoundRect(r,d(6),d(6),p);p.setStyle(Paint.Style.FILL);p.setColor(MUTED);p.setTextSize(d(8));p.setTextAlign(Paint.Align.CENTER);cv.drawText("SCREEN",w/2,d(16),p);
      Map<String,JSONObject> cells=new HashMap<>();int rows=0,cols=0;
      for(int i=0;i<data.length();i++){JSONObject s=data.optJSONObject(i);if(s==null)continue;String rn=s.optString("row","A");int ri=s.optInt("row_index",-1),ci=s.optInt("column_index",-1);if(ri<0)ri=rowIndex(rn);if(ci<0)ci=s.optInt("column",s.optInt("number",i%12+1))-1;ri=Math.max(0,ri);ci=Math.max(0,ci);rows=Math.max(rows,ri+1);cols=Math.max(cols,ci+1);cells.put(ri+":"+ci,s);}
      if(rows==0||cols==0){p.setColor(MUTED);p.setTextSize(d(9));cv.drawText("Seat coordinates unavailable",w/2,h/2,p);return;}
      float left=d(22),top=d(29),cw=(w-left-d(8))/cols,ch=(h-top-d(6))/rows,sw=Math.min(d(16),cw*.7f),sh=Math.min(d(13),ch*.65f);
      for(int ri=0;ri<rows;ri++){p.setTextAlign(Paint.Align.RIGHT);p.setColor(MUTED);p.setTextSize(d(8));cv.drawText(rowLabel(ri),left-d(5),top+(ri+.65f)*ch,p);
        for(int ci=0;ci<cols;ci++){JSONObject s=cells.get(ri+":"+ci);if(s==null)continue;float x=left+(ci+.5f)*cw,y=top+(ri+.5f)*ch;r.set(x-sw/2,y-sh/2,x+sw/2,y+sh/2);boolean free=s.optBoolean("available",false);
          if(free){String tier=s.optString("tier","other");int col=tier.equals("gold")?0xFFFFD15C:tier.equals("silver")?0xFFB8C4CE:tier.equals("bronze")?0xFFC98A54:0xFF728477;p.setColor(col);cv.drawRoundRect(r,d(3),d(3),p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(d(1.3f));p.setColor(LIME);cv.drawRoundRect(r,d(3),d(3),p);p.setStyle(Paint.Style.FILL);}
          else{p.setColor(0xFF222925);cv.drawRoundRect(r,d(3),d(3),p);p.setColor(0xFFE1E7E1);cv.drawCircle(x,y-sh*.16f,Math.max(d(2),sw*.13f),p);r.set(x-sw*.2f,y-sh*.04f,x+sw*.2f,y+sh*.32f);cv.drawRoundRect(r,d(3),d(3),p);}
        }
      }
    }
    int rowIndex(String s){int n=0;for(char c:s.toUpperCase(Locale.ROOT).toCharArray())if(c>='A'&&c<='Z')n=n*26+c-'A'+1;return Math.max(0,n-1);}
    String rowLabel(int n){StringBuilder b=new StringBuilder();n++;while(n>0){n--;b.insert(0,(char)('A'+n%26));n/=26;}return b.toString();}
  }
}
