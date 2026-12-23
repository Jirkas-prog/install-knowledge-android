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
                case "putLong": settings.put((String)args[0], args[1]); return proxy;
                case "apply": case "commit": return true;
                default: throw new AssertionError(method);
            }
        });
    private final Ledger queue = new Ledger();
    private final Analytics reader;

    private AnalyticsEraseTest() {
        settings.put("pair", new JSONObject().put("client", "first").toString());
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

    public static void main(String[] args) throws Exception {
        new AnalyticsEraseTest().run("success", "");
        new AnalyticsEraseTest().run("NETWORK", "ERASE");
        new AnalyticsEraseTest().run("no-confirmation", "ERASE");
        new AnalyticsEraseTest().run("AUTH", "AUTH");
        new AnalyticsEraseTest().switchAccount();
        new AnalyticsEraseTest().localFailure();
        new AnalyticsEraseTest().runningUpload();
        System.out.println("OK: 7 erase scenarios, no external services");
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
    JSONObject open(JSONObject data) { return data; }
    JSONObject seal(JSONObject data) { throw new AssertionError(); }
}

final class FeedSource {
    interface Server { JSONObject reply(String method, JSONObject body) throws Exception; }
    static Server server;
    static URL haUrl(String host) { throw new AssertionError(); }
    static JSONObject analytics(JSONObject cfg, String client, String method, String path, JSONObject body)
            throws Exception {
        if (!client.equals("first") || !path.equals("/v1/events")) throw new AssertionError();
        return server.reply(method, body);
    }
}
