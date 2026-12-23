package cz.jirkas.installknowledge;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Properties;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import jcifs.CIFSContext;
import jcifs.config.PropertyConfiguration;
import jcifs.context.BaseContext;
import jcifs.smb.NtStatus;
import jcifs.smb.NtlmPasswordAuthenticator;
import jcifs.smb.SmbAuthException;
import jcifs.smb.SmbException;
import jcifs.smb.SmbFile;

/** Fetch on a worker thread. Neither URLs nor upstream exception text reach logs or the UI. */
final class FeedSource {
    static final int MAX_BYTES = 4 * 1024 * 1024;
    static final int MAX_EVENT_BYTES = 256 * 1024;
    static final int MAX_PLAN_BYTES = 1024 * 1024;
    private static final int CONNECT_MS = 8500, READ_MS = 15000;

    private FeedSource() {}

    private static final class Failure extends IOException {
        Failure(String code) { super(code); }
    }

    private static void require(boolean valid) throws Failure {
        if (!valid) throw new Failure("CONFIG");
    }

    static String fetch(JSONObject config) throws IOException {
        try {
            String secret = config.optString("secret", "");
            switch (config.optString("type")) {
                case "github":
                    require(secret.matches("[a-zA-Z0-9._-]{0,512}"));
                    return https(githubUrl(config), secret, "", true);
                case "ha":
                    require(secret.matches("[A-Za-z0-9_-]{32,128}"));
                    return https(haUrl(config.optString("host")), secret, config.optString("pin").trim(), false);
                case "smb":
                    return smb(config, secret);
                default:
                    throw new Failure("CONFIG");
            }
        } catch (Failure e) {
            // Suppressed I/O exceptions from try-with-resources may contain paths.
            throw new IOException(e.getMessage());
        } catch (SSLException e) {
            throw new IOException("TLS");
        } catch (SmbAuthException e) {
            throw new IOException("AUTH");
        } catch (SmbException e) {
            int status = e.getNtStatus();
            if (status == NtStatus.NT_STATUS_OBJECT_NAME_NOT_FOUND || status == NtStatus.NT_STATUS_OBJECT_PATH_NOT_FOUND
                    || status == NtStatus.NT_STATUS_BAD_NETWORK_NAME || status == NtStatus.NT_STATUS_NO_SUCH_FILE)
                throw new IOException("MISSING");
            if (status == NtStatus.NT_STATUS_ACCESS_DENIED || status == NtStatus.NT_STATUS_LOGON_FAILURE)
                throw new IOException("AUTH");
            throw new IOException("SMB");
        } catch (java.net.URISyntaxException | java.net.MalformedURLException | IllegalArgumentException e) {
            throw new IOException("CONFIG");
        } catch (Exception e) {
            throw new IOException("NETWORK");
        }
    }

    /** The path points to a directory, never to an arbitrary endpoint. */
    private static String directory(String value, boolean github) throws IOException {
        String dir = value.trim().replaceAll("^/+|/+$", "");
        require(dir.length() <= 1024);
        if (dir.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String segment : dir.split("/", -1)) {
            require(!segment.isEmpty() && !segment.equals(".") && !segment.equals("..")
                    && !segment.matches("(?s).*[\\\\\\p{Cntrl}].*"));
            if (!github) smbName(segment);
            out.append(github ? encode(segment) : segment).append('/');
        }
        return out.toString();
    }

    private static String encode(String s) throws IOException {
        return URLEncoder.encode(s, "UTF-8").replace("+", "%20").replace("*", "%2A");
    }

