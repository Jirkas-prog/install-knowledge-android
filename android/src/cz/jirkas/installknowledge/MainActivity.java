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
    private void dropServerFeed() throws Exception {
        if(library.isServer()) {
            scope="bundled";
            prefs.edit().putBoolean("custom",false).apply();
            library.forget();
        }
    }
    private void ended(String generation) {
        try {
            if(generation.isEmpty() || !analytics.unpair(generation)) return;
            dropServerFeed();
            timer.removeCallbacks(expire);
            send("window.sessionEnded && sessionEnded()");
        } catch(Exception e) { notice("storage"); }
    }
    private final Runnable expire=()->{
        String generation=analytics.generation();
        if(analytics.expired()) ended(generation);
        else scheduleExpiry();
    };
    private void scheduleExpiry() {
        timer.removeCallbacks(expire);
        if(analytics.paired()) {
            long seconds=analytics.expires()-System.currentTimeMillis()/1000L;
            timer.postDelayed(expire,Math.max(1L,Math.min(seconds,86400L)*1000L));
        }
    }
    private void restoreSession() throws Exception {
        // Old manually entered keys have no session lifetime or server-authenticated name.
        if(analytics.expired()) analytics.unpair();
        if(library.isServer()) {
            boolean valid=false;
            try { valid=analytics.paired() && library.matches(analytics.session()); }
            catch(Exception ignored) {}
            if(!valid) dropServerFeed();
        }
        scheduleExpiry();
    }
    private void revoke(JSONObject old) {
        try { FeedSource.logout(old); }
        catch(IOException e) { notice("logoutOffline"); }
    }
    private void transfer(String action) {
        if(analytics==null || ("push".equals(action) && !analytics.paired())) return;
        String selected=analyticsScope(), generation=analytics.generation();
        IO.execute(()->{
            String error=!generation.equals(analytics.generation()) && !"erase".equals(action)
                    ? "ACCOUNT" : analytics.transfer(action,selected,null);
            if("AUTH".equals(error)) ended(generation);
            if("erase".equals(action) && error.isEmpty()) notice("cleared");
            if(!"push".equals(action) || "AUTH".equals(error))
                send("window.onStats && onStats("+JSONObject.quote(error)+")");
        });
    }
    private SharedPreferences prefs;
    private volatile String scope, exportGeneration="";
    private final String session=UUID.randomUUID().toString();
    private final AtomicBoolean busy=new AtomicBoolean(false);
    private final AtomicBoolean sendingFeedback=new AtomicBoolean();
    private volatile boolean foreground;

    // Private to this installation. The same source has distinct names for
    // each signed-in reader and for the signed-out local library.
    private String folderNamesKey() {
        String active=scope;
        boolean custom=!"bundled".equals(active);
        if(!active.equals(library.scope(custom)) || analytics.expired()
                || (custom && library.isServer() && !analytics.paired())) return "";
        return "folderNames."+analytics.localScope(active);
    }
    private static JSONObject checkedFolderNames(String raw,boolean server) throws JSONException {
        if(raw==null || raw.length()>327680 || raw.indexOf('\0')>=0) throw new JSONException("Invalid names");
        JSONTokener input=new JSONTokener(raw);
        JSONObject names=new JSONObject(input);
        if(input.nextClean()!=0 || names.length()>1000) throw new JSONException("Invalid names");
        java.util.Iterator<String> keys=names.keys();
        while(keys.hasNext()) {
            String id=keys.next();
            boolean valid=server ? id.matches("[a-z0-9][a-z0-9_-]{0,47}")
                    : ((id.startsWith("f:") && id.length()<=50) || (id.startsWith("t:") && id.length()<=66))
                      && !id.substring(2).trim().isEmpty() && !id.matches("(?s).*[\\p{Cc}\\p{Cs}].*");
            if(!valid) throw new JSONException("Invalid folder");
            Object value=names.get(id);
            if(!(value instanceof String)) throw new JSONException("Invalid name");
            String name=(String)value;
            if(name.length()>80 || name.matches("[\\s\\p{Z}]*")
                    || name.matches("(?s).*[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}\u202a-\u202e\u2066-\u2069].*"))
                throw new JSONException("Invalid name");
            names.put(id,name.trim());
        }
        return names;
    }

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
            restoreSession();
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
        super.onResume(); foreground=true;
        if(analytics!=null && analytics.expired()) ended(analytics.generation());
        transfer("push");
        send("window.lifecycle && lifecycle(true)");
    }
    @Override public void onBackPressed() {
        if(web==null) { finish(); return; }
        web.evaluateJavascript("window.goBack && goBack()", r->{ if(!"true".equals(r)) moveTaskToBack(true); });
    }
    @Override protected void onDestroy() {
        timer.removeCallbacks(deliver);
        timer.removeCallbacks(expire);
        if(web!=null){web.removeJavascriptInterface("Reader");web.destroy();web=null;}
        if(db!=null) IO.execute(()->db.close());
        super.onDestroy();
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(request==EXPORT && result==RESULT_OK && data!=null && data.getData()!=null) {
            Uri dest=data.getData();
            String owner=exportGeneration; exportGeneration="";
            IO.execute(()->{
                if(owner.isEmpty() || !owner.equals(analytics.generation())) { notice("ACCOUNT"); return; }
                try(OutputStream output=getContentResolver().openOutputStream(dest,"wt")){
                    String error=analytics.transfer("export",analyticsScope(),output);
                    if("AUTH".equals(error)) ended(owner);
                    notice(error.isEmpty()?"exported":error);
                } catch(Exception e){ notice("storage"); }
            });
        }
    }
    final class Bridge {
        private String displayedNamesKey="";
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
            displayedNamesKey="";
            try {
                String key=folderNamesKey();
                JSONObject state=analytics.status(library.status());
                JSONObject names=new JSONObject();
                if(!key.isEmpty()) {
                    try { names=new JSONObject(prefs.getString(key,"{}")); }
                    catch(JSONException ignored) {}
                    if(key.equals(folderNamesKey())) displayedNamesKey=key;
                    else names=new JSONObject();
                }
                state.put("folderNames",names);
                if("bundled".equals(scope) || !library.isServer()){
                    String raw=prefs.getString("plan."+analytics.localScope(scope),null);
                    if(raw!=null) state.put("localPlan",new JSONObject(raw));
                }
                return state.put("custom",!scope.equals("bundled")).put("lang",prefs.getString("lang","cs"))
                    .put("theme",theme()).put("systemNight",systemNight())
                    .put("readingMode","scroll".equals(prefs.getString("readingMode","cards"))?"scroll":"cards")
                    .put("size",prefs.getString("size","normal"))
                    .put("auto",prefs.getBoolean("auto",true))
                    .put("last",prefs.getString("last."+analytics.localScope(scope),"")).put("foreground",foreground).toString();
            } catch(Exception e) {return "{}";}
        }
        @JavascriptInterface public boolean saveFolderNames(String raw) {
            String key=displayedNamesKey;
            if(busy.get() || key.isEmpty() || !key.equals(folderNamesKey())) return false;
            try {
                JSONObject names=checkedFolderNames(raw,!"bundled".equals(scope) && library.isServer());
                if(!key.equals(folderNamesKey())) return false;
                SharedPreferences.Editor edit=prefs.edit();
                if(names.length()==0) edit.remove(key);
                else edit.putString(key,names.toString());
                return edit.commit() && key.equals(folderNamesKey());
            } catch(Exception | StackOverflowError e) { return false; }
        }
        @JavascriptInterface public String feed() { return library.read(!scope.equals("bundled")); }
        @JavascriptInterface public String marks() {
            try {return db.marks(analytics.localScope(scope)).toString();} catch(Exception e){notice("storage");return "{}";}
        }
        @JavascriptInterface public String summary() {
            return analytics.summary(analyticsScope());
        }
        @JavascriptInterface public String feedbackDraft() {
            return analytics.feedbackDraft();
        }
        @JavascriptInterface public boolean saveFeedback(String owner,String raw) {
            return analytics.saveFeedback(owner,raw);
        }
        @JavascriptInterface public boolean sendFeedback(String owner,String raw) {
            JSONObject body=analytics.feedbackRequest(owner,raw);
            if(body==null || !sendingFeedback.compareAndSet(false,true)) return false;
            String generation=analytics.generation();
            IO.execute(()->{
                String error=analytics.sendFeedback(owner,body);
                if("AUTH".equals(error)) ended(generation);
                sendingFeedback.set(false);
                send("window.onFeedback && window.onFeedback("+JSONObject.quote(body.optString("id"))
                        +","+JSONObject.quote(error)+")");
            });
            return true;
        }
        @JavascriptInterface public void pullStats() { transfer("pull"); }
        @JavascriptInterface public void migrate() { transfer("migrate"); }
        @JavascriptInterface public void clearLegacy() { db.clear(true); }
        @JavascriptInterface public void unpair() {
            if(busy.get()) return;
            String generation=analytics.generation();
            JSONObject old=null;
            try { old=analytics.session(); } catch(Exception ignored) {}
            try {
                if(!analytics.unpair(generation)) return;
                timer.removeCallbacks(expire);
                dropServerFeed();
                JSONObject previous=old;
                if(previous!=null) IO.execute(()->revoke(previous));
            } catch(Exception e){ notice("storage"); }
        }
        @JavascriptInterface public void mark(String id,String data) {
            try {db.mark(analytics.localScope(scope),id,data);} catch(Exception e){notice("storage");}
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
            else if("last".equals(key) && value.length()<=96) ed.putString("last."+analytics.localScope(scope),value);
            ed.apply();
            if("theme".equals(key)) runOnUiThread(()->{ if(web!=null) colours(); });
        }
        @JavascriptInterface public void select(boolean custom) {
            if(busy.get()) return;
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
            exportGeneration=analytics.generation();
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
        @JavascriptInterface public void savePlan(String raw) {
            if(!busy.compareAndSet(false,true)) { send("window.onPlanSaved && onPlanSaved('BUSY')"); return; }
            String active=scope, generation=analytics.generation(), owner=analytics.localScope(active);
            boolean server=!"bundled".equals(active) && library.isServer();
            IO.execute(()->{
                String error="CONFIG";
                try {
                    if(raw==null) throw new IOException("CONFIG");
                    if(raw.length()>FeedSource.MAX_PLAN_BYTES ||
                            raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>FeedSource.MAX_PLAN_BYTES)
                        throw new IOException("LIMIT");
                    JSONTokener tok=new JSONTokener(raw);
                    JSONObject settings=new JSONObject(tok);
                    if(tok.nextClean()!=0 || !Feed.settings(settings,server)) throw new IOException("CONFIG");
                    if(!generation.equals(analytics.generation()) || !active.equals(scope)) throw new IOException("ACCOUNT");
                    if(!server) {
                        if(!prefs.edit().putString("plan."+owner,settings.toString()).commit()) throw new IOException("storage");
                    } else {
                        JSONObject session=analytics.session();
                        if(!library.matches(session)) throw new IOException("AUTH");
                        if("AUTH".equals(analytics.transfer("push","account",null))) throw new IOException("AUTH");
                        error="SERVER";
                        JSONObject reply=FeedSource.analytics(session,session.getString("client"),"POST",
                                "/v1/preferences",new JSONObject().put("settings",settings));
                        if(!Feed.settings(reply.optJSONObject("settings"),true)) throw new IOException("SERVER");
                        // Fetch the complete grant-filtered collection. Saving a plan can race
                        // with a folder update, so never splice a new order into old articles.
                        JSONObject fresh=Feed.check(FeedSource.fetch(session),true);
                        if(!session.getString("account").equals(fresh.opt("account"))) throw new IOException("AUTH");
                        if(!fresh.has("personalization")) throw new IOException("SERVER");
                        if(!generation.equals(analytics.generation()) || !active.equals(scope)) throw new IOException("ACCOUNT");
                        error="storage";
                        library.save(session,fresh.toString());
                    }
                    error="";
                } catch(IOException e) {
                    String code=e.getMessage();
                    if(code!=null && code.matches("CONFIG|AUTH|ACCOUNT|MISSING|LIMIT|UTF8|TLS|NETWORK|SERVER|RATE|storage"))
                        error=code;
                } catch(Exception | StackOverflowError | LinkageError ignored) {}
                if(server && "AUTH".equals(error)) ended(generation);
                busy.set(false);
                send("window.onPlanSaved && onPlanSaved("+JSONObject.quote(error)+")");
            });
        }
        @JavascriptInterface public void sync(String raw) {
            if(!busy.compareAndSet(false,true)) return;
            String generation=analytics.generation();
            IO.execute(()->{
                String error="CONFIG";
                JSONObject fresh=null;
                boolean useSession=false, installed=false;
                try {
                    if(raw==null || raw.length()>16384) throw new IllegalArgumentException();
                    boolean refresh=raw.isEmpty();
                    error=refresh?"LOCKED":"CONFIG";
                    JSONObject cfg=refresh?library.config():new JSONObject(raw);
                    boolean only=cfg.optBoolean("analyticsOnly");
                    cfg.remove("analyticsOnly");
                    boolean ha="ha".equals(cfg.getString("type"));
                    if(only && (!ha || refresh)) throw new IllegalArgumentException();
                    if(ha) {
                        if(refresh || cfg.has("useSession")) {
                            if(!generation.equals(analytics.generation()) || generation.isEmpty()) throw new IOException("ACCOUNT");
                            useSession=true;
                            JSONObject session=analytics.session();
                            if(refresh && !library.matches(session)) throw new IOException("AUTH");
                            cfg=FeedSource.useSession(refresh?null:cfg,session);
                            if(refresh && "AUTH".equals(analytics.transfer("push",analyticsScope(),null)))
                                throw new IOException("AUTH");
                        } else {
                            if(!generation.isEmpty() || analytics.paired()) throw new IOException("ACCOUNT");
                            if(cfg.length()!=4 || !(cfg.opt("host") instanceof String)
                                    || !(cfg.opt("user") instanceof String) || !(cfg.opt("password") instanceof String))
                                throw new IOException("CONFIG");
                            fresh=FeedSource.login(cfg.getString("host"),cfg.getString("user"),cfg.getString("password"));
                            cfg=fresh;
                        }
                    }
                    JSONObject valid=null;
                    if(!only) {
                        error="NETWORK";
                        String body=FeedSource.fetch(cfg);
                        error="FORMAT";
                        valid=Feed.check(body,ha);
                        if(ha && !cfg.getString("account").equals(valid.opt("account"))) throw new IOException("AUTH");
                    }
                    if(fresh!=null) {
                        error="storage";
                        analytics.pair(fresh);
                        installed=true;
                        scheduleExpiry();
                    }
                    if(useSession && !generation.equals(analytics.generation())) throw new IOException("ACCOUNT");
                    error="storage";
                    if(!only) library.save(cfg,valid.toString());
                    error="";
                } catch(IOException e) {
                    String code=e.getMessage();
                    if(code!=null && code.matches("CONFIG|AUTH|ACCOUNT|MISSING|LIMIT|UTF8|TLS|NETWORK|SERVER|SMB|RATE|storage"))
                        error=code;
                } catch(Exception | StackOverflowError | LinkageError ignored) {}
                if(!error.isEmpty() && fresh!=null) {
                    if(installed) try { analytics.unpair(); } catch(Exception ignored) { notice("storage"); }
                    revoke(fresh);
                }
                if(useSession && "AUTH".equals(error)) ended(generation);
                busy.set(false);
                send("window.synced && synced("+JSONObject.quote(error)+")");
            });
        }
    }
}
