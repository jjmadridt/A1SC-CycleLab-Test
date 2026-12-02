package com.a1sc.move;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.location.Location;
import org.json.*;

/** App-private durable journal. Never discard fixes before History confirms a save. */
final class RideStore extends SQLiteOpenHelper {
 private static RideStore instance;
 static synchronized RideStore get(Context c) { if(instance==null) instance=new RideStore(c.getApplicationContext()); return instance; }
 private RideStore(Context c){super(c,"move-native-journal.db",null,1);}
 @Override public void onCreate(SQLiteDatabase d){
  d.execSQL("CREATE TABLE ride (id TEXT PRIMARY KEY, start INTEGER NOT NULL, state TEXT NOT NULL, end INTEGER NOT NULL DEFAULT 0)");
  d.execSQL("CREATE TABLE event (seq INTEGER PRIMARY KEY AUTOINCREMENT, ride TEXT NOT NULL, kind TEXT NOT NULL, payload TEXT NOT NULL)");
  d.execSQL("CREATE INDEX ride_event ON event(ride,seq)");
 }
 @Override public void onUpgrade(SQLiteDatabase d,int old,int next){throw new IllegalStateException("Unsupported journal migration");}
 synchronized JSONObject active(){
  try(Cursor c=getReadableDatabase().rawQuery("SELECT id,start,state,end FROM ride LIMIT 1",null)){
   if(!c.moveToFirst())return null;
   JSONObject j=new JSONObject();j.put("id",c.getString(0));j.put("start",c.getLong(1));j.put("state",c.getString(2));j.put("end",c.getLong(3));return j;
  }catch(JSONException e){throw new IllegalStateException(e);}
 }
 synchronized void begin(String id,long start){
  if(active()!=null)throw new IllegalStateException("Existing ride");
  ContentValues v=new ContentValues();v.put("id",id);v.put("start",start);v.put("state","riding");getWritableDatabase().insertOrThrow("ride",null,v);
 }
 private void event(SQLiteDatabase d,String id,String kind,String payload){
  ContentValues v=new ContentValues();v.put("ride",id);v.put("kind",kind);v.put("payload",payload);d.insertOrThrow("event",null,v);
 }
 synchronized void transition(String id,String next){
  JSONObject j=active();if(j==null||!id.equals(j.optString("id")))throw new IllegalStateException("Ride mismatch");
  String prev=j.optString("state");if(prev.equals(next))return;
  if(prev.equals("finished"))throw new IllegalStateException("Already finished");
  SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
  try{
   long now=System.currentTimeMillis();ContentValues v=new ContentValues();v.put("state",next);if(next.equals("finished"))v.put("end",Math.max(now,j.optLong("start")));
   event(d,id,next,"{}");d.update("ride",v,"id=?",new String[]{id});d.setTransactionSuccessful();
  }finally{d.endTransaction();}
 }
 synchronized void fix(String id,Location loc){
  JSONObject j=active();if(j==null||!id.equals(j.optString("id"))||!"riding".equals(j.optString("state"))||loc.getTime()<j.optLong("start"))return;
  try{
   JSONObject c=new JSONObject();c.put("latitude",loc.getLatitude());c.put("longitude",loc.getLongitude());c.put("accuracy",loc.hasAccuracy()?loc.getAccuracy():JSONObject.NULL);c.put("speed",loc.hasSpeed()?loc.getSpeed():JSONObject.NULL);c.put("altitude",loc.hasAltitude()?loc.getAltitude():JSONObject.NULL);c.put("altitudeAccuracy",loc.hasVerticalAccuracy()?loc.getVerticalAccuracyMeters():JSONObject.NULL);
   JSONObject p=new JSONObject();p.put("timestamp",loc.getTime());p.put("coords",c);event(getWritableDatabase(),id,"fix",p.toString());
  }catch(JSONException e){throw new IllegalStateException(e);}
 }
 synchronized JSONArray events(String id,long after){
  JSONArray a=new JSONArray();try(Cursor c=getReadableDatabase().rawQuery("SELECT seq,kind,payload FROM event WHERE ride=? AND seq>? ORDER BY seq LIMIT 500",new String[]{id,Long.toString(after)})){
   while(c.moveToNext()){JSONObject j=new JSONObject();j.put("seq",c.getLong(0));j.put("kind",c.getString(1));j.put("payload",new JSONObject(c.getString(2)));a.put(j);}return a;
  }catch(JSONException e){throw new IllegalStateException(e);}
 }
 synchronized void acknowledge(String id){
  JSONObject j=active();if(j==null)return;if(!id.equals(j.optString("id"))||!"finished".equals(j.optString("state")))throw new IllegalStateException("Cannot clear active ride");
  SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.delete("event","ride=?",new String[]{id});d.delete("ride","id=?",new String[]{id});d.setTransactionSuccessful();}finally{d.endTransaction();}
 }
}
