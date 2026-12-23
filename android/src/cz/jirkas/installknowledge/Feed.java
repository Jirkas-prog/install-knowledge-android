package cz.jirkas.installknowledge;

import org.json.*;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;

final class Feed {
    static final int LIMIT = 4194304;
    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("FORMAT");
    }
    static boolean link(String s) {
        try {
            URI u = new URI(s);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null
                && u.getRawUserInfo() == null && u.getPort()!=0 && u.getPort()<=65535 && s.length() <= 2048 && !s.contains("\\");
        } catch (Exception e) { return false; }
    }
    private static String field(JSONObject obj, String key, int max) throws JSONException {
        Object v = obj.get(key);
        require(v instanceof String);
        String s = (String)v;
        require(!s.trim().isEmpty() && s.length() <= max && s.indexOf('\0') == -1);
        return s;
    }
    static JSONObject check(String raw) throws JSONException {
        require(raw.getBytes(StandardCharsets.UTF_8).length <= LIMIT);
        JSONTokener tok = new JSONTokener(raw);
        JSONObject root = new JSONObject(tok);
        require(tok.nextClean() == 0 && Integer.valueOf(1).equals(root.get("version")));
        JSONArray articles = root.getJSONArray("articles");
        require(articles.length() > 0 && articles.length() <= 1000);
        HashSet<String> ids = new HashSet<>();
        for (int i=0; i<articles.length(); i++) {
            JSONObject a = articles.getJSONObject(i);
            String id = field(a,"id",96);
            require(id.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,95}") && ids.add(id));
            field(a,"topic",64); field(a,"title",200); field(a,"summary",800);
            field(a,"body",12000); field(a,"question",600); field(a,"answer",2000);
            if (a.has("tags")) {
                JSONArray tags = a.getJSONArray("tags");
                require(tags.length() <= 12);
                for (int j=0; j<tags.length(); j++) {
                    Object tag=tags.get(j);
                    require(tag instanceof String && !tag.toString().trim().isEmpty() && tag.toString().length()<=96);
                }
            }
            if (a.has("folder")) field(a,"folder",48);
            JSONArray sources = a.getJSONArray("sources");
            require(sources.length() >= 1 && sources.length() <= 5);
            for (int j=0; j<sources.length(); j++) {
                JSONObject source = sources.getJSONObject(j);
                field(source,"title",300); require(link(field(source,"url",2048)));
            }
        }
        return root;
    }
    static String scope(JSONObject cfg) throws Exception {
        JSONArray fields = new JSONArray();
        for(String key : new String[]{"type","host","share","domain","user","repo","ref","path"})
            fields.put(cfg.optString(key,"").trim());
        if ("ha".equals(cfg.optString("type")) && cfg.has("account")) fields.put(cfg.getString("account"));
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(fields.toString().getBytes(StandardCharsets.UTF_8));
        StringBuilder id = new StringBuilder();
        for(byte b:digest) id.append(String.format(Locale.ROOT,"%02x",b & 255));
        return id.toString();
    }
}
