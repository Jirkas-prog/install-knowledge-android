package cz.jirkas.installknowledge;

import android.content.SharedPreferences;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Network operations run on the reader's serial I/O executor. Never hold the
 * account lock during a request. Discard replies to a superseded pairing. */
final class Analytics {
    private static final String EMPTY="{\"rows\":{},\"days\":0,\"sessions\":0,\"menus\":[]}";
    private static final Object LOCK=new Object();
    // All activities share one queue. Only the confirming activity may send its DELETE.
    private static boolean erasing;
    private String erasePair="";
    private final Library library;
    private final Ledger db;
    private final SharedPreferences prefs;
    private String cached=EMPTY, cachedScope="", cachedPair="", error="";

    Analytics(Library library, Ledger db, SharedPreferences prefs) {
        this.library=library; this.db=db; this.prefs=prefs;
        synchronized(LOCK) { if (!paired()) db.clear(false); }
    }
    private String identity() { return prefs.getString("pair",""); }
    boolean paired() { return !identity().isEmpty(); }
    private boolean enabled() { return paired() && prefs.getBoolean("metrics",true); }
    private void check(String pair) throws IOException {
        if(pair.isEmpty() || !pair.equals(identity())) throw new IOException("ACCOUNT");
    }
    private JSONObject credentials(String pair) throws Exception {
        check(pair);
        return library.open(new JSONObject(pair));
    }
    private static JSONObject request(JSONObject c,String method,String path,JSONObject body) throws Exception {
        return FeedSource.analytics(c,c.getString("client"),method,path,body);
    }
    private static void confirm(JSONObject reply) throws IOException {
        if(!reply.optBoolean("ok")) throw new IOException("SERVER");
    }
    void pair(JSONObject cfg) throws Exception {
        String before=identity();
        String host=FeedSource.haUrl(cfg.getString("host")).toString().replace("/v1/feed","");
        String account=cfg.getString("account");
        if(!before.isEmpty() && (!prefs.getString("account","").equals(account)
                || !prefs.getString("analyticsHost","").equalsIgnoreCase(host))) throw new IOException("ACCOUNT");
        JSONObject c=new JSONObject(cfg.toString());
        String client=before.isEmpty() ? (UUID.randomUUID().toString()+UUID.randomUUID()).replace("-","")
            : credentials(before).getString("client");
        c.put("client",client);
        confirm(request(c,"POST","/v1/events",new JSONObject().put("events",new JSONArray())));
        String sealed=library.seal(c).toString();
        synchronized(LOCK) {
            if(!before.equals(identity())) throw new IOException("ACCOUNT");
            if(before.isEmpty()) db.clear(false);
            if(!prefs.edit().putString("pair",sealed).putString("account",account)
                    .putString("analyticsHost",host).commit()) throw new IOException("storage");
            error="";
        }
    }
    void unpair() throws IOException {
        synchronized(LOCK) {
            db.clear(false);
            if(!prefs.edit().remove("pair").remove("account").remove("analyticsHost")
                    .remove("lastSent").commit()) throw new IOException("storage");
            cachedPair=""; cached=EMPTY; error="";
        }
    }
    JSONObject status(JSONObject status) throws JSONException {
        synchronized(LOCK) {
            return status.put("paired",paired()).put("metrics",enabled())
                .put("account",prefs.getString("account","")).put("analyticsHost",prefs.getString("analyticsHost",""))
                .put("lastSent",prefs.getLong("lastSent",0)).put("analyticsError",error)
                .put("legacy",db.count(true)).put("pending",db.count(false));
        }
    }
    String summary(String scope) {
        synchronized(LOCK) { return cachedScope.equals(scope) && cachedPair.equals(identity()) ? cached : EMPTY; }
    }
    boolean record(String scope,String session,String data) throws Exception {
        synchronized(LOCK) {
            if(!enabled()) return false;
            db.record(scope,session,data);
            return true;
        }
    }
    /** Called on the bridge at confirmation time, before waiting for the I/O executor. */
    String beginErase() {
        synchronized(LOCK) {
            String pair=identity();
            if(pair.isEmpty() || erasing) return "ACCOUNT";
            try {
                // A single atomic DELETE. Legacy rows and reading marks stay local.
                db.clear(false);
            } catch(RuntimeException e) { return "storage"; }
            erasePair=pair;
            erasing=true;
            cached=EMPTY; cachedPair="";
            return "";
        }
    }
    private void push(String pair,JSONObject c) throws Exception {
        db.prune();
        for(;;) {
            JSONArray batch;
            synchronized(LOCK) {
                check(pair);
                // A running push may finish its current batch. Leave newer events
                // queued until after the confirmed erase has run on this executor.
                if(erasing) return;
                batch=db.batch();
            }
            if(batch.length()==0) return;
            confirm(request(c,"POST","/v1/events",new JSONObject().put("events",batch)));
            synchronized(LOCK) {
                check(pair);
                db.acknowledge(batch);
                prefs.edit().putLong("lastSent",System.currentTimeMillis()).apply();
            }
        }
    }
    String transfer(String action,String scope,OutputStream output) {
        boolean erase="erase".equals(action);
        String pair;
        synchronized(LOCK) {
            pair=erase ? erasePair : identity();
            if(pair.isEmpty()) return "ACCOUNT";
            if(erase) erasePair=""; // Consume the confirmation even if the request fails.
        }
        String failure="";
        try {
            if(action.equals("push") && db.count(false)==0) return "";
            JSONObject c=credentials(pair);
            if(erase) {
                confirm(request(c,"DELETE","/v1/events",null));
                synchronized(LOCK) {
                    check(pair); cached=EMPTY; cachedPair="";
                    prefs.edit().remove("lastSent").apply();
                }
            } else {
                if(action.equals("migrate")) synchronized(LOCK) { check(pair); db.migrate(); }
                push(pair,c);
                if(action.equals("export")) {
                    Writer writer=new BufferedWriter(new OutputStreamWriter(output,StandardCharsets.UTF_8));
                    long cursor=0;
                    for(int pages=0;;pages++) {
                        check(pair);
                        JSONObject page=request(c,"GET","/v1/events?after="+cursor,null);
                        check(pair);
                        JSONArray events=page.getJSONArray("events");
                        for(int i=0;i<events.length();i++) {
                            writer.write(events.getJSONObject(i).toString()); writer.write("\n");
                        }
                        long next=page.getLong("next");
                        if(next==0) break;
                        if(next<=cursor || pages>=200) throw new IOException("SERVER");
                        cursor=next;
                    }
                    writer.flush();
                } else if(!action.equals("push")) {
                    JSONObject stats=request(c,"GET","/v1/summary?scope="+scope,null);
                    stats.getJSONObject("rows"); stats.getJSONArray("menus");
                    synchronized(LOCK) {
                        check(pair); cachedPair=pair; cachedScope=scope; cached=stats.toString();
                    }
                }
            }
        } catch(Exception | StackOverflowError e) {
            String message=e.getMessage();
            failure=message!=null && message.matches("AUTH|ACCOUNT|NETWORK|CONFIG|TLS|SERVER|RATE|LIMIT|MISSING|UTF8")
                ? message : "storage";
            if(erase && !"AUTH".equals(failure)) failure="ERASE";
        } finally {
            if(erase) synchronized(LOCK) { erasing=false; }
        }
        synchronized(LOCK) {
            if(!identity().equals(pair)) return "ACCOUNT";
            error=failure;
        }
        return failure;
    }
}
