package com.seatwatch.sonysquare;

import android.content.Context;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;

final class StarApi {
  static final String API="https://api.kichole.com";
  // The tenant value is inherited from the earlier prototype and must be validated against live catalogue responses.
  static final String ORG="0ab00001-0000-0000-0000-000000000001";
  static final String UA="Mozilla/5.0 (Linux; Android 13; Mobile) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36";
  static ScanResult scan(Context ctx)throws Exception {
    JSONArray movies=array(get(API+"/catalog/api/movies?listing=active&orgId="+enc(ORG)),"movies","items");
    JSONArray venues=array(get(API+"/catalog/api/venues?orgId="+enc(ORG)),"venues","items");
    JSONObject movie=null,venue=null;
    for(int i=0;i<movies.length();i++){JSONObject x=movies.optJSONObject(i);if(x!=null&&norm(local(x.opt("title"))+" "+x.optString("slug","")).contains("avengersdoomsday")){movie=x;break;}}
    if(movie==null)throw new Exception("Avengers: Doomsday is not in the active movie catalogue.");
    for(int i=0;i<venues.length();i++){JSONObject x=venues.optJSONObject(i);if(x!=null&&norm(local(x.opt("name"))+" "+x.optString("slug","")+" "+x.optString("shortCode","")).contains("sonysquare")){venue=x;break;}}
    if(venue==null)throw new Exception("Sony Square was not found in the venue catalogue.");
    String movieId=movie.optString("id",""),venueId=venue.optString("id","");
    JSONArray halls=array(get(API+"/catalog/api/halls?venueId="+enc(venueId)),"halls","items");
    Map<String,String> hallNames=new HashMap<>();
    for(int i=0;i<halls.length();i++){JSONObject h=halls.optJSONObject(i);if(h!=null)hallNames.put(h.optString("id",""),local(h.opt("name")));}
    JSONArray apiShows=array(get(API+"/inventory/api/shows?orgId="+enc(ORG)+"&movieId="+enc(movieId)),"shows","items");
    ScanResult out=new ScanResult();out.summary="Checked "+apiShows.length()+" show listing(s) at Sony Square";
    boolean complete=true;
    for(int i=0;i<apiShows.length();i++){
      JSONObject raw=apiShows.optJSONObject(i);if(raw==null)continue;
      if(!venueId.equals(raw.optString("venueId","")))continue;
      String status=norm(raw.optString("status",""));
      if(status.contains("cancel")||status.contains("expired")||status.equals("inactive")||status.equals("deleted")||status.equals("closed"))continue;
      String date=first(raw,"date","showDate","startDate"),time=first(raw,"time","showTime","startTime");
      if(isPast(date,time))continue;
      String id=first(raw,"id","showId");if(id.isEmpty()){complete=false;continue;}
      try{
        JSONObject availability=get(API+"/inventory/api/shows/"+enc(id)+"/availability");
        JSONArray seats=findSeats(availability);
        if(seats==null){complete=false;out.warnings.add(date+" "+time+" seat map unavailable");continue;}
        JSONObject card=new JSONObject();card.put("id",id);card.put("date",date);card.put("time",time);
        String hall=first(raw,"hallName","screenName");
        if(hall.isEmpty())hall=hallNames.getOrDefault(first(raw,"hallId","screenId"),"Hall");
        String format=first(raw,"format","screenType","movieFormat","experience");
        card.put("hall",hall);card.put("format",format.isEmpty()?"Format not specified":format);
        JSONArray seatList=new JSONArray();Map<String,Double> categories=new LinkedHashMap<>();int available=0,occupied=0;
        int maxRow=0,maxCol=0;
        for(int j=0;j<seats.length();j++){
          JSONObject src=seats.optJSONObject(j);if(src==null)continue;
          JSONObject seat=new JSONObject();
          String state=norm(first(src,"status","seatStatus","availability","bookingStatus"));
          boolean free=state.equals("available")||state.equals("free")||state.equals("open")||state.equals("vacant")||state.equals("onsale");
          String label=first(src,"label","seatLabel","name","number");
          String row=first(src,"row","rowLabel","rowName");String col=first(src,"column","columnLabel","seatNumber");
          if(label.isEmpty())label=(row.isEmpty()?"":row)+col;
          String sid=first(src,"seatId","id","_id");if(sid.isEmpty())sid=label;
          if(sid.isEmpty())continue;
          String category=first(src,"category","seatCategory","seatType","section","class","priceCategory");
          String priceText="";double amount=number(src,"price","unitPrice","amount","ticketPrice");
          if(amount<=0)amount=categoryPrice(raw,category);
          if(amount>0){priceText="৳"+money(amount);categories.put(category,amount);}
          String tier=tier(category,first(src,"tier","grade","categoryName"),amount);
          int ri=firstInt(src,-1,"rowIndex","row_index");if(ri<0)ri=rowIndex(row);
          int ci=firstInt(src,-1,"columnIndex","column_index","colIndex");if(ci<0)ci=parseCol(col,label,j);
          ri=Math.max(0,ri);ci=Math.max(0,ci);maxRow=Math.max(maxRow,ri+1);maxCol=Math.max(maxCol,ci+1);
          seat.put("id",sid);seat.put("label",label.isEmpty()?sid:label);seat.put("row",row);seat.put("column",ci+1);
          seat.put("row_index",ri);seat.put("column_index",ci);seat.put("available",free);seat.put("status",state);
          seat.put("category",category);seat.put("tier",tier);seat.put("price",priceText);seat.put("price_value",amount);
          seatList.put(seat);
          if(free){available++;out.currentSeatKeys.add(id+"|"+sid);}else occupied++;
        }
        card.put("seats",seatList);card.put("available_count",available);card.put("occupied_count",occupied);
        String summary="";if(available>0)summary=available+" available · "+occupied+" occupied";else summary=occupied+" occupied · no open seats";
        card.put("seat_summary",summary);card.put("search_text",date+" "+time+" "+hall+" "+format);
        card.put("price_summary",priceSummary(categories,seatList));
        out.showsJson.put(card);out.currentShowIds.add(id);
      }catch(Exception e){complete=false;out.warnings.add(date+" "+time+": "+e.getMessage());}
    }
    out.completeInventory=complete;out.summary+=" · "+out.showsJson.length()+" future show(s)";
    return out;
  }
  static String priceSummary(Map<String,Double> cats,JSONArray seats){
    double min=Double.MAX_VALUE,max=0;
    for(int i=0;i<seats.length();i++){JSONObject x=seats.optJSONObject(i);if(x==null)continue;double n=x.optDouble("price_value",0);if(n>0){min=Math.min(min,n);max=Math.max(max,n);}}
    if(min==Double.MAX_VALUE)return "Price not listed";
    if(Math.abs(max-min)<0.001)return "From ৳"+money(min);
    return "৳"+money(min)+"–৳"+money(max);
  }
  static String tier(String cat,String given,double price){
    String n=norm(cat+" "+given);
    if(n.contains("gold")||n.contains("platinum")||n.contains("vip")||n.contains("premium")||n.contains("recliner")||n.contains("royal"))return "gold";
    if(n.contains("silver")||n.contains("deluxe")||n.contains("executive"))return "silver";
    if(n.contains("bronze")||n.contains("economy")||n.contains("standard")||n.contains("regular"))return "bronze";
    return "other";
  }
  static double categoryPrice(JSONObject show,String cat){
    JSONArray p=show.optJSONArray("pricing");if(p==null)return 0;
    for(int i=0;i<p.length();i++){JSONObject x=p.optJSONObject(i);if(x!=null&&norm(first(x,"category","name","seatType")).equals(norm(cat)))return number(x,"price","unitPrice","amount");}
    return 0;
  }
  static JSONArray findSeats(JSONObject o){
    JSONArray a=o.optJSONArray("seats");if(a!=null)return a;
    JSONObject d=o.optJSONObject("data");if(d!=null){a=d.optJSONArray("seats");if(a!=null)return a;JSONObject m=d.optJSONObject("seatMap");if(m!=null){a=m.optJSONArray("seats");if(a!=null)return a;}}
    JSONObject m=o.optJSONObject("seatMap");if(m!=null){a=m.optJSONArray("seats");if(a!=null)return a;}
    return null;
  }
  static JSONObject get(String url)throws Exception{
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestMethod("GET");c.setConnectTimeout(12000);c.setReadTimeout(18000);
    c.setRequestProperty("Accept","application/json");c.setRequestProperty("Origin","https://starcineplex.com");c.setRequestProperty("Referer","https://starcineplex.com/");c.setRequestProperty("User-Agent",UA);c.setRequestProperty("Cache-Control","no-cache");
    int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();ByteArrayOutputStream out=new ByteArrayOutputStream();
    if(in!=null){byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);in.close();}
    String body=new String(out.toByteArray(),StandardCharsets.UTF_8);c.disconnect();if(code<200||code>=300)throw new Exception("HTTP "+code+" at "+new URL(url).getPath());
    Object v=new JSONTokener(body).nextValue();if(v instanceof JSONObject)return (JSONObject)v;
    if(v instanceof JSONArray)return new JSONObject().put("_root",v);throw new Exception("Empty API response");
  }
  static JSONArray array(JSONObject o,String...keys)throws Exception{
    JSONArray a=o.optJSONArray("_root");if(a!=null)return a;
    for(String k:keys){a=o.optJSONArray(k);if(a!=null)return a;}
    a=o.optJSONArray("data");if(a!=null)return a;
    JSONObject d=o.optJSONObject("data");if(d!=null){for(String k:keys){a=d.optJSONArray(k);if(a!=null)return a;}a=d.optJSONArray("items");if(a!=null)return a;}
    throw new Exception("Unexpected catalogue response");
  }
  static String first(JSONObject o,String...keys){for(String k:keys){Object v=o.opt(k);String s=local(v);if(!s.isEmpty()&&!s.equals("null"))return s;}return "";}
  static String local(Object v){if(v==null||v==JSONObject.NULL)return "";if(v instanceof JSONObject){JSONObject o=(JSONObject)v;String s=o.optString("en","");return s.isEmpty()?o.optString("bn",""):s;}return String.valueOf(v);}
  static double number(JSONObject o,String...keys){for(String k:keys){Object v=o.opt(k);if(v instanceof Number)return ((Number)v).doubleValue();try{if(v!=null)return Double.parseDouble(String.valueOf(v).replaceAll("[^0-9.]",""));}catch(Exception ignored){}}return 0;}
  static int firstInt(JSONObject o,int def,String...keys){for(String k:keys)if(o.has(k)){Object v=o.opt(k);if(v instanceof Number)return ((Number)v).intValue();try{return Integer.parseInt(String.valueOf(v));}catch(Exception ignored){}}return def;}
  static int parseCol(String col,String label,int fallback){String s=col.isEmpty()?label:col;String digits=s.replaceAll("[^0-9]","");try{return Math.max(0,Integer.parseInt(digits)-1);}catch(Exception e){return Math.max(0,fallback%16);}}
  static int rowIndex(String s){if(s==null||s.isEmpty())return 0;int n=0;for(char c:s.toUpperCase(Locale.ROOT).toCharArray())if(c>='A'&&c<='Z')n=n*26+c-'A'+1;return Math.max(0,n-1);}
  static boolean isPast(String date,String time){try{if(date.isEmpty()||time.isEmpty())return false;String t=time.length()==5?time+":00":time;return LocalDateTime.parse(date+"T"+t).isBefore(LocalDateTime.now(ZoneId.of("Asia/Dhaka")));}catch(Exception e){return false;}}
  static String norm(String s){return s==null?"":s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");}
  static String enc(String s)throws Exception{return URLEncoder.encode(s,StandardCharsets.UTF_8.name());}
  static String money(double n){return String.format(Locale.US,n==Math.floor(n)?"%.0f":"%.2f",n>2000?n/100.0:n);}
  static void postJson(String url,JSONObject p)throws Exception{
    HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();c.setRequestMethod("POST");c.setDoOutput(true);c.setConnectTimeout(10000);c.setReadTimeout(12000);c.setRequestProperty("Content-Type","application/json; charset=utf-8");
    try(OutputStream o=c.getOutputStream()){o.write(p.toString().getBytes(StandardCharsets.UTF_8));}int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();if(in!=null)in.close();c.disconnect();if(code<200||code>=300)throw new Exception("Telegram HTTP "+code);
  }
}
class ScanResult{
  String summary="",alertMessage="";boolean completeInventory=false;
  final JSONArray showsJson=new JSONArray();final Set<String>currentShowIds=new HashSet<>(),currentSeatKeys=new HashSet<>(),newEvents=new LinkedHashSet<>(),warnings=new LinkedHashSet<>();
}