    static URL githubUrl(JSONObject c) throws IOException {
        String repo = c.optString("repo").trim();
        String ref = c.optString("ref").trim();
        require(repo.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_.-]{1,100}")
                && !repo.endsWith("/.") && !repo.endsWith("/..") && ref.length() <= 255);
        return new URL("https://api.github.com/repos/" + repo + "/contents/"
                + directory(c.optString("path"), true) + "feed.json"
                + (ref.isEmpty() ? "" : "?ref=" + encode(ref)));
    }

    static URL haUrl(String base) throws Exception {
        URI u = new URI(base.trim());
        require("https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null
                && u.getRawUserInfo() == null && u.getRawQuery() == null && u.getRawFragment() == null
                && (u.getRawPath().isEmpty() || "/".equals(u.getRawPath()))
                && u.getPort() != 0 && u.getPort() <= 65535);
        return new URI("https", null, u.getHost(), u.getPort(), "/v1/feed", null, null).toURL();
    }

    /** Trust this certificate only for the public SCRAM greeting. Only the SCRAM name and nonce
     * may use this context. Never send a bearer, installation key, password or reading data. */
    private static final class LoginPeer implements X509TrustManager {
        X509Certificate leaf;
        boolean selfSigned;
        @Override public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            if (chain == null || chain.length == 0) throw new CertificateException("TLS");
            X509Certificate cert = chain[0];
            cert.checkValidity();
            try {
                selfSigned = cert.getIssuerX500Principal().equals(cert.getSubjectX500Principal());
                if (selfSigned) {
                    cert.verify(cert.getPublicKey());
                } else {
                    TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                    factory.init((java.security.KeyStore)null);
                    X509TrustManager system = null;
                    for (TrustManager tm : factory.getTrustManagers())
                        if (tm instanceof X509TrustManager) system = (X509TrustManager)tm;
                    if (system == null) throw new CertificateException("TLS");
                    system.checkServerTrusted(chain, authType);
                }
                leaf = cert;
            } catch (java.security.GeneralSecurityException e) { throw new CertificateException("TLS"); }
        }
        @Override public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            throw new CertificateException("TLS");
        }
        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }

    private static JSONObject authResponse(String response) throws Exception {
        JSONTokener tok = new JSONTokener(response);
        JSONObject obj = new JSONObject(tok);
        if (tok.nextClean() != 0 || response.indexOf('\0') >= 0) throw new Failure("SERVER");
        return obj;
    }

    private static String value(JSONObject obj, String key) throws Failure {
        Object field = obj.opt(key);
        if (!(field instanceof String)) throw new Failure("SERVER");
        return (String)field;
    }

    static JSONObject login(String host, String name, String password) throws IOException {
        try (ScramClient scram = new ScramClient(name, password)) {
            URL origin = haUrl(host);
            LoginPeer peer = new LoginPeer();
            byte[] greeting = new JSONObject().put("clientFirst", scram.first()).toString().getBytes(StandardCharsets.UTF_8);
            JSONObject first = authResponse(https(new URL(origin, "/v1/login/start"), "", "", false,
                    "POST", null, greeting, "", peer));
            String challenge = value(first, "challenge");
            if (peer.leaf == null || !challenge.matches("[a-zA-Z0-9_-]{32,128}")) throw new Failure("SERVER");
            // Use this exact leaf for the proof, even if a different leaf has a valid public chain.
            StringBuilder pin = new StringBuilder(64);
            for (byte b : MessageDigest.getInstance("SHA-256").digest(peer.leaf.getEncoded()))
                pin.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
            String proof = scram.respond(value(first, "serverFirst"), ScramClient.binding(peer.leaf));
            byte[] payload = new JSONObject().put("challenge", challenge).put("clientFinal", proof)
                    .toString().getBytes(StandardCharsets.UTF_8);
            JSONObject result = authResponse(https(new URL(origin, "/v1/login/finish"), "", pin.toString(), false,
                    "POST", null, payload, ""));
            scram.verify(value(result, "serverFinal"));
            // No part of the server identity or session becomes usable before mutual authentication.
            String token = value(result, "token"), account = value(result, "account"), display = value(result, "name");
            Object expiry = result.opt("expires");
            if (!token.matches("[A-Za-z0-9_-]{43}") || !account.matches("[a-z0-9][a-z0-9_-]{0,47}")
                    || display.trim().isEmpty() || display.codePointCount(0, display.length()) > 64
                    || display.matches("(?s).*[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}].*")
                    || !(expiry instanceof Integer || expiry instanceof Long)
                    || ((Number)expiry).longValue() <= System.currentTimeMillis() / 1000L)
                throw new Failure("SERVER");
            return new JSONObject().put("type", "ha").put("host", origin.toString().replace("/v1/feed", ""))
                    .put("pin", pin.toString()).put("secret", token).put("account", account)
                    .put("name", display).put("expires", expiry);
        } catch (SSLException | java.security.GeneralSecurityException e) {
            throw new IOException("TLS");
        } catch (java.net.URISyntaxException | java.net.MalformedURLException e) {
            throw new IOException("CONFIG");
        } catch (IOException e) {
            String code = e.getMessage();
            throw new IOException(code != null && code.matches("CONFIG|AUTH|RATE|SERVER|MISSING|LIMIT|TLS")
                    ? code : "NETWORK");
        } catch (Exception | StackOverflowError e) { throw new IOException("SERVER"); }
    }

    /** A feed switch can reference a session, never override any of its credentials. */
    static JSONObject useSession(JSONObject request, JSONObject stored) throws IOException {
        if (request != null && (request.length() != 2 || !"ha".equals(request.opt("type"))
                || !Boolean.TRUE.equals(request.opt("useSession")))) throw new IOException("CONFIG");
        if (stored == null || !"ha".equals(stored.opt("type"))
                || !stored.optString("pin").matches("[0-9a-f]{64}")
                || !stored.optString("secret").matches("[A-Za-z0-9_-]{43}")
                || !stored.optString("account").matches("[a-z0-9][a-z0-9_-]{0,47}")
                || stored.optLong("expires") <= System.currentTimeMillis() / 1000L) throw new IOException("AUTH");
        return stored;
    }

    static void logout(JSONObject config) throws IOException {
        try {
            require(config != null && "ha".equals(config.opt("type")) && config.optString("secret").matches("[A-Za-z0-9_-]{43}")
                    && config.optString("pin").matches("[0-9a-f]{64}"));
            URL url = new URL(haUrl(config.getString("host")), "/v1/logout");
            String result = https(url, config.getString("secret"), config.getString("pin"), false,
                    "POST", null, "{}".getBytes(StandardCharsets.UTF_8), "");
            if (!Boolean.TRUE.equals(authResponse(result).opt("ok"))) throw new Failure("SERVER");
        } catch (Failure e) {
            if (!"AUTH".equals(e.getMessage())) throw new IOException(e.getMessage());
        } catch (SSLException e) { throw new IOException("TLS"); }
        catch (Exception | StackOverflowError e) { throw new IOException("NETWORK"); }
    }

    private static String feedbackLine(Object value, int limit, boolean required) throws Failure {
        require(value instanceof String);
        String s = (String) value;
        require(s.length() <= limit); // Match HTML maxlength and the server's UTF-16 limits.
        boolean words = false;
        for (int i = 0; i < s.length();) {
            int cp = s.codePointAt(i);
            require(!Character.isISOControl(cp) && cp != 0x2028 && cp != 0x2029
                    && Character.getType(cp) != Character.SURROGATE);
            if (!Character.isWhitespace(cp) && !Character.isSpaceChar(cp)) words = true;
            i += Character.charCount(cp);
        }
        require(!required || words);
        return s;
    }

    private static void feedbackNumber(Object value, long min, long max) throws Failure {
        require(value instanceof Integer || value instanceof Long);
        long n = ((Number) value).longValue();
        require(n >= min && n <= max);
    }

    /** A draft never contains an author, source credentials or arbitrary UI state. */
    static void validateFeedback(JSONObject body, boolean draft) throws IOException {
        require(body != null && body.length() == 4 && body.opt("id") instanceof String
                && body.optString("id").matches("[a-f0-9]{32}"));
        feedbackLine(body.opt("text"), 1000, !draft);
        feedbackNumber(body.opt("openedAt"), 1, 9007199254740991L);
        JSONObject c = body.optJSONObject("context");
        require(c != null && c.length() == 9 && "android".equals(c.opt("client")));
        require(feedbackLine(c.opt("page"), 8, true).matches("browse|feed|library|stats|settings"));
        require(feedbackLine(c.opt("view"), 8, true).matches(
                "main|detail|quiz|answer|format|help|topics|end|config|confirm|history|why"));
        require(feedbackLine(c.opt("source"), 7, true).matches("ha|starter|github|smb"));
        feedbackLine(c.opt("section"), 128, false);
        String id = feedbackLine(c.opt("articleId"), 96, false);
        String title = feedbackLine(c.opt("articleTitle"), 200, false);
        String topic = feedbackLine(c.opt("topic"), 64, false);
        feedbackNumber(c.opt("position"), 0, 1000);
        require(id.isEmpty() ? title.isEmpty() && topic.isEmpty() && c.optInt("position") == 0
                : id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}"));
    }

    /** Only the configured HA add-on may receive events or explicit reader feedback. */
    static JSONObject analytics(JSONObject config, String clientKey, String method, String path, JSONObject body)
            throws IOException {
        try {
            require(config != null && "ha".equals(config.optString("type")));
            String token = config.optString("secret", "");
            require(token.matches("[A-Za-z0-9_-]{32,128}") && clientKey != null && clientKey.matches("[a-f0-9]{64}"));
            require(path != null && path.length() <= 96);
            byte[] payload = null;
            if ("POST".equals(method)) {
                if (path.equals("/v1/preferences")) {
                    require(config.opt("account") instanceof String && !config.optString("account").isEmpty());
                    require(body != null && body.length()==1 && Feed.settings(body.optJSONObject("settings"),true));
                } else if (path.equals("/v1/feedback")) {
                    require(config.opt("account") instanceof String && !config.optString("account").isEmpty());
                    validateFeedback(body, false);
                } else {
                    require(path.equals("/v1/events") && body != null && body.length() == 1);
                    JSONArray events = body.optJSONArray("events");
                    require(events != null);
                    if (events.length() > 100) throw new Failure("LIMIT");
                    for (int i = 0; i < events.length(); i++) require(events.optJSONObject(i) != null);
                }
                String json = body.toString();
                require(json != null);
                payload = json.getBytes(StandardCharsets.UTF_8);
                if (payload.length > (path.equals("/v1/preferences") ? MAX_PLAN_BYTES : MAX_EVENT_BYTES)) throw new Failure("LIMIT");
            } else {
                require(body == null);
                if ("GET".equals(method)) {
                    if (path.equals("/v1/preferences")) {
                        require(config.opt("account") instanceof String && !config.optString("account").isEmpty());
                    } else if (path.matches("/v1/events\\?after=[0-9]{1,19}")) {
                        // Only nonnegative signed 64-bit cursors are valid database IDs.
                        Long.parseLong(path.substring(path.indexOf('=') + 1));
                    } else {
                        require(path.matches("/v1/summary\\?scope=(?:account|bundled|[a-f0-9]{64})"));
                    }
                } else {
                    require("DELETE".equals(method) && path.equals("/v1/events"));
                }
            }
            URL endpoint = new URL(haUrl(config.optString("host")), path);
            String response = https(endpoint, token, config.optString("pin").trim(), false, method, clientKey, payload, config.optString("account"));
            try {
                JSONTokener tok = new JSONTokener(response);
                JSONObject result = new JSONObject(tok);
                if (tok.nextClean() != 0 || response.indexOf('\0') >= 0) throw new Failure("SERVER");
                return result;
            } catch (org.json.JSONException | StackOverflowError e) {
                throw new Failure("SERVER");
            }
        } catch (Failure e) {
            throw new IOException(e.getMessage());
        } catch (SSLException e) {
            throw new IOException("TLS");
        } catch (java.net.URISyntaxException | java.net.MalformedURLException | IllegalArgumentException e) {
            throw new IOException("CONFIG");
        } catch (Exception e) {
            throw new IOException("NETWORK");
        }
    }

    private static String https(URL url, String token, String pin, boolean github) throws Exception {
        return https(url, token, pin, github, "GET", null, null, "");
    }

    private static String https(URL url, String token, String pin, boolean github,
                                String method, String clientKey, byte[] payload, String account) throws Exception {
        return https(url, token, pin, github, method, clientKey, payload, account, null);
    }

    private static String https(URL url, String token, String pin, boolean github, String method,
                                String clientKey, byte[] payload, String account, LoginPeer peer) throws Exception {
        HttpsURLConnection con = (HttpsURLConnection) url.openConnection();
        try {
            con.setInstanceFollowRedirects(false);
            con.setRequestMethod(method);
            con.setUseCaches(false);
            con.setConnectTimeout(CONNECT_MS);
            con.setReadTimeout(READ_MS);
            if (peer != null) {
                require(!github && token.isEmpty() && pin.isEmpty() && clientKey == null && account.isEmpty()
                        && "/v1/login/start".equals(url.getPath()) && "POST".equals(method));
                SSLContext ssl = SSLContext.getInstance("TLS");
                ssl.init(null, new TrustManager[] { peer }, null);
                con.setSSLSocketFactory(ssl.getSocketFactory());
                con.setHostnameVerifier((hostname, session) -> {
                    if (!url.getHost().equalsIgnoreCase(hostname)) return false;
                    try {
                        return peer.leaf != null && peer.leaf.equals(session.getPeerCertificates()[0])
                                && (peer.selfSigned || HttpsURLConnection.getDefaultHostnameVerifier().verify(hostname, session));
                    } catch (Exception invalid) { return false; }
                });
            } else if (!pin.isEmpty()) {
                // For a private/self-signed installation, the verified leaf fingerprint is
                // the trust anchor. Check it in the handshake before sending credentials.
                PinnedLeaf verifier = new PinnedLeaf(pin);
                SSLContext ssl = SSLContext.getInstance("TLS");
                ssl.init(null, new TrustManager[] { verifier }, null);
                con.setSSLSocketFactory(ssl.getSocketFactory());
                con.setHostnameVerifier((hostname, session) -> {
                    if (!url.getHost().equalsIgnoreCase(hostname)) return false;
                    try {
                        verifier.verify((X509Certificate) session.getPeerCertificates()[0]);
                        return true;
                    } catch (Exception invalid) {
                        return false;
                    }
                });
            }
            con.setRequestProperty("User-Agent", "Install-Knowledge-Android/1");
            con.setRequestProperty("Accept", github ? "application/vnd.github.raw+json" : "application/json");
            if (github) con.setRequestProperty("X-GitHub-Api-Version", "2026-03-10");
            if (!token.isEmpty()) con.setRequestProperty("Authorization", "Bearer " + token);
            if (clientKey != null) con.setRequestProperty("X-Install-Key", clientKey);
            if (!account.isEmpty()) {
                require(account.matches("[a-z0-9][a-z0-9_-]{0,47}"));
                con.setRequestProperty("X-Knowledge-Account", account);
            }
            if (payload != null) {
                con.setDoOutput(true);
                con.setFixedLengthStreamingMode(payload.length);
                con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream out = con.getOutputStream()) {
                    out.write(payload);
                }
            }
            int code = con.getResponseCode();
            if (peer != null && (peer.leaf == null || !peer.leaf.equals(con.getServerCertificates()[0])))
                throw new Failure("TLS");
            if (code == 429 || (code == 403 && "0".equals(con.getHeaderField("X-RateLimit-Remaining"))))
                throw new Failure("RATE");
            if (code == 403 && "/v1/feedback".equals(url.getPath())) throw new Failure("ACCOUNT");
            if (code == 401 || code == 403) throw new Failure("AUTH");
            if ((code == 400 || code == 409 || code == 422) && "/v1/preferences".equals(url.getPath()))
                throw new Failure("CONFIG");
            if ("/v1/feedback".equals(url.getPath())) {
                if (code == 409) throw new Failure("CONFLICT");
                if (code == 400) throw new Failure("CONFIG");
            }
            if (code == 413) throw new Failure("LIMIT");
            if (code == 404 || (!github && clientKey == null && code == 503)) throw new Failure("MISSING");
            if (code != 200) throw new Failure("SERVER");
            int limit = url.getPath().startsWith("/v1/login/") ? 8192 : MAX_BYTES;
            if (con.getContentLengthLong() > limit) throw new Failure("LIMIT");
            try (InputStream input = con.getInputStream()) {
                return read(input, limit);
            }
        } finally {
            con.disconnect();
        }
    }

    private static final class PinnedLeaf implements X509TrustManager {
        private final byte[] expected = new byte[32];

        PinnedLeaf(String pin) throws Failure {
            require(pin.matches("(?i)[0-9a-f]{64}|(?:[0-9a-f]{2}:){31}[0-9a-f]{2}"));
            String hex = pin.replace(":", "");
            for (int i = 0; i < expected.length; i++)
                expected[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        }

        void verify(X509Certificate leaf) throws CertificateException {
            leaf.checkValidity();
            try {
                byte[] actual = MessageDigest.getInstance("SHA-256").digest(leaf.getEncoded());
                if (!MessageDigest.isEqual(expected, actual)) throw new CertificateException("TLS");
            } catch (java.security.NoSuchAlgorithmException e) {
                throw new CertificateException("TLS");
            }
        }

        @Override public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            if (chain == null || chain.length == 0) throw new CertificateException("TLS");
            verify(chain[0]);
        }

        @Override public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
            throw new CertificateException("TLS");
        }

        @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
    }

    private static void smbName(String s) throws Failure {
        // jcifs parses ?server= and ?address= as connection overrides. Never accept them.
        require(!s.isEmpty() && s.length() <= 255 && !s.endsWith(".") && !s.endsWith(" ")
                && !s.matches("(?s).*[\\\\/:?*\"<>|#%\\p{Cntrl}].*"));
    }

    static String smbUrl(JSONObject c) throws IOException {
        String host = c.optString("host").trim();
        String share = c.optString("share").trim();
        require(host.matches("[a-zA-Z0-9][a-zA-Z0-9._-]{0,252}(:[0-9]{1,5})?") && !host.contains(".."));
        int separator = host.indexOf(':');
        if (separator >= 0) {
            int port = Integer.parseInt(host.substring(separator + 1));
            require(port >= 1 && port <= 65535);
        }
        smbName(share);
        return "smb://" + host + "/" + share + "/" + directory(c.optString("path"), false) + "feed.json";
    }

    static PropertyConfiguration smbSettings() throws Exception {
        Properties p = new Properties();
        p.setProperty("jcifs.resolveOrder", "DNS");
        p.setProperty("jcifs.smb.client.minVersion", "SMB202");
        p.setProperty("jcifs.smb.client.maxVersion", "SMB302");
        p.setProperty("jcifs.smb.client.useSMB2Negotiation", "true");
        p.setProperty("jcifs.smb.client.signingEnforced", "true");
        p.setProperty("jcifs.smb.client.dfs.disabled", "true");
        p.setProperty("jcifs.smb.client.allowGuestFallback", "false");
        p.setProperty("jcifs.smb.client.port139.enabled", "false");
        p.setProperty("jcifs.smb.lmCompatibility", "5");
        p.setProperty("jcifs.smb.client.maxRequestRetries", "1");
        p.setProperty("jcifs.smb.client.connTimeout", String.valueOf(CONNECT_MS));
        p.setProperty("jcifs.smb.client.responseTimeout", String.valueOf(READ_MS));
        p.setProperty("jcifs.smb.client.soTimeout", String.valueOf(READ_MS));
        return new PropertyConfiguration(p);
    }

    private static String smb(JSONObject c, String password) throws Exception {
        String user = c.optString("user").trim();
        String domain = c.optString("domain").trim();
        require(!user.isEmpty() && !password.isEmpty());
        String url = smbUrl(c);
        CIFSContext base = new BaseContext(smbSettings());
        try {
            CIFSContext ctx = base.withCredentials(new NtlmPasswordAuthenticator(domain, user, password));
            try (SmbFile file = new SmbFile(url, ctx); InputStream in = file.getInputStream()) {
                return read(in);
            }
        } finally {
            base.close();
        }
    }

    static String read(InputStream input) throws IOException { return read(input, MAX_BYTES); }

    private static String read(InputStream input, int limit) throws IOException {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        byte[] chunk = new byte[16384];
        long started = System.nanoTime();
        for (int n; (n = input.read(chunk)) != -1;) {
            if (Thread.currentThread().isInterrupted() || System.nanoTime() - started > 45_000_000_000L)
                throw new Failure("NETWORK");
            if (buffer.size() + n > limit) throw new Failure("LIMIT");
            buffer.write(chunk, 0, n);
        }
        try {
            String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(buffer.toByteArray())).toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new Failure("UTF8");
        }
    }
}
