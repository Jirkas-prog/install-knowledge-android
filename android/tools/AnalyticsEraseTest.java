package cz.jirkas.installknowledge;

import android.content.SharedPreferences;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.net.URL;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.json.JSONArray;
import org.json.JSONObject;

/** Host-JVM tests of production Analytics with a shared queue and scripted server. */
public final class AnalyticsEraseTest {
    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual))
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }

    private final Map<String,Object> settings = new HashMap<>();
    private final SharedPreferences prefs = (SharedPreferences) Proxy.newProxyInstance(
        getClass().getClassLoader(), new Class<?>[]{SharedPreferences.class, SharedPreferences.Editor.class},
        (proxy, method, args) -> {
            switch (method.getName()) {
                case "edit": return proxy;
                case "remove": settings.remove(args[0]); return proxy;
                case "getString": case "getBoolean": case "getLong":
                    return settings.getOrDefault(args[0], args[1]);
                case "putString": case "putLong": settings.put((String)args[0], args[1]); return proxy;
                case "apply": case "commit": return true;
                default: throw new AssertionError(method);
            }
        });
    private final Ledger queue = new Ledger();
    private final Analytics reader;

    private AnalyticsEraseTest() {
        settings.put("pair", new JSONObject().put("client", "first").toString());
        settings.put("expires", System.currentTimeMillis()/1000L + 900);
        reader = reopen();
        queue.pending.add("old");
        FeedSource.server = (method, body) -> { throw new AssertionError("Unexpected " + method); };
    }
    private Analytics reopen() { return new Analytics(new Library(), queue, prefs); }
    private String erase() { return reader.transfer("erase", "account", null); }

    private void run(String serverResult, String expected) throws Exception {
        equal("ACCOUNT", erase()); // No explicit confirmation.
        equal(List.of("old"), queue.pending);
        equal("", reader.beginErase());
        equal(List.of(), queue.pending);
        equal(true, reader.record("account", "session", "after-confirmation"));
        equal("", reopen().transfer("push", "account", null)); // A pending lifecycle push.
        equal("ACCOUNT", reopen().transfer("erase", "account", null));
        FeedSource.server = (method, body) -> {
            equal("DELETE", method);
            equal(null, body);
            equal(List.of("after-confirmation"), queue.pending);
            reader.record("account", "session", "during-delete");
            if (serverResult.equals("no-confirmation")) return new JSONObject().put("ok", false);
            if (!serverResult.equals("success")) throw new IOException(serverResult);
            return new JSONObject().put("ok", true);
        };
        equal(expected, erase());
        equal(List.of("after-confirmation", "during-delete"), queue.pending);
        equal("ACCOUNT", erase()); // No automatic or duplicate DELETE.
        FeedSource.server = (method, body) -> {
            equal("POST", method);
            equal(List.of("after-confirmation", "during-delete"), body.getJSONArray("events").toList());
            return new JSONObject().put("ok", true);
        };
        equal("", reopen().transfer("push", "account", null));
        equal(List.of(), queue.pending);
    }

    private void switchAccount() {
        equal("", reader.beginErase());
        settings.put("pair", new JSONObject().put("client", "second").toString());
        queue.pending.add("second-account");
        equal("ACCOUNT", erase());
        equal(List.of("second-account"), queue.pending);
    }

    private void localFailure() {
        queue.unavailable = true;
        equal("storage", reader.beginErase());
        equal("ACCOUNT", erase());
        equal(List.of("old"), queue.pending);
    }

    private void runningUpload() {
        FeedSource.server = (method, body) -> {
            equal("POST", method);
            equal(List.of("old"), body.getJSONArray("events").toList());
            equal("", reader.beginErase());
            reader.record("account", "session", "new");
            return new JSONObject().put("ok", true);
        };
        equal("", reader.transfer("push", "account", null));
        equal(List.of("new"), queue.pending);
        FeedSource.server = (method, body) -> {
            equal("DELETE", method);
            return new JSONObject().put("ok", true);
        };
        equal("", erase());
        equal(List.of("new"), queue.pending);
    }

    private JSONObject draft() { return new JSONObject(reopen().feedbackDraft()); }
    private static JSONObject idea(String text) {
        return new JSONObject().put("id","ab".repeat(16)).put("text",text).put("openedAt",1700000000000L)
            .put("context",new JSONObject().put("client","android").put("page","feed").put("view","main")
                .put("source","smb").put("articleId","demo").put("section","").put("articleTitle","Title")
                .put("topic","RF").put("position",1));
    }
    private void feedback() throws Exception {
        settings.put("metrics",false);
        String owner=draft().getString("owner");
        equal(false,owner.isEmpty());
        equal(true,draft().isNull("draft"));
        JSONObject body=idea("Persistent draft");
        equal(true,reader.saveFeedback(owner,body.toString()));
        equal(false,settings.get("feedbackDraft").toString().contains("Persistent draft"));
        equal(false,draft().toString().contains("first"));
        equal(body.toString(),draft().getJSONObject("draft").toString());
        equal(false,reader.saveFeedback(owner,body+" trailing"));
        equal(null,reader.feedbackRequest(owner,body+"\0"));
        equal(null,reader.feedbackRequest(owner," ".repeat(25000)));
        JSONObject request=reader.feedbackRequest(owner,body.toString());
        FeedSource.server=(method,value)->{
            equal("POST",method);
            equal(body.toString(),value.toString());
            throw new IOException("NETWORK");
        };
        equal("NETWORK",reader.sendFeedback(owner,request));
        equal(body.toString(),draft().getJSONObject("draft").toString());
        FeedSource.server=(method,value)->new JSONObject().put("ok",true).put("id","wrong");
        equal("SERVER",reader.sendFeedback(owner,request));
        FeedSource.server=(method,value)->new JSONObject().put("ok","true").put("id",value.get("id"));
        equal("SERVER",reader.sendFeedback(owner,request));
        equal(body.toString(),draft().getJSONObject("draft").toString());
        FeedSource.server=(method,value)->{
            equal(true,reopen().saveFeedback(owner,idea("Edited while sending").toString()));
            return new JSONObject().put("ok",true).put("id",value.get("id"));
        };
        equal("",reader.sendFeedback(owner,request));
        equal("Edited while sending",draft().getJSONObject("draft").getString("text"));
        FeedSource.server=(method,value)->new JSONObject().put("ok",true).put("id",value.get("id"));
        equal("",reader.sendFeedback(owner,draft().getJSONObject("draft")));
        equal(true,draft().isNull("draft")); // No WebView callback needed.
        equal(List.of("old"),queue.pending);
    }
    private void feedbackSwitch() throws Exception {
        String owner=draft().getString("owner");
        JSONObject body=idea("Private");
        equal(true,reader.saveFeedback(owner,body.toString()));
        JSONObject queued=reader.feedbackRequest(owner,body.toString());
        FeedSource.server=(method,value)->{
            reader.unpair();
            equal("",draft().getString("owner"));
            equal(false,settings.containsKey("feedbackDraft"));
            equal(false,reader.saveFeedback("",body.toString()));
            equal(null,reader.feedbackRequest("",body.toString()));
            settings.put("pair",new JSONObject().put("client","second").toString());
            equal(true,draft().isNull("draft"));
            String next=draft().getString("owner");
            equal(false,owner.equals(next));
            equal(true,reader.saveFeedback(next,body.toString()));
            return new JSONObject().put("ok",true).put("id",value.get("id"));
        };
        equal("ACCOUNT",reader.sendFeedback(owner,queued));
        FeedSource.server=(method,value)->{throw new AssertionError("Wrong pairing");};
        equal("ACCOUNT",reader.sendFeedback(owner,queued));
        equal(null,reader.feedbackRequest(owner,body.toString()));
        equal(false,reader.saveFeedback(owner,""));
        equal(false,reader.saveFeedback(owner,idea("Stale").toString()));
        equal(body.toString(),draft().getJSONObject("draft").toString());
        equal(true,reader.saveFeedback(draft().getString("owner"),""));
        equal(true,draft().isNull("draft"));
    }

    private void sessions() throws Exception {
        reader.unpair();
        JSONObject first = new JSONObject().put("host","https://fixture.invalid").put("secret","x".repeat(43))
                .put("account","one").put("name","Tereza Černá").put("pin","a".repeat(64))
                .put("password","must not be persisted").put("expires",System.currentTimeMillis()/1000L+3600);
        FeedSource.server=(method,value)->new JSONObject().put("ok",true);
        reader.pair(first);
        String generation=reader.generation(), scope=reader.localScope("bundled");
        equal(false,scope.equals("bundled"));
        equal(false,reader.session().has("password"));
        equal("Tereza Černá",reader.status(new JSONObject()).getString("account"));
        equal(false,reader.status(new JSONObject()).toString().contains("x".repeat(43)));
        equal(false,settings.toString().contains("x".repeat(43)));
        equal(false,settings.toString().contains("must not be persisted"));
        reader.record("bundled","a","private");
        try { reader.pair(first); throw new AssertionError(); }
        catch(IOException expected) { equal("ACCOUNT",expected.getMessage()); }
        equal(true,reader.unpair(generation));
        equal("bundled",reader.localScope("bundled"));
        equal(List.of(),queue.pending);
        reader.pair(first.put("account","two").put("name","Druhý uživatel"));
        equal(false,scope.equals(reader.localScope("bundled")));
        equal(false,reader.unpair(generation));
        equal(true,reader.paired());
        settings.put("expires",1L);
        equal(true,reader.expired());
        equal(false,reader.record("bundled","b","expired"));
        equal("AUTH",reader.transfer("push","account",null));
        try { reader.session(); throw new AssertionError(); }
        catch(IOException expected) { equal("AUTH",expected.getMessage()); }
    }
    public static void main(String[] args) throws Exception {
        new AnalyticsEraseTest().run("success", "");
        new AnalyticsEraseTest().run("NETWORK", "ERASE");
        new AnalyticsEraseTest().run("no-confirmation", "ERASE");
        new AnalyticsEraseTest().run("AUTH", "AUTH");
        new AnalyticsEraseTest().switchAccount();
        new AnalyticsEraseTest().localFailure();
        new AnalyticsEraseTest().runningUpload();
        new AnalyticsEraseTest().feedback();
        new AnalyticsEraseTest().feedbackSwitch();
        new AnalyticsEraseTest().sessions();
        System.out.println("OK: 7 erase scenarios, feedback drafts, acknowledgements and account switches");
    }
}

