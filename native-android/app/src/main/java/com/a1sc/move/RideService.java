package com.a1sc.move;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.location.*;
import android.os.*;
import org.json.JSONObject;

/** GPS runs here, not in the Activity/WebView. No network provider or internet permission. */
public final class RideService extends Service implements LocationListener {
 static volatile String health="idle";
 private LocationManager gps; private PowerManager.WakeLock cpu; private Handler handler;
 private boolean subscribed; private long lastCallback, lastAttempt; private String currentId="";
 private final Runnable tick=new Runnable(){public void run(){refresh();if(handler!=null)handler.postDelayed(this,5000);}};
 @Override public void onCreate(){super.onCreate();gps=(LocationManager)getSystemService(LOCATION_SERVICE);handler=new Handler(Looper.getMainLooper());
  NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("move_ride","MOVE ride recording",NotificationManager.IMPORTANCE_LOW));
 }
 private Notification notification(){
  PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  return new Notification.Builder(this,"move_ride").setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle("MOVE · GPS").setContentText("Ride session active / Rodada activa").setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).build();
 }
 @Override public int onStartCommand(Intent i,int flags,int startId){
  try{JSONObject j=RideStore.get(this).active();if(j==null||"finished".equals(j.optString("state"))){stopSelf();return START_NOT_STICKY;}
   startForeground(41,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
   if(cpu==null){cpu=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"MOVE:rideGPS");cpu.setReferenceCounted(false);}if(!cpu.isHeld())cpu.acquire();
   handler.removeCallbacks(tick);refresh();handler.postDelayed(tick,5000);return START_STICKY;
  }catch(Exception e){health="service_error";stopSelf();return START_NOT_STICKY;}
 }
 private void unsubscribe(){if(subscribed){try{gps.removeUpdates(this);}catch(Exception ignored){}subscribed=false;}}
 private void refresh(){
  try{JSONObject j=RideStore.get(this).active();if(j==null||"finished".equals(j.optString("state"))){stopSelf();return;}
   if(!currentId.equals(j.optString("id"))){unsubscribe();currentId=j.optString("id");lastCallback=0;lastAttempt=0;}
   if(!"riding".equals(j.optString("state"))){unsubscribe();health="paused";return;}
   if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=android.content.pm.PackageManager.PERMISSION_GRANTED){unsubscribe();health="permission";return;}
   if(!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)){unsubscribe();health="gps_off";return;}
   long now=SystemClock.elapsedRealtime();if(subscribed&&now-Math.max(lastCallback,lastAttempt)>(lastCallback==0?90000:35000)){unsubscribe();}
   if(!subscribed){lastAttempt=now;gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,0f,this,Looper.getMainLooper());subscribed=true;health="searching";}
  }catch(Exception e){unsubscribe();health="service_error";}
 }
 @Override public void onLocationChanged(Location loc){
  lastCallback=SystemClock.elapsedRealtime();long age=SystemClock.elapsedRealtimeNanos()-loc.getElapsedRealtimeNanos();if(age<0||age>10_000_000_000L)return;
  try{RideStore.get(this).fix(currentId,loc);health="tracking";}catch(Exception e){health="storage_error";}
 }
 @Override public void onProviderDisabled(String provider){health="gps_off";}
 @Override public void onProviderEnabled(String provider){refresh();}
 @Override public void onStatusChanged(String provider,int status,Bundle extras){}
 @Override public void onDestroy(){if(handler!=null){handler.removeCallbacks(tick);handler=null;}unsubscribe();if(cpu!=null&&cpu.isHeld())cpu.release();health="idle";super.onDestroy();}
 @Override public IBinder onBind(Intent i){return null;}
}
