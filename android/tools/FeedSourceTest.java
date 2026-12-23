package cz.jirkas.installknowledge;

import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.ByteArrayInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import jcifs.DialectVersion;
import jcifs.config.PropertyConfiguration;
import org.json.JSONArray;
import org.json.JSONObject;

/** Host-JVM tests. No external accounts, tokens, data, or network endpoints needed. */
public final class FeedSourceTest {
    private static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    interface Task { void run() throws Exception; }

    private static void fails(String code, Task action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Expected " + code);
        } catch (IOException e) {
            if (!code.equals(e.getMessage())) throw new AssertionError(e);
        }
    }

    private static JSONObject plan() throws Exception {
        return new JSONObject().put("learning",true).put("interval",3).put("limit",2)
                .put("time","08:15").put("keepFavorites",false)
                .put("roles",new JSONObject().put("rf","study").put("svet","fun").put("hidden","off"));
    }
    private static JSONObject mix() throws Exception {
        JSONObject base=plan();
        base.remove("time");
        base.put("id","default").put("name","").put("weighted",false)
                .put("pins",new JSONArray()).put("weights",new JSONObject());
        JSONObject study=new JSONObject(base.toString()).put("id","study").put("name","Před zkouškou")
                .put("pins",new JSONArray().put("rf").put("svet")).put("weighted",true)
                .put("weights",new JSONObject().put("rf",70).put("svet",30).put("hidden",0));
        return new JSONObject().put("active","study").put("profiles",new JSONArray().put(base).put(study))
                .put("snoozed",new JSONObject().put("České téma",System.currentTimeMillis()+7*86400000L));
    }
    private static void profiles() throws Exception {
        check(Feed.settings(plan().put("mix",mix()),true));
        check(!Feed.settings(plan().put("mix",mix().put("active","unknown")),true));
        check(!Feed.settings(plan().put("mix",mix().put("snoozed",new JSONObject().put("RF","never"))),true));
        for (Object[] bad:new Object[][]{{"weights",new JSONObject().put("rf",-1)},
                {"weights",new JSONObject().put("rf",101)},{"weights",new JSONObject().put("rf",8.5)},
                {"weights",new JSONObject().put("rf","10")},{"weights",new JSONObject().put("x/y",20)},
                {"pins",new JSONArray().put("rf").put("rf")},{"pins",new JSONArray().put("t:Test")},
                {"name","DEFAULT"},{"name","Výchozí"},{"id","default"},{"id","x/y"},{"weighted","false"},{"limit",101},{"interval",0},
                {"name","  "},{"name","n".repeat(41)},{"name","A\nB"},{"extra",1}}) {
            JSONObject m=mix();
            m.getJSONArray("profiles").getJSONObject(1).put((String)bad[0],bad[1]);
            check(!Feed.settings(plan().put("mix",m),true));
        }
        JSONObject renamed=mix();
        renamed.getJSONArray("profiles").getJSONObject(0).put("name","Renamed");
        check(!Feed.settings(plan().put("mix",renamed),true));
        JSONObject local=mix();
        JSONObject roles=new JSONObject().put("t:Český jazyk","fun").put("f:rf","study");
        for (int i=0;i<2;i++) local.getJSONArray("profiles").getJSONObject(i).put("roles",roles)
                .put("weights",new JSONObject().put("t:Český jazyk",90).put("f:rf",10))
                .put("pins",new JSONArray().put("t:Český jazyk"));
        check(Feed.settings(plan().put("roles",roles).put("mix",local),false));
        check(!Feed.settings(plan().put("mix",local),true));
    }
    private static void plans(JSONObject sample) throws Exception {
        profiles();
        JSONObject p=plan();
        check(Feed.settings(p,true));
        for(Object[] bad:new Object[][]{{"learning",0},{"keepFavorites","true"},{"limit",-1},
                {"limit",101},{"interval",0},{"interval",51},{"interval",1.25},{"time","3:00"},
                {"time","24:00"},{"time","05:60"},{"roles",new JSONObject().put("rf","invalid")},
                {"roles",new JSONObject().put("x/y","study")},{"extra","unknown"}})
            check(!Feed.settings(plan().put((String)bad[0],bad[1]),true));
        check(Feed.settings(plan().put("roles",new JSONObject().put("t:Český jazyk","off")),false));
        JSONObject card=new JSONObject(sample.toString()).put("type","study").put("sources",new JSONArray());
        JSONObject prefs=new JSONObject().put("settings",p).put("order",new JSONArray()).put("folders",new JSONArray())
                .put("counts",new JSONObject());
        JSONObject feed=new JSONObject().put("version",1).put("articles",new JSONArray()).put("personalization",prefs);
        Feed.check(feed.toString(),true);
        feed.getJSONArray("articles").put(card);
        Feed.check(feed.toString(),true);
        prefs.getJSONArray("order").put(card.getString("id"));
        prefs.put("mix",mix()).put("answers",new JSONObject().put(card.getString("id"),"yes"));
        Feed.check(feed.toString(),true);
        prefs.put("answers",new JSONObject().put("unknown","no"));
        try {Feed.check(feed.toString(),true);throw new AssertionError("Unknown answer card");}
        catch(IllegalArgumentException expected) {}
        prefs.remove("answers");
        prefs.getJSONArray("order").put(card.getString("id"));
        try {Feed.check(feed.toString(),true);throw new AssertionError("Duplicate plan ID");}
        catch(IllegalArgumentException expected) {}
        prefs.put("order",new JSONArray().put("inaccessible"));
        try {Feed.check(feed.toString(),true);throw new AssertionError("Unknown plan ID");}
        catch(IllegalArgumentException expected) {}
    }

    private static void learning(String filename) throws Exception {
        String raw = new String(java.nio.file.Files.readAllBytes(java.nio.file.Paths.get(filename)), StandardCharsets.UTF_8);
        JSONObject root = Feed.check(raw);
        JSONObject first = root.getJSONArray("articles").getJSONObject(0);
        plans(first);
        JSONObject study = first.getJSONObject("learning");
        check(study.getInt("level") == 3 && study.getJSONArray("aliases").length() > 0);
        first.remove("learning");
        Feed.check(root.toString());
        first.put("learning", study);
        for (String name : new String[] {"level", "skill", "concepts", "prerequisites", "aliases"}) {
            Object value = study.get(name);
            Object wrong = name.equals("level") ? Boolean.TRUE : name.equals("skill") ? "guess"
                : name.equals("concepts") ? new JSONArray()
                : name.equals("prerequisites") ? study.getJSONArray("concepts") : new JSONArray().put("VNA").put("vna");
            study.put(name, wrong);
            try {
                Feed.check(root.toString());
                throw new AssertionError("Invalid metadata accepted for " + name);
            } catch (IllegalArgumentException | org.json.JSONException expected) {
                study.put(name, value);
            }
        }
        Feed.check(root.toString());
        System.out.println("OK: learning data, invalid fields, duplicates and legacy feed");
    }

    public static void main(String[] args) throws Exception {
        learning(args[1]);
        JSONObject reader = new JSONObject().put("type","ha").put("host","https://Sample.Invalid:8765/").put("account","one");
        String namespace=Feed.scope(reader);
        check(namespace.equals(Feed.scope(reader.put("host","https://sample.invalid:8765"))));
        check(!namespace.equals(Feed.scope(reader.put("account","two"))));
        check(!namespace.equals(Feed.scope(reader.put("account","one").put("host","https://sample.invalid:8766"))));
        check(!namespace.equals(Feed.scope(reader.put("host","https://other.invalid:8765"))));
        JSONObject github = new JSONObject().put("type", "github").put("repo", "owner/project");
        check(FeedSource.githubUrl(github).toString().equals("https://api.github.com/repos/owner/project/contents/feed.json"));
        github.put("path", "/A B/články/").put("ref", "mobile/day-1");
        check(FeedSource.githubUrl(github).toString().endsWith("/A%20B/%C4%8Dl%C3%A1nky/feed.json?ref=mobile%2Fday-1"));
        for (String invalid : new String[] {"a/../b", "a\\b", "a//b", "./a", "foo\nmore"}) {
            fails("CONFIG", () -> FeedSource.fetch(github.put("path", invalid)));
        }
        fails("CONFIG", () -> FeedSource.fetch(github.put("path", "").put("repo", "evil@example.com/foo")));
        fails("CONFIG", () -> FeedSource.fetch(github.put("repo", "owner/project").put("secret", "a\r\nb")));

        JSONObject smb = new JSONObject().put("type", "smb").put("user", "u").put("secret", "local-test")
                .put("host", "nas.local").put("share", "Knihy").put("path", "Čtení na víkend");
        check(FeedSource.smbUrl(smb).equals("smb://nas.local/Knihy/Čtení na víkend/feed.json"));
        for (String invalid : new String[] {"..", "dir#foo", "a?address=other", "x:y", "path\\sub", "%2e%2e"}) {
            fails("CONFIG", () -> FeedSource.fetch(smb.put("path", invalid)));
        }
        fails("CONFIG", () -> FeedSource.fetch(smb.put("path","").put("host","nas@other")));
        PropertyConfiguration props = FeedSource.smbSettings();
        check(props.isSigningEnforced() && props.isDfsDisabled() && !props.isAllowGuestFallback());
        check(props.getMinimumVersion() == DialectVersion.SMB202 && props.getMaximumVersion() == DialectVersion.SMB302);
        check(props.getConnTimeout() > 0 && props.getResponseTimeout() > 0 && props.isUseSMB2OnlyNegotiation());

        byte[] valid = "\uFEFFčtení".getBytes(StandardCharsets.UTF_8);
        check("čtení".equals(FeedSource.read(new ByteArrayInputStream(valid))));
        fails("UTF8", () -> FeedSource.read(new ByteArrayInputStream(new byte[] {(byte)0x80})));
        fails("LIMIT", () -> FeedSource.read(new ByteArrayInputStream(new byte[FeedSource.MAX_BYTES + 1])));
        check(FeedSource.read(new ByteArrayInputStream(new byte[FeedSource.MAX_BYTES])).length() == FeedSource.MAX_BYTES);
        testTls(args[0]);
        System.out.println("OK: config, GitHub URLs, SMB options, UTF-8/limits, HTTPS auth, certificate, errors, redirects, analytics and feedback");
    }

    private static void testTls(String keystore) throws Exception {
        char[] pass = "test-only".toCharArray();
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (FileInputStream in = new FileInputStream(keystore)) {
            keys.load(in, pass);
        }
        KeyManagerFactory managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        managers.init(keys, pass);
        SSLContext ssl = SSLContext.getInstance("TLS");
        ssl.init(managers.getKeyManagers(), null, null);
        StringBuilder pin = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(keys.getCertificate("fixture").getEncoded()))
            pin.append(String.format("%02x", b & 0xff));
        String token = "localOnly0123456789_test_fixture_";
        AtomicInteger hits = new AtomicInteger();
        AtomicInteger status = new AtomicInteger(200);
        HttpsServer server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(ssl));
        server.createContext("/v1/feed", exchange -> {
            hits.incrementAndGet();
            check(exchange.getRequestHeaders().getFirst("X-Install-Key") == null);
            byte[] data = "{\"version\":1}".getBytes(StandardCharsets.UTF_8);
            int code = ("Bearer " + token).equals(exchange.getRequestHeaders().getFirst("Authorization")) ? status.get() : 401;
            if (code == 302) exchange.getResponseHeaders().set("Location", "/v1/feed?no_redirect");
            exchange.sendResponseHeaders(code, data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        String clientKey = "deaf0123".repeat(8);
        AtomicInteger analyticsHits = new AtomicInteger();
        AtomicReference<String> received = new AtomicReference<>();
        AtomicReference<String> response = new AtomicReference<>("{\"ok\":true}");
        com.sun.net.httpserver.HttpHandler authenticated = exchange -> {
            analyticsHits.incrementAndGet();
            String method = exchange.getRequestMethod();
            byte[] request = exchange.getRequestBody().readAllBytes();
            String media = exchange.getRequestHeaders().getFirst("Content-Type");
            received.set(method + " " + exchange.getRequestURI() + " " + new String(request, StandardCharsets.UTF_8));
            int code = status.get();
            if (!("Bearer " + token).equals(exchange.getRequestHeaders().getFirst("Authorization"))
                    || !clientKey.equals(exchange.getRequestHeaders().getFirst("X-Install-Key"))) code = 401;
            if (exchange.getRequestURI().getPath().equals("/v1/feedback")
                    && !"reader".equals(exchange.getRequestHeaders().getFirst("X-Knowledge-Account"))) code = 403;
            if (method.equals("POST") && !"application/json; charset=utf-8".equals(media)) code = 415;
            if (code == 307) exchange.getResponseHeaders().set("Location", "/v1/feed");
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            byte[] data = response.get().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, data.length);
            try (java.io.OutputStream out = exchange.getResponseBody()) {
                if (data.length <= FeedSource.MAX_BYTES) out.write(data);
            } catch (IOException ignored) {
                // Deliberately rejected large response or non-200 response.
            } finally { exchange.close(); }
        };
        server.createContext("/v1/", authenticated);
        // JDK HttpServer uses the longest prefix, and /v1/feed also prefixes /v1/feedback.
        server.createContext("/v1/feedback", authenticated);
        server.start();
        try {
            String origin = "https://127.0.0.1:" + server.getAddress().getPort();
            JSONObject c = new JSONObject().put("type", "ha").put("secret", token);
            for (String invalid : new String[] {"http://nas", "https://user@nas", "https://nas/p", "https://nas?q=1", "https://nas#f"})
                fails("CONFIG", () -> FeedSource.fetch(c.put("host", invalid)));
            c.put("host", origin + "/");
            fails("TLS", () -> FeedSource.fetch(c));
            fails("CONFIG", () -> FeedSource.fetch(c.put("pin", "abc")));
            fails("TLS", () -> FeedSource.fetch(c.put("pin", String.format("%064d", 0))));
            check(hits.get() == 0);
            check(FeedSource.fetch(c.put("pin", pin.toString())).equals("{\"version\":1}"));
            check(hits.get() == 1);
            fails("AUTH", () -> FeedSource.fetch(c.put("secret", token + "typo")));
            c.put("secret", token);
            status.set(302);
            fails("SERVER", () -> FeedSource.fetch(c));
            check(hits.get() == 3);
            status.set(503);
            fails("MISSING", () -> FeedSource.fetch(c));
            status.set(429);
            fails("RATE", () -> FeedSource.fetch(c));
            status.set(200);
            JSONObject ping = new JSONObject().put("events", new JSONArray());
            JSONObject batch = new JSONObject().put("events", new JSONArray().put(new JSONObject().put("topic", "Příroda")));
            String events = "/v1/events", summary = "/v1/summary?scope=bundled";
            for (String invalid : new String[] {"https://example.org/v1/events", "//example.org", "/v1/events/",
                    "/v1/events?after=-1", "/v1/events?after=9223372036854775808", "/v1/events?after=0#x",
                    "/v1/events?after=0&other=1", "/v1/summary?scope=BUNDLED", "/v1/summary?scope=../",
                    "/v1/summary?scope=bundled\n", "/v1/feed", "/v1/events", "/v1/events%3Fafter=1"}) {
                fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "GET", invalid, null));
            }
            for (String invalid : new String[] {"", "ABCDEF01".repeat(8), clientKey + "\n", clientKey.substring(1)})
                fails("CONFIG", () -> FeedSource.analytics(c, invalid, "POST", events, ping));
            for (String badType : new String[] {"github", "smb", ""})
                fails("CONFIG", () -> FeedSource.analytics(c.put("type", badType), clientKey, "POST", events, ping));
            c.put("type", "ha");
            fails("CONFIG", () -> FeedSource.analytics(c.put("host", origin + "/x"), clientKey, "POST", events, ping));
            c.put("host", origin);
            fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "PUT", events, batch));
            fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "POST", summary, batch));
            fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "POST", events, null));
            fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "POST", events, new JSONObject().put("extra", "text")));
            fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "DELETE", events, ping));
            fails("CONFIG", () -> FeedSource.analytics(c, clientKey, "GET", summary, batch));
            JSONArray tooMany = new JSONArray();
            for (int i = 0; i < 101; i++) tooMany.put(new JSONObject());
            fails("LIMIT", () -> FeedSource.analytics(c, clientKey, "POST", events, new JSONObject().put("events", tooMany)));
            JSONObject tooBig = new JSONObject().put("events", new JSONArray().put(new JSONObject().put("value", "é".repeat(131072))));
            fails("LIMIT", () -> FeedSource.analytics(c, clientKey, "POST", events, tooBig));
            fails("TLS", () -> FeedSource.analytics(c.put("pin", "0".repeat(64)), clientKey, "POST", events, batch));
            check(analyticsHits.get() == 0);
            c.put("pin", pin.toString());
            check(FeedSource.analytics(c, clientKey, "POST", events, ping).getBoolean("ok"));
            check(received.get().equals("POST " + events + " " + ping));
            check(FeedSource.analytics(c, clientKey, "POST", events, batch).getBoolean("ok"));
            check(received.get().equals("POST " + events + " " + batch));
            for (String valid : new String[] {summary, "/v1/summary?scope=account", "/v1/summary?scope=" + "a".repeat(64), events + "?after=0", events + "?after=9999999999"}) {
                check(FeedSource.analytics(c, clientKey, "GET", valid, null).getBoolean("ok"));
                check(received.get().equals("GET " + valid + " "));
            }
            check(FeedSource.analytics(c, clientKey, "DELETE", events, null).getBoolean("ok"));
            check(received.get().equals("DELETE " + events + " "));
            String preferences="/v1/preferences";
            JSONObject config=new JSONObject(c.toString()).put("account","reader");
            JSONObject body=new JSONObject().put("settings",plan());
            fails("CONFIG",()->FeedSource.analytics(config,clientKey,"POST",preferences,batch));
            fails("CONFIG",()->FeedSource.analytics(config,clientKey,"POST",preferences,
                    new JSONObject().put("settings",plan().put("interval",0))));
            response.set(body.toString());
            check(FeedSource.analytics(config,clientKey,"POST",preferences,body).getJSONObject("settings").getInt("limit")==2);
            check(received.get().equals("POST " + preferences + " " + body));
            check(FeedSource.analytics(config,clientKey,"GET",preferences,null).getJSONObject("settings").getBoolean("learning"));
            JSONObject extended=new JSONObject().put("settings",plan().put("mix",mix()));
            FeedSource.analytics(config,clientKey,"POST",preferences,extended);
            check(received.get().equals("POST " + preferences + " " + extended));
            response.set("{\"ok\":true}");
            fails("AUTH", () -> FeedSource.analytics(c, "0".repeat(64), "GET", summary, null));
            int feedsBeforeRedirect = hits.get(), analyticsBeforeRedirect = analyticsHits.get();
            status.set(307);
            fails("SERVER", () -> FeedSource.analytics(c, clientKey, "POST", events, batch));
            check(hits.get() == feedsBeforeRedirect && analyticsHits.get() == analyticsBeforeRedirect + 1);
            status.set(413);
            fails("LIMIT", () -> FeedSource.analytics(c, clientKey, "POST", events, batch));
            status.set(200);
            response.set("{}");
            check(FeedSource.analytics(c, clientKey, "GET", summary, null).length() == 0);
            for (String invalid : new String[]{"[]", "service error", "{\"ok\":true} trailing", "{\"a\":1}\u0000more"}) {
                response.set(invalid);
                fails("SERVER", () -> FeedSource.analytics(c, clientKey, "GET", summary, null));
            }
            response.set("x".repeat(FeedSource.MAX_BYTES + 1));
            fails("LIMIT", () -> FeedSource.analytics(c, clientKey, "GET", summary, null));

            String path = "/v1/feedback", id = "0123456789abcdef".repeat(2);
            JSONObject context = new JSONObject().put("client","android").put("page","browse")
                    .put("view","main").put("source","github").put("section","")
                    .put("articleId","").put("articleTitle","").put("topic","").put("position",0);
            JSONObject idea = new JSONObject().put("id",id).put("openedAt",1700000000000L)
                    .put("text","Námět čtenáře 🔭").put("context",context);
            response.set(new JSONObject().put("ok",true).put("id",id).toString());
            int before = analyticsHits.get();
            fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"POST",path,idea)); // No account.
            c.put("account","reader");
            fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"GET",path,null));
            fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"DELETE",path,null));
            fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"POST",path+"?x",idea));
            fails("CONFIG", () -> FeedSource.analytics(c.put("type","github"),clientKey,"POST",path,idea));
            c.put("type","ha");
            fails("TLS", () -> FeedSource.analytics(c.put("pin","0".repeat(64)),clientKey,"POST",path,idea));
            c.put("pin",pin.toString());
            for (String bad : new String[]{"", "   ", "\u00a0", "🙂".repeat(501), "line\nbreak",
                    "a\rb", "a\u2028b", "a\u2029b", "a\u0085b", "\ud800", "a\tb"})
                fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"POST",path,
                        new JSONObject(idea.toString()).put("text",bad)));
            for (JSONObject bad : new JSONObject[]{
                    new JSONObject(idea.toString()).put("author","other"),
                    new JSONObject(idea.toString()).put("id",id.toUpperCase(java.util.Locale.ROOT)),
                    new JSONObject(idea.toString()).put("id",id.substring(1)),
                    new JSONObject(idea.toString()).put("openedAt",1.3),
                    new JSONObject(idea.toString()).put("openedAt","1700000000000"),
                    new JSONObject(idea.toString()).put("text",true)})
                fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"POST",path,bad));
            for (Object[] bad : new Object[][]{{"token","private"},{"client","web"},{"page","secret"},
                    {"view","invalid"},{"source","nas"},{"section","s".repeat(129)},{"articleId","x".repeat(97)},
                    {"articleTitle","t".repeat(201)},{"topic","t".repeat(65)},{"position",1001},
                    {"position",-1},{"position",true},{"position","2"},{"position",1.1},{"topic",null},
                    {"articleId","../private"},{"articleTitle","Orphan"},{"topic","RF"},{"position",1}}) {
                JSONObject copy = new JSONObject(idea.toString());
                copy.getJSONObject("context").put((String)bad[0],bad[1]);
                fails("CONFIG", () -> FeedSource.analytics(c,clientKey,"POST",path,copy));
            }
            check(analyticsHits.get() == before);
            FeedSource.validateFeedback(new JSONObject(idea.toString()).put("text",""),true);
            FeedSource.validateFeedback(new JSONObject(idea.toString()).put("text","🙂".repeat(500)),false);
            context.put("articleId","rf-01").put("articleTitle","Český titul").put("topic","RF").put("position",1000);
            for (String source : new String[]{"github","ha","smb","starter"}) {
                context.put("source",source);
                check(FeedSource.analytics(c,clientKey,"POST",path,idea).getString("id").equals(id));
                check(received.get().equals("POST " + path + " " + idea));
            }
            for (String view : new String[]{"main","detail","quiz","answer","format","help","topics",
                    "end","config","confirm","history","why"})
                FeedSource.validateFeedback(idea.put("context",context.put("view",view)),false);
            for (String page : new String[]{"browse","feed","library","stats","settings"})
                FeedSource.validateFeedback(idea.put("context",context.put("page",page)),false);
            for (Object[] failure : new Object[][]{{400,"CONFIG"},{401,"AUTH"},{403,"ACCOUNT"},{409,"CONFLICT"},
                    {413,"LIMIT"},{429,"RATE"},{404,"MISSING"},{503,"SERVER"},{307,"SERVER"}}) {
                status.set((int)failure[0]);
                fails((String)failure[1], () -> FeedSource.analytics(c,clientKey,"POST",path,idea));
            }
            check(hits.get() == feedsBeforeRedirect && analyticsHits.get() == before + 13);
            LoginTest.run(server,(java.security.cert.X509Certificate)keys.getCertificate("fixture"),origin,pin.toString());
        } finally {
            server.stop(0);
        }
    }
}