// These stand-ins are compiled only into the isolated test directory.
final class Ledger {
    final List<String> pending = new ArrayList<>();
    boolean unavailable;
    void clear(boolean legacy) {
        if (legacy) throw new AssertionError("Legacy events must be preserved");
        if (unavailable) throw new IllegalStateException();
        pending.clear();
    }
    int count(boolean legacy) { return legacy ? 1 : pending.size(); }
    void record(String scope, String session, String value) { pending.add(value); }
    JSONArray batch() { return new JSONArray(pending); }
    void acknowledge(JSONArray batch) { pending.removeAll(batch.toList()); }
    void prune() {}
    void migrate() { throw new AssertionError(); }
}

final class Library {
    // Opaque handles stand in for the device's Android Keystore.
    private static final List<String> sealed = new ArrayList<>();
    JSONObject open(JSONObject data) {
        return data.has("handle") ? new JSONObject(sealed.get(data.getInt("handle"))) : data;
    }
    JSONObject seal(JSONObject data) {
        sealed.add(data.toString());
        return new JSONObject().put("handle",sealed.size()-1);
    }
}

final class FeedSource {
    interface Server { JSONObject reply(String method, JSONObject body) throws Exception; }
    static Server server;
    static void validateFeedback(JSONObject body,boolean draft) { /* See FeedSourceTest. */ }
    static URL haUrl(String host) throws Exception { return new URL(host+"/v1/feed"); }
    static JSONObject analytics(JSONObject cfg, String client, String method, String path, JSONObject body)
            throws Exception {
        if (!(client.equals("first") || client.matches("[a-f0-9]{64}")) || !path.equals(body!=null && body.has("context")
                ? "/v1/feedback" : "/v1/events")) throw new AssertionError();
        return server.reply(method, body);
    }
}
