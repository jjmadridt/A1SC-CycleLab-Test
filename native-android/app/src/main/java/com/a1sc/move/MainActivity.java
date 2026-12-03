package com.a1sc.move;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.webkit.*;
import android.view.WindowManager;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.graphics.Insets;
import org.json.*;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.BufferedWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

public final class MainActivity extends Activity {
 private WebView web; private RideStore store; private volatile boolean visible=false;
 private long lastServiceRetry=0;
 private static final String PAGE="file:///android_asset/index.html";
 @Override public void onCreate(Bundle b){super.onCreate(b);store=RideStore.get(this);web=new WebView(this);
  // Size the actual WebView viewport to the safe content area, not its internal padding.
  FrameLayout content=new FrameLayout(this);
  content.setBackgroundColor(0xff090b12);
  web.setBackgroundColor(0xff090b12);
  content.addView(web,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
  if(Build.VERSION.SDK_INT>=30){
   getWindow().setDecorFitsSystemWindows(false);
   final int safeTypes=WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout();
   content.setOnApplyWindowInsetsListener((v,insets)->{
    Insets safe=insets.getInsets(safeTypes);
    v.setPadding(safe.left,safe.top,safe.right,safe.bottom);
    // The parent has already reserved these insets. Preserve other types (e.g. IME).
    return new WindowInsets.Builder(insets).setInsets(safeTypes,Insets.NONE).setInsetsIgnoringVisibility(safeTypes,Insets.NONE).build();
   });
  }
  setContentView(content);
  if(Build.VERSION.SDK_INT>=30)content.requestApplyInsets();
  // Only bundled trusted code can execute in this WebView. No remote scripts or pages.
  WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setBlockNetworkLoads(true);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
  web.setWebChromeClient(new WebChromeClient());web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return !PAGE.equals(r.getUrl().toString());}});
  web.addJavascriptInterface(new Bridge(),"MoveNative");web.loadUrl(PAGE);
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==7&&fine()&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},8);}
 private boolean fine(){return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
 private boolean live(JSONObject j){return j!=null&&!"finished".equals(j.optString("state"));}
 private void wake(boolean enabled){runOnUiThread(()->{if(enabled)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);});}
 private void service(){startForegroundService(new Intent(this,RideService.class));}
 @Override protected void onResume(){super.onResume();visible=true;try{JSONObject j=store.active();wake(live(j));if(live(j)&&fine())service();}catch(Exception ignored){}}
 @Override protected void onPause(){visible=false;super.onPause();}
 @Override protected void onDestroy(){if(web!=null){web.removeJavascriptInterface("MoveNative");web.destroy();}super.onDestroy();}
 private String error(Exception e){try{return new JSONObject().put("error",e.getClass().getSimpleName()).toString();}catch(JSONException x){return "{\"error\":\"unknown\"}";}}
 private final class Bridge {
  @JavascriptInterface public boolean permitted(){return fine();}
  @JavascriptInterface public void requestPermission(){runOnUiThread(()->{if(!fine())requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},7);});}
  @JavascriptInterface public String status(){try{JSONObject j=store.active();if(visible&&fine()&&live(j)&&("idle".equals(RideService.health)||"service_error".equals(RideService.health))&&SystemClock.elapsedRealtime()-lastServiceRetry>10000){lastServiceRetry=SystemClock.elapsedRealtime();try{service();}catch(Exception ignored){}}return new JSONObject().put("ride",j==null?JSONObject.NULL:j).put("health",RideService.health).put("permitted",fine()).toString();}catch(Exception e){return error(e);}}
  @JavascriptInterface public String start(String id,long start){try{if(!visible||!fine())throw new IllegalStateException("Permission / visibility");store.begin(id,start);wake(true);service();return "ok";}catch(Exception e){return error(e);}}
  @JavascriptInterface public String events(String id,long seq){try{return store.events(id,seq).toString();}catch(Exception e){return error(e);}}
  @JavascriptInterface public String change(String id,String next){try{if(!next.equals("paused")&&!next.equals("riding")&&!next.equals("finished"))throw new IllegalArgumentException();if(next.equals("riding")&&(!fine()||!visible))throw new IllegalStateException();store.transition(id,next);if(next.equals("finished")){stopService(new Intent(MainActivity.this,RideService.class));wake(false);}else if(visible&&fine())service();return "ok";}catch(Exception e){return error(e);}}
  @JavascriptInterface public String ack(String id,String diagnostics){try{store.acknowledge(id,diagnostics);return "ok";}catch(Exception e){return error(e);}}
  @JavascriptInterface public String deleteDiagnostics(String id){try{store.deleteArchive(id);return "ok";}catch(Exception e){return error(e);}}
  @JavascriptInterface public String exportDiagnostics(String id){Uri uri=null;try{
   if(!id.matches("[A-Za-z0-9-]{1,100}"))throw new IllegalArgumentException();
   ContentValues v=new ContentValues();v.put(MediaStore.Downloads.DISPLAY_NAME,"MOVE-"+id+"-GPS.json");v.put(MediaStore.Downloads.MIME_TYPE,"application/json");v.put(MediaStore.Downloads.IS_PENDING,1);
   uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IllegalStateException();
   try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IllegalStateException();try(Writer writer=new BufferedWriter(new OutputStreamWriter(out,StandardCharsets.UTF_8))){store.writeArchive(id,writer);}}
   v.clear();v.put(MediaStore.Downloads.IS_PENDING,0);getContentResolver().update(uri,v,null,null);return "ok";
  }catch(Exception e){if(uri!=null)try{getContentResolver().delete(uri,null,null);}catch(Exception ignored){}return error(e);}}
  @JavascriptInterface public void openTrainLab(){runOnUiThread(()->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://jjmadridt.github.io/A1SC-TrainLab-Test/")));}catch(Exception ignored){}});}
  @JavascriptInterface public String exportGpx(String filename,String xml){Uri uri=null;try{if(!filename.matches("MOVE-[A-Za-z0-9-]+\\.gpx"))throw new IllegalArgumentException();ContentValues v=new ContentValues();v.put(MediaStore.Downloads.DISPLAY_NAME,filename);v.put(MediaStore.Downloads.MIME_TYPE,"application/gpx+xml");v.put(MediaStore.Downloads.IS_PENDING,1);uri=getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IllegalStateException();try(OutputStream out=getContentResolver().openOutputStream(uri)){if(out==null)throw new IllegalStateException();out.write(xml.getBytes(StandardCharsets.UTF_8));}v.clear();v.put(MediaStore.Downloads.IS_PENDING,0);getContentResolver().update(uri,v,null,null);return "ok";}catch(Exception e){if(uri!=null)try{getContentResolver().delete(uri,null,null);}catch(Exception ignored){}return error(e);}}
 }
}
