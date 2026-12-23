package cz.jirkas.installknowledge;

import java.io.IOException;
import java.net.URI;
import org.json.JSONObject;

/** Optional interop check for an isolated loopback fixture. No credentials in argv or output. */
public final class LoginInterop {
    public static void main(String[] args) {
        String phase = "configuration";
        try {
            if (args.length != 1 || !"127.0.0.1".equals(new URI(args[0]).getHost()))
                throw new IllegalArgumentException();
            String name = System.getenv("QA_LOGIN_NAME"), password = System.getenv("QA_LOGIN_PASSWORD");
            if (name == null || password == null) throw new IllegalArgumentException();
            phase = "login";
            JSONObject config = FeedSource.login(args[0], name, password);
            try {
                phase = "feed";
                JSONObject feed = Feed.check(FeedSource.fetch(config));
                if (!config.getString("account").equals(feed.getString("account")))
                    throw new IllegalStateException();
            } finally {
                FeedSource.logout(config);
            }
            phase = "revocation";
            try {
                FeedSource.fetch(config);
                throw new IllegalStateException();
            } catch (IOException expected) {
                if (!"AUTH".equals(expected.getMessage())) throw expected;
            }
            System.out.println("OK: authenticated feed and revoked session");
        } catch (Exception e) {
            String code = e.getMessage();
            if (code == null || !code.matches("AUTH|SERVER|NETWORK|TLS|RATE|CONFIG|MISSING|FORMAT")) code = "FAILED";
            System.err.println("Interop check failed during " + phase + " (" + code + ")");
            System.exit(1);
        }
    }
}
