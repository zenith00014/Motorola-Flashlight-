package com.seatwatch.sonysquare;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

final class StarApi {
    private static final String API="https://api.kichole.com";
    private static final String ORG="0ab00001-0000-0000-0000-000000000001";
    private static final String UA="Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
    static ScanResult scan(Context context)throws Exception{
        JSONArray movies=array(get(API+"/catalog/api/movies?listing=active&orgId="+ORG));
        JSONArray venues=array(get(API+"/catalog/api/venues?orgId="+ORG));
        JSONObject movie=null;
        for(int i=0;i<movies.length();i++){JSONObject m=movies.optJSONObject(i);if(m==null)continue;
            String norm=norm(local(m.opt("title"))+" "+m.optString("slug",""));
            if(norm.contains("avengersdoomsday")){movie=m;break;}}
        if(movie==null)throw new Exception("Avengers: Doomsday is not in the active movie catalogue yet.");
        String movieId=movie.optString("id","");if(movieId.isEmpty())throw new Exception("Movie record has no ID.");
        String movieTitle=local(movie.opt("title"));
        JSONObject venue=null;
        for(int i=0;i<venues.length();i++){JSONObject v=venues.optJSONObject(i);if(v==null)continue;
            String n=norm(local(v.opt("name"))+" "+v.optString("slug","")+" "+v.optString("shortCode",""));
            if(n.contains("sonysquare")){venue=v;break;}}
        if(venue==null)throw new Exception("Sony Square is not in the venue catalogue.");
        String venueId=venue.optString("id","");String venueName=local(venue.opt("name"));
        JSONArray halls=array(get(API+"/catalog/api/halls?venueId="+enc(venueId)));
        Map<String,String> hallNames=new HashMap<>();
        for(int i=0;i<halls.length();i++){JSONObject h=halls.optJSONObject(i);if(h!=null)hallNames.put(h.optString("id",""),local(h.opt("name")));}
        JSONArray allShows=array(get(API+"/inventory/api/shows?orgId="+ORG+"&movieId="+enc(movieId)));
        List<JSONObject> matches=new ArrayList<>();
        for(int i=0;i<allShows.length();i++){JSONObject s=allShows.optJSONObject(i);if(s==null||!venueId.equals(s.optString("venueId","")))continue;
            String state=s.optString("status","").toLowerCase(Locale.ROOT);
            if(!(state.isEmpty()||state.equals("selling")||state.equals("onsale")||state.equals("on_sale")))continue;
            if(past(s.optString("date",""),s.optString("time","")))continue;matches.add(s);}
        ScanResult result=new ScanResult();result.venue=venueName;result.movie=movieTitle;
        Set<String> current=new HashSet<>();boolean complete=true;
        for(JSONObject show:matches){String id=show.optString("id","");if(id.isEmpty()){complete=false;continue;}
            try{
                JSONObject avail=get(API+"/inventory/api/shows/"+enc(id)+"/availability");
                JSONArray seats=avail.optJSONArray("seats");if(seats==null){complete=false;continue;}
                ShowSeats info=new ShowSeats();info.id=id;info.date=show.optString("date","");info.time=show.optString("time","");
                info.format=show.optString("format","");info.hall=hallNames.getOrDefault(show.optString("hallId",""),show.optString("hallName","Hall"));
                Map<String,String> prices=prices(show);
                for(int j=0;j<seats.length();j++){JSONObject seat=seats.optJSONObject(j);if(seat==null)continue;
                    String state=seat.optString("status",seat.optString("seatStatus","")).toLowerCase(Locale.ROOT).replace("_","").replace("-","").replace(" ","");
                    if(!(state.equals("available")||state.equals("free")))continue;
                    SeatInfo x=new SeatInfo();x.id=seat.optString("seatId",seat.optString("id",seat.optString("label","")));
                    x.label=seat.optString("label","");x.row=seat.optString("row","");if(x.label.isEmpty())x.label=x.row+seat.optString("column","");
                    if(x.id.isEmpty())x.id=x.label;if(x.id.isEmpty())continue;x.category=seat.optString("category","");
                    x.price=seat.has("price")?money(seat.opt("price")):prices.getOrDefault(norm(x.category),"");
                    info.available.add(x);current.add(id+"|"+x.id);
                }
                result.shows.add(info);
            }catch(Exception e){complete=false;result.warnings.add(show.optString("date","")+" "+show.optString("time","")+": "+e.getMessage());}
        }
        result.completeInventory=complete;result.currentOpen.addAll(current);result.summary="Checked "+result.shows.size()+" show(s) at "+venueName;
        SharedPreferences p=context.getSharedPreferences("seat_watch_prefs",Context.MODE_PRIVATE);
        Set<String> before=new HashSet<>(p.getStringSet("open_seat_keys",new HashSet<>()));
        result.firstBaseline=!p.getBoolean("has_baseline",false);
        if(complete&&!result.firstBaseline)for(String key:current)if(!before.contains(key))result.newlyAvailable.add(key);
        return result;
    }
    static void postJson(String url,JSONObject payload)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestMethod("POST");c.setDoOutput(true);
        c.setConnectTimeout(10000);c.setReadTimeout(12000);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
        try(OutputStream os=c.getOutputStream()){os.write(payload.toString().getBytes(StandardCharsets.UTF_8));}
        int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();if(in!=null)in.close();c.disconnect();
        if(code<200||code>=300)throw new Exception("Telegram HTTP "+code);
    }
    private static JSONObject get(String url)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestMethod("GET");c.setConnectTimeout(12000);c.setReadTimeout(15000);
        c.setRequestProperty("Accept","application/json");c.setRequestProperty("Origin","https://starcineplex.com");
        c.setRequestProperty("Referer","https://starcineplex.com/");c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Cache-Control","no-cache");
        int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();
        if(in!=null){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);in.close();}String text=new String(out.toByteArray(),StandardCharsets.UTF_8);c.disconnect();
        if(code<200||code>=300)throw new Exception("HTTP "+code+" from "+new URL(url).getPath());
        Object value=new JSONTokener(text).nextValue();if(value instanceof JSONObject)return (JSONObject)value;
        if(value instanceof JSONArray)return new JSONObject().put("_array",(JSONArray)value);throw new Exception("Empty API response.");
    }
    private static JSONArray array(JSONObject o)throws Exception{
        JSONArray a=o.optJSONArray("_array");if(a!=null)return a;a=o.optJSONArray("data");if(a!=null)return a;
        for(String k:new String[]{"movies","venues","halls","shows","items"}){a=o.optJSONArray(k);if(a!=null)return a;}
        Object d=o.opt("data");if(d instanceof JSONObject){JSONObject x=(JSONObject)d;for(String k:new String[]{"movies","venues","halls","shows","items"}){a=x.optJSONArray(k);if(a!=null)return a;}}
        throw new Exception("Unexpected API response format.");
    }
    private static Map<String,String> prices(JSONObject show){
        Map<String,String> out=new HashMap<>();JSONArray a=show.optJSONArray("pricing");if(a==null)return out;
        for(int i=0;i<a.length();i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;String cat=x.optString("category",x.optString("name",""));
            String p=money(x.has("price")?x.opt("price"):x.opt("unitPrice"));if(!cat.isEmpty()&&!p.isEmpty())out.put(norm(cat),p);}
        return out;
    }
    private static String money(Object value){if(!(value instanceof Number))return "";double n=((Number)value).doubleValue();if(n<=0)return "";double v=n/100.0;return "৳"+(v==Math.floor(v)?String.format(Locale.US,"%.0f",v):String.format(Locale.US,"%.2f",v));}
    private static String local(Object o){if(o instanceof JSONObject){JSONObject j=(JSONObject)o;String en=j.optString("en","");return en.isEmpty()?j.optString("bn",""):en;}return o==null?"":String.valueOf(o);}
    private static String norm(String s){return s==null?"":s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
    private static String enc(String s)throws Exception{return URLEncoder.encode(s,StandardCharsets.UTF_8.name());}
    private static boolean past(String date,String time){
        try{String t=time.length()==5?time+":00":time;LocalDateTime d=LocalDateTime.parse(date+"T"+t);return d.isBefore(LocalDateTime.now(ZoneId.of("Asia/Dhaka")));}catch(Exception e){return false;}
    }
}
class ScanResult{
    String summary="",venue="",movie="";boolean completeInventory=false,firstBaseline=false;
    final List<ShowSeats> shows=new ArrayList<>();final List<String>warnings=new ArrayList<>();
    final Set<String> newlyAvailable=new HashSet<>(),currentOpen=new HashSet<>();
}
class ShowSeats{String id="",date="",time="",hall="",format="";final List<SeatInfo>available=new ArrayList<>();}
class SeatInfo{String id="",label="",row="",category="",price="";}
