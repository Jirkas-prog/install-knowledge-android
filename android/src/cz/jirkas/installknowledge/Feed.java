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
    private static HashSet<String> labels(JSONObject data, String field, int min, int max) throws JSONException {
        JSONArray values = data.getJSONArray(field);
        require(values.length() >= min && values.length() <= max);
        HashSet<String> unique = new HashSet<>();
        for (int i=0; i<values.length(); i++) {
            Object value = values.get(i);
            require(value instanceof String);
            String text = ((String)value).trim();
            require(!text.isEmpty() && text.codePointCount(0, text.length()) <= 48
                && !text.matches("(?s).*[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}].*"));
            String normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            require(unique.add(normalized));
        }
        return unique;
    }
    private static void learning(JSONObject data) throws JSONException {
        Object level = data.get("level");
        require(data.length() == 5 && level instanceof Integer && (int)level >= 1 && (int)level <= 3);
        require(field(data,"skill",16).matches("interpret|calculate|diagnose|compare|explain|design"));
        HashSet<String> concepts = labels(data,"concepts",1,3);
        require(java.util.Collections.disjoint(concepts, labels(data,"prerequisites",0,3)));
        labels(data,"aliases",0,4);
    }
    private static boolean integer(Object value, int min, int max) {
        return value instanceof Integer && (int)value >= min && (int)value <= max;
    }
    private static boolean groupId(String id, boolean server) {
        if (server) return id.matches("[a-z0-9][a-z0-9_-]{0,47}");
        return id.length() > 2 && id.length() <= 70 && (id.startsWith("f:") || id.startsWith("t:"))
                && !id.substring(2).trim().isEmpty() && id.indexOf('\0') == -1;
    }
    private static boolean selections(JSONObject s, boolean server) {
        if (!(s.opt("learning") instanceof Boolean) || !(s.opt("keepFavorites") instanceof Boolean)
                || !integer(s.opt("interval"), 1, 50) || !integer(s.opt("limit"), 0, 100)) return false;
        JSONObject roles=s.optJSONObject("roles");
        if (roles==null || roles.length()>1000) return false;
        java.util.Iterator<String> names=roles.keys();
        while (names.hasNext()) {
            String id=names.next();
            if (!groupId(id,server) || !(roles.opt(id) instanceof String)
                    || !roles.optString(id).matches("fun|study|off")) return false;
        }
        return true;
    }
    // Existing servers know the six basic settings. New ones also accept the reader's
    // profile collection on save and return it alongside settings for older phones.
    static boolean settings(JSONObject s, boolean server) {
        return s!=null && s.length()==(s.has("mix")?7:6) && selections(s,server)
                && s.opt("time") instanceof String
                && s.optString("time").matches("(?:[01][0-9]|2[0-3]):[0-5][0-9]")
                && (!s.has("mix") || mix(s.optJSONObject("mix"),server));
    }
    private static boolean mix(JSONObject value, boolean server) {
        if (value==null || value.length()!=3 || !(value.opt("active") instanceof String)) return false;
        JSONArray list=value.optJSONArray("profiles");
        JSONObject snoozed=value.optJSONObject("snoozed");
        if (list==null || list.length()<1 || list.length()>12 || snoozed==null || snoozed.length()>100) return false;
        HashSet<String> ids=new HashSet<>(), names=new HashSet<>();
        for (int i=0;i<list.length();i++) {
            JSONObject p=list.optJSONObject(i);
            if (p==null || p.length()!=10 || !selections(p,server)
                    || !(p.opt("weighted") instanceof Boolean) || !(p.opt("name") instanceof String)
                    || !(p.opt("id") instanceof String)) return false;
            String id=p.optString("id"), name=p.optString("name");
            if (!id.matches("[a-z0-9][a-z0-9_-]{0,31}") || !ids.add(id)
                    || name.length()>40
                    || name.matches("(?s).*[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Zl}\\p{Zp}].*")) return false;
            String normalized=java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFKC)
                    .trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
            if (normalized.isEmpty() != id.equals("default") || normalized.equals("default")
                    || normalized.equals("výchozí") || !names.add(normalized)) return false;
            JSONObject weights=p.optJSONObject("weights");
            JSONArray pins=p.optJSONArray("pins");
            if (weights==null || weights.length()>1000 || pins==null || pins.length()>8) return false;
            java.util.Iterator<String> keys=weights.keys();
            while(keys.hasNext()) {
                String key=keys.next();
                if(!groupId(key,server) || !integer(weights.opt(key),0,100)) return false;
            }
            HashSet<String> unique=new HashSet<>();
            for(int n=0;n<pins.length();n++) {
                Object pin=pins.opt(n);
                if(!(pin instanceof String) || !groupId((String)pin,server) || !unique.add((String)pin)) return false;
            }
        }
        if (!ids.contains("default") || !ids.contains(value.optString("active"))) return false;
        java.util.Iterator<String> topics=snoozed.keys();
        while(topics.hasNext()) {
            String topic=topics.next();
            Object expires=snoozed.opt(topic);
            if (topic.trim().isEmpty() || topic.length()>64 || topic.indexOf('\0')!=-1
                    || !(expires instanceof Long || expires instanceof Integer)
                    || ((Number)expires).longValue()<=0 || ((Number)expires).longValue()>8640000000000000L) return false;
        }
        return true;
    }
    static JSONObject check(String raw) throws JSONException {
        return check(raw, false);
    }
    static JSONObject check(String raw, boolean server) throws JSONException {
        require(raw.getBytes(StandardCharsets.UTF_8).length <= LIMIT);
        JSONTokener tok = new JSONTokener(raw);
        JSONObject root = new JSONObject(tok);
        require(tok.nextClean() == 0 && Integer.valueOf(1).equals(root.get("version")));
        JSONArray articles = root.getJSONArray("articles");
        require((server || articles.length() > 0) && articles.length() <= 1000);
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
            if (a.has("learning")) learning(a.getJSONObject("learning"));
            if (a.has("folder")) field(a,"folder",48);
            JSONArray sources = a.getJSONArray("sources");
            require((server || sources.length() >= 1 || "study".equals(a.opt("type")) || "article".equals(a.opt("type")))
                    && sources.length() <= 5);
            for (int j=0; j<sources.length(); j++) {
                JSONObject source = sources.getJSONObject(j);
                field(source,"title",300); require(link(field(source,"url",2048)));
            }
        }
        if (server && root.has("personalization")) {
            JSONObject plan=root.getJSONObject("personalization");
            require(settings(plan.optJSONObject("settings"),true));
            require(plan.optJSONArray("folders")!=null && plan.optJSONObject("counts")!=null);
            if (plan.has("mix")) require(mix(plan.optJSONObject("mix"),true));
            if (plan.has("answers")) {
                JSONObject answers=plan.getJSONObject("answers");
                java.util.Iterator<String> keys=answers.keys();
                while(keys.hasNext()) {
                    String key=keys.next();
                    require(ids.contains(key) && ("yes".equals(answers.opt(key)) || "no".equals(answers.opt(key))));
                }
            }
            JSONArray order=plan.getJSONArray("order");
            // A missing list on a legacy server is different from an intentionally empty list.
            require(order.length()<=ids.size());
            for (int i=0;i<order.length();i++) require(order.get(i) instanceof String && ids.remove(order.getString(i)));
        }
        return root;
    }
    static String scope(JSONObject cfg) throws Exception {
        JSONArray fields = new JSONArray();
        for(String key : new String[]{"type","host","share","domain","user","repo","ref","path"}) {
            String value=cfg.optString(key,"").trim();
            if("host".equals(key) && "ha".equals(cfg.optString("type"))) {
                java.net.URL endpoint=FeedSource.haUrl(value);
                value="https://"+endpoint.getHost().toLowerCase(Locale.ROOT);
                if(endpoint.getPort()!=-1) value+=":"+endpoint.getPort();
            }
            fields.put(value);
        }
        if ("ha".equals(cfg.optString("type")) && cfg.has("account")) fields.put(cfg.getString("account"));
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(fields.toString().getBytes(StandardCharsets.UTF_8));
        StringBuilder id = new StringBuilder();
        for(byte b:digest) id.append(String.format(Locale.ROOT,"%02x",b & 255));
        return id.toString();
    }
}
