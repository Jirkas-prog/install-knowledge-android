package cz.jirkas.installknowledge;

import android.app.Activity;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.webkit.*;
import android.widget.Toast;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.view.Gravity;
import org.json.*;
import java.io.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends Activity {
    private static final String ORIGIN="https://appassets.androidplatform.net/";
    private static final int EXPORT=41;
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private WebView web;
    private TextView launch;
    private Library library;
    private Ledger db;
    private Analytics analytics;
    private final android.os.Handler timer=new android.os.Handler(android.os.Looper.getMainLooper());
    private final AtomicBoolean scheduled=new AtomicBoolean();
    private final Runnable deliver=()->{
        scheduled.set(false);
        transfer("push");
    };
    private String analyticsScope() {
        return !scope.equals("bundled") && library.isServer() ? "account" : scope;
    }
    private void denied() {
        if(library.isServer()) try {
            library.forget(); scope="bundled";
            prefs.edit().putBoolean("custom",false).apply();
        } catch(Exception e) { notice("storage"); }
    }
    private void transfer(String action) {
        if(analytics==null || ("push".equals(action) && !analytics.paired())) return;
        String selected=analyticsScope();
        IO.execute(()->{
            String error=analytics.transfer(action,selected,null);
            if("AUTH".equals(error)) denied();
            if("erase".equals(action) && error.isEmpty()) notice("cleared");
            if(!"push".equals(action) || "AUTH".equals(error))
                send("window.onStats && onStats("+JSONObject.quote(error)+")");
        });
    }
    private SharedPreferences prefs;
    private volatile String scope;
    private final String session=UUID.randomUUID().toString();
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private volatile boolean foreground;

    private static String themeValue(String value) {
        if("night".equals(value)) return "studio";
        if("paper".equals(value)) return "desk";
        if("studio".equals(value)||"desk".equals(value)||"dock".equals(value)||"system".equals(value))
            return value;
        return null;
    }
    private String theme() {
        return prefs.getString("theme","studio");
    }
    private boolean systemNight() {
        return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }
    private void colours() {
        String mode=theme();
        boolean desk="desk".equals(mode) || ("system".equals(mode) && !systemNight());
        boolean dock="dock".equals(mode);
        int background=desk?0xffffffff:dock?0xff423887:0xff0f0f11;
        web.setBackgroundColor(background);
        getWindow().setStatusBarColor(background);
        getWindow().setNavigationBarColor(desk?0xffffffff:dock?0xff29225d:0xff151517);
        View decor=getWindow().getDecorView();
        int bars=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags=decor.getSystemUiVisibility();
        decor.setSystemUiVisibility(desk?flags | bars:flags & ~bars);
        if(launch!=null && launch.getParent()!=null) {
            ((View)launch.getParent()).setBackgroundColor(background);
            launch.setTextColor(desk?0xff101014:0xffffffff);
        }
    }
    // Only the five bundled entry points and local images/fonts may be served to WebView.
    private static String assetMime(String name) {
        switch(name) {
            case "index.html": return "text/html";
            case "style.css": return "text/css";
            case "app.js": case "design.js": case "i18n.js": return "application/javascript";
        }
        if(name.length()>128 || !name.matches("[A-Za-z0-9][A-Za-z0-9_-]*(\\.[A-Za-z0-9_-]+)+")) return null;
        switch(name.substring(name.lastIndexOf('.')+1)) {
            case "png": return "image/png";
            case "jpg": case "jpeg": return "image/jpeg";
            case "webp": return "image/webp";
            case "svg": return "image/svg+xml";
            case "woff2": return "font/woff2";
            case "ttf": return "font/ttf";
            default: return null;
        }
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        if(web!=null){
            colours();
            send("window.systemTheme && systemTheme("+systemNight()+")");
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("reader",MODE_PRIVATE);
        String saved=theme(), migrated=themeValue(saved);
        if(!saved.equals(migrated))
            prefs.edit().putString("theme",migrated==null?"studio":migrated).apply();
        try {
            library=new Library(getApplicationContext());
            db=new Ledger(getApplicationContext()); db.prune();
            analytics=new Analytics(library,db,prefs);
            scope=library.scope(prefs.getBoolean("custom",false));
        } catch(Exception e) {
            Toast.makeText(this,"Install Knowledge the APP · Nelze otevřít data / Cannot open data",Toast.LENGTH_LONG).show();
            finish(); return;
        }
        web=new WebView(this);
        web.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        WebSettings settings=web.getSettings();
        settings.setAllowFileAccess(false); settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setJavaScriptEnabled(true); settings.setDomStorageEnabled(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView w,WebResourceRequest r){ return true; }
            @Override public WebResourceResponse shouldInterceptRequest(WebView w,WebResourceRequest r) {
                String url=r.getUrl().toString();
                if(url.startsWith(ORIGIN) && r.getMethod().equals("GET")) {
                    String name=url.substring(ORIGIN.length());
                    String mime=assetMime(name);
                    if(mime!=null) try {
                        boolean text=mime.startsWith("text/") || "application/javascript".equals(mime) ||
                                "image/svg+xml".equals(mime);
                        return new WebResourceResponse(mime,text?"utf-8":null,200,"OK",
                                java.util.Collections.singletonMap("X-Content-Type-Options","nosniff"),
                                getAssets().open(name));
                    } catch(IOException ignored) {}
                }
                return new WebResourceResponse("text/plain","utf-8",403,"Forbidden",null,new ByteArrayInputStream(new byte[0]));
            }
        });
        web.addJavascriptInterface(new Bridge(),"Reader");
        FrameLayout root=new FrameLayout(this);
        root.addView(web);
        launch=new TextView(this);
        launch.setGravity(Gravity.CENTER);
        launch.setTextSize(21);
        launch.setText("Install Knowledge the APP");
        launch.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        android.graphics.drawable.Drawable logo=getApplicationInfo().loadIcon(getPackageManager());
        int side=(int)(getResources().getDisplayMetrics().density*72);
        logo.setBounds(0,0,side,side);
        launch.setCompoundDrawables(null,logo,null,null);
        launch.setCompoundDrawablePadding(side/4);
        FrameLayout splash=new FrameLayout(this);
        splash.setClickable(true);
        splash.addView(launch,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));
        root.addView(splash);
        setContentView(root); colours(); web.loadUrl(ORIGIN+"index.html");
    }
    private void send(String js) {
        runOnUiThread(()->{
            if(web!=null && !isDestroyed() && !isFinishing()) web.evaluateJavascript(js,null);
        });
    }
    private void notice(String code) { send("window.notice && notice("+JSONObject.quote(code)+")"); }
    @Override public void onPause() {
        foreground=false;
        send("window.lifecycle && lifecycle(false)");
        transfer("push");
        super.onPause();
    }
    @Override public void onResume() {
        super.onResume(); foreground=true; transfer("push");
        send("window.lifecycle && lifecycle(true)");
    }
    @Override public void onBackPressed() {
        if(web==null) { finish(); return; }
        web.evaluateJavascript("window.goBack && goBack()", r->{ if(!"true".equals(r)) moveTaskToBack(true); });
    }
    @Override protected void onDestroy() {
        timer.removeCallbacks(deliver);
        if(web!=null){web.removeJavascriptInterface("Reader");web.destroy();web=null;}
        if(db!=null) IO.execute(()->db.close());
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==EXPORT && result==RESULT_OK && data!=null && data.getData()!=null) {
            Uri dest=data.getData();
            IO.execute(()->{
                try(OutputStream output=getContentResolver().openOutputStream(dest,"wt")){
                    String error=analytics.transfer("export",analyticsScope(),output);
                    notice(error.isEmpty()?"exported":error);
                } catch(Exception e){ notice("storage"); }
            });
        }
    }
    final class Bridge {
        @JavascriptInterface public void ready() {
            runOnUiThread(()->{
                if(web!=null) web.postVisualStateCallback(1,new WebView.VisualStateCallback(){
                    @Override public void onComplete(long id){
                        if(launch!=null && launch.getParent()!=null) ((View)launch.getParent()).setVisibility(View.GONE);
                    }
                });
            });
        }
        @JavascriptInterface public String status() {
            try {
                return analytics.status(library.status()).put("custom",!scope.equals("bundled")).put("lang",prefs.getString("lang","cs"))
                    .put("theme",theme()).put("systemNight",systemNight())
                    .put("readingMode","scroll".equals(prefs.getString("readingMode","cards"))?"scroll":"cards")
                    .put("size",prefs.getString("size","normal"))
                    .put("auto",prefs.getBoolean("auto",true))
                    .put("last",prefs.getString("last."+scope,"")).put("foreground",foreground).toString();
            } catch(Exception e) {return "{}";}
        }
        @JavascriptInterface public String feed() { return library.read(!scope.equals("bundled")); }
        @JavascriptInterface public String marks() {
            try {return db.marks(scope).toString();} catch(Exception e){notice("storage");return "{}";}
        }
        @JavascriptInterface public String summary() {
            return analytics.summary(analyticsScope());
        }
        @JavascriptInterface public void pullStats() { transfer("pull"); }
        @JavascriptInterface public void migrate() { transfer("migrate"); }
        @JavascriptInterface public void clearLegacy() { db.clear(true); }
        @JavascriptInterface public void unpair() {
            if(busy.get()) return;
            try {
                if(library.isServer()){ select(false); library.forget(); }
                analytics.unpair();
            } catch(Exception e){ notice("storage"); }
        }
        @JavascriptInterface public void mark(String id,String data) {
            try {db.mark(scope,id,data);} catch(Exception e){notice("storage");}
        }
        @JavascriptInterface public void log(String data) {
            try {
                if(analytics.record(analyticsScope(),session,data) && scheduled.compareAndSet(false,true))
                    timer.postDelayed(deliver,3500);
            } catch(Exception e){notice("storage");}
        }
        @JavascriptInterface public void pref(String key,String value) {
            SharedPreferences.Editor ed=prefs.edit();
            if("lang".equals(key) && ("cs".equals(value)||"en".equals(value))) ed.putString(key,value);
            else if("theme".equals(key)) {
                String mode=themeValue(value);
                if(mode==null) return;
                ed.putString(key,mode);
            }
            else if("size".equals(key) && ("normal".equals(value)||"large".equals(value)||"extra".equals(value))) ed.putString(key,value);
            else if("readingMode".equals(key) && ("cards".equals(value)||"scroll".equals(value))) ed.putString(key,value);
            else if("metrics".equals(key) || "auto".equals(key)) ed.putBoolean(key,"1".equals(value));
            else if("last".equals(key) && value.length()<=96) ed.putString("last."+scope,value);
            ed.apply();
            if("theme".equals(key)) runOnUiThread(()->{ if(web!=null) colours(); });
        }
        @JavascriptInterface public void select(boolean custom) {
            scope=library.scope(custom);
            prefs.edit().putBoolean("custom",!scope.equals("bundled")).apply();
        }
        @JavascriptInterface public void forget() {
            if(busy.get()) return;
            try { select(false); library.forget(); } catch(Exception e){notice("storage");}
        }
        @JavascriptInterface public void eraseEvents() {
            String error=analytics.beginErase();
            if(error.isEmpty()) transfer("erase");
            else send("window.onStats && onStats("+JSONObject.quote(error)+")");
        }
        @JavascriptInterface public void exportEvents() {
            runOnUiThread(()->{
                Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/octet-stream").putExtra(Intent.EXTRA_TITLE,"installknowledge-events.jsonl");
                try {startActivityForResult(i,EXPORT);} catch(Exception e){notice("storage");}
            });
        }
        @JavascriptInterface public void open(String url) {
            if(!Feed.link(url)) return;
            runOnUiThread(()->{
                try {startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
                catch(Exception e){notice("browser");}
            });
        }
        @JavascriptInterface public void sync(String raw) {
            if(!busy.compareAndSet(false,true)) return;
            IO.execute(()->{
                String error="CONFIG";
                try {
                    if(raw.length()>16384) throw new IllegalArgumentException();
                    error=raw.isEmpty()?"LOCKED":"CONFIG";
                    JSONObject cfg=raw.isEmpty()?library.config():new JSONObject(raw);
                    boolean only=cfg.optBoolean("analyticsOnly");
                    cfg.remove("analyticsOnly");
                    boolean ha="ha".equals(cfg.getString("type"));
                    if(only && !ha) throw new IllegalArgumentException();
                    if(ha && analytics.paired() && raw.isEmpty()) analytics.transfer("push",analyticsScope(),null);
                    error="NETWORK";
                    String body;
                    try {body=FeedSource.fetch(cfg);}
                    catch(IOException e) {
                        String code=e.getMessage();
                        if(code!=null && code.matches("CONFIG|AUTH|MISSING|LIMIT|UTF8|TLS|NETWORK|SERVER|SMB|RATE")) error=code;
                        throw e;
                    }
                    error="FORMAT";
                    JSONObject valid=Feed.check(body);
                    if(ha) {
                        String account=valid.getString("account");
                        if(!account.matches("[a-z0-9][a-z0-9_-]{0,47}")) throw new IllegalArgumentException();
                        if(raw.isEmpty() && cfg.has("account") && !cfg.getString("account").equals(account)) {
                            error="AUTH"; throw new IOException(error);
                        }
                        cfg.put("account",account);
                        if(!raw.isEmpty()) {
                            error="SERVER";
                            try { analytics.pair(cfg); }
                            catch(IOException ex) {
                                String code=ex.getMessage();
                                if(code!=null && code.matches("CONFIG|AUTH|ACCOUNT|MISSING|LIMIT|UTF8|TLS|NETWORK|SERVER|RATE|storage")) error=code;
                                throw ex;
                            }
                        }
                    }
                    error="storage";
                    if(!only) library.save(cfg,valid.toString());
                    error="";
                } catch(Exception | StackOverflowError | LinkageError ignored) {}
                if(raw.isEmpty() && "AUTH".equals(error)) denied();
                busy.set(false);
                send("window.synced && synced("+JSONObject.quote(error)+")");
            });
        }
    }
}
