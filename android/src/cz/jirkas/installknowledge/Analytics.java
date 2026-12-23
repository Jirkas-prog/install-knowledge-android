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
    String generation() { return identity(); }
    long expires() { return prefs.getLong("expires", 0); }
    boolean expired() { return paired() && expires() <= System.currentTimeMillis() / 1000L; }
    String localScope(String source) {
        // A server feed already carries its own host/account namespace. Other
        // sources need a separate local reader history for each signed-in user.
        String owner = prefs.getString("readerScope", "");
        return owner.isEmpty() || source.equals(owner) ? source : source + "." + owner;
    }
    JSONObject session() throws Exception {
        synchronized(LOCK) {
            if (expired()) throw new IOException("AUTH");
            return credentials(identity());
        }
    }
    private boolean enabled() { return paired() && !expired() && prefs.getBoolean("metrics",true); }
    private void check(String pair) throws IOException {
        if(pair.isEmpty() || !pair.equals(identity())) throw new IOException("ACCOUNT");
    }
    private JSONObject credentials(String pair) throws Exception {
        check(pair);
        if (expired()) throw new IOException("AUTH");
        return library.open(new JSONObject(pair));
    }
    private static JSONObject request(JSONObject c,String method,String path,JSONObject body) throws Exception {
        return FeedSource.analytics(c,c.getString("client"),method,path,body);
    }
    private static void confirm(JSONObject reply) throws IOException {
        if(!reply.optBoolean("ok")) throw new IOException("SERVER");
    }
    void pair(JSONObject cfg) throws Exception {
        if(paired()) throw new IOException("ACCOUNT");
        String host=FeedSource.haUrl(cfg.getString("host")).toString().replace("/v1/feed","");
        JSONObject c=new JSONObject().put("type","ha").put("host",host)
                .put("account",cfg.getString("account")).put("name",cfg.getString("name"))
                .put("expires",cfg.getLong("expires")).put("pin",cfg.getString("pin"))
                .put("secret",cfg.getString("secret"))
                .put("client",(UUID.randomUUID().toString()+UUID.randomUUID()).replace("-",""));
        confirm(request(c,"POST","/v1/events",new JSONObject().put("events",new JSONArray())));
        String sealed=library.seal(c).toString();
        synchronized(LOCK) {
            if(paired()) throw new IOException("ACCOUNT");
            db.clear(false);
            if(!prefs.edit().remove("feedbackDraft").remove("feedbackOwner").remove("lastSent")
                    .putString("pair",sealed).putString("account",c.getString("account"))
                    .putString("readerScope",Feed.scope(c)).putString("displayName",c.getString("name"))
                    .putLong("expires",c.getLong("expires")).putString("analyticsHost",host).commit())
                throw new IOException("storage");
            cachedPair=""; cached=EMPTY; error="";
        }
    }
    void unpair() throws IOException { unpair(identity()); }
    boolean unpair(String expected) throws IOException {
        synchronized(LOCK) {
            if (!expected.equals(identity())) return false;
            db.clear(false);
            if(!prefs.edit().remove("pair").remove("account").remove("analyticsHost")
                    .remove("expires").remove("displayName").remove("readerScope")
                    .remove("lastSent").remove("feedbackDraft").remove("feedbackOwner")
                    .commit()) throw new IOException("storage");
            cachedPair=""; cached=EMPTY; error="";
            return true;
        }
    }
    JSONObject status(JSONObject status) throws JSONException {
        synchronized(LOCK) {
            return status.put("paired",paired()).put("metrics",enabled())
                .put("account",prefs.getString("displayName","")).put("analyticsHost",prefs.getString("analyticsHost",""))
                .put("lastSent",prefs.getLong("lastSent",0)).put("analyticsError",error)
                .put("legacy",db.count(true)).put("pending",db.count(false));
        }
    }
    String summary(String scope) {
        synchronized(LOCK) { return cachedScope.equals(scope) && cachedPair.equals(identity()) ? cached : EMPTY; }
    }
    // Opaque pairing generation for the WebView, independent of the selected feed
    // and of analytics consent. Never expose a credential or the installation key.
    private boolean ownsFeedback(String owner) {
        return paired() && owner!=null && !owner.isEmpty() && owner.equals(prefs.getString("feedbackOwner",""));
    }
    private JSONObject savedFeedback(String owner) throws Exception {
        String sealed=prefs.getString("feedbackDraft","");
        if(sealed.isEmpty()) return null;
        JSONObject data=library.open(new JSONObject(sealed));
        if(!owner.equals(data.opt("owner"))) return null;
        JSONObject body=data.getJSONObject("draft");
        FeedSource.validateFeedback(body,true);
        return body;
    }
    String feedbackDraft() {
        synchronized(LOCK) {
            try {
                String owner="";
                JSONObject draft=null;
                if(paired()) {
                    owner=prefs.getString("feedbackOwner","");
                    if(owner.isEmpty()) { // Also covers pairings created before feedback was added.
                        owner=UUID.randomUUID().toString();
                        if(!prefs.edit().putString("feedbackOwner",owner).commit()) throw new IOException("storage");
                    }
                    draft=savedFeedback(owner);
                }
                return new JSONObject().put("owner",owner).put("draft",draft==null ? JSONObject.NULL : draft).toString();
            } catch(Exception | StackOverflowError e) { return "{\"owner\":\"\",\"draft\":null}"; }
        }
    }
    private static JSONObject parseFeedback(String raw,boolean draft) throws Exception {
        if(raw==null || raw.length()>24576 || raw.indexOf('\0')>=0) throw new IOException("CONFIG");
        JSONTokener tok=new JSONTokener(raw);
        JSONObject body=new JSONObject(tok);
        if(tok.nextClean()!=0) throw new IOException("CONFIG");
        FeedSource.validateFeedback(body,draft);
        return body;
    }
    boolean saveFeedback(String owner,String raw) {
        synchronized(LOCK) {
            if(!ownsFeedback(owner)) return false;
            try {
                if("".equals(raw)) return prefs.edit().remove("feedbackDraft").commit();
                JSONObject data=new JSONObject().put("owner",owner).put("draft",parseFeedback(raw,true));
                return prefs.edit().putString("feedbackDraft",library.seal(data).toString()).commit();
            } catch(Exception | StackOverflowError e) { return false; }
        }
    }
    JSONObject feedbackRequest(String owner,String raw) {
        synchronized(LOCK) {
            if(!ownsFeedback(owner)) return null;
            try { return parseFeedback(raw,false); }
            catch(Exception | StackOverflowError e) { return null; }
        }
    }
    String sendFeedback(String owner,JSONObject body) {
        try {
            JSONObject c;
            synchronized(LOCK) {
                // Recheck after waiting for the I/O executor. A different pairing
                // must never supply credentials for an old editor.
                if(!ownsFeedback(owner)) return "ACCOUNT";
                c=credentials(identity());
            }
            JSONObject reply=request(c,"POST","/v1/feedback",body);
            synchronized(LOCK) {
                if(!ownsFeedback(owner)) return "ACCOUNT";
                if(!Boolean.TRUE.equals(reply.opt("ok")) || !body.getString("id").equals(reply.opt("id"))) return "SERVER";
                // The WebView might already have closed or saved a newer revision.
                JSONObject saved=savedFeedback(owner);
                if(saved!=null && saved.toString().equals(body.toString())
                        && !prefs.edit().remove("feedbackDraft").commit()) return "storage";
            }
            return "";
        } catch(Exception | StackOverflowError e) {
            synchronized(LOCK) { if(!ownsFeedback(owner)) return "ACCOUNT"; }
            String code=e.getMessage();
            return code!=null && code.matches("AUTH|ACCOUNT|NETWORK|CONFIG|TLS|SERVER|RATE|LIMIT|MISSING|CONFLICT")
                    ? code : "storage";
        }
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
            if(expired()) throw new IOException("AUTH");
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
