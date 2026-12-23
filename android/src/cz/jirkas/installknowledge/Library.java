package cz.jirkas.installknowledge;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.AtomicFile;
import android.util.Base64;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

final class Library {
    private final AtomicFile file;
    private static final String ALIAS = "installknowledge.source.1";
    private JSONObject metadata = new JSONObject();
    private String cache, bundled;
    private boolean damaged;
    Library(Context c) throws Exception {
        file = new AtomicFile(new File(c.getFilesDir(),"snapshot"));
        try (InputStream input=c.getAssets().open("feed.json")) {
            ByteArrayOutputStream buf=new ByteArrayOutputStream();
            byte[] bytes=new byte[16384];
            for(int n;(n=input.read(bytes))!=-1;) buf.write(bytes,0,n);
            bundled=buf.toString("UTF-8");
        }
        try {
            String stored=new String(file.readFully(),StandardCharsets.UTF_8);
            int i=stored.indexOf('\n');
            JSONObject data=new JSONObject(stored.substring(0,i));
            String body=stored.substring(i+1);
            Feed.check(body,"ha".equals(data.optString("type")));
            metadata=data; cache=body;
        } catch(FileNotFoundException ignored) {
        } catch(Exception | StackOverflowError e) { damaged=true; }
    }
    private SecretKey key(boolean create) throws Exception {
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if(ks.containsAlias(ALIAS)) return (SecretKey)ks.getKey(ALIAS,null);
        if(!create) throw new IllegalStateException();
        KeyGenerator g=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return g.generateKey();
    }
    private static String encode(byte[] bytes) { return Base64.encodeToString(bytes, Base64.NO_WRAP); }
    private static byte[] decode(String s) { return Base64.decode(s, Base64.NO_WRAP); }
    synchronized JSONObject config() throws Exception { return open(metadata); }
    synchronized JSONObject open(JSONObject metadata) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(false),new GCMParameterSpec(128,decode(metadata.getString("iv"))));
        return new JSONObject(new String(cipher.doFinal(decode(metadata.getString("sealed"))),StandardCharsets.UTF_8));
    }
    synchronized JSONObject status() throws JSONException {
        JSONObject out=new JSONObject().put("saved",cache!=null).put("damaged",damaged);
        if(cache!=null){
            out.put("updated", metadata.getLong("updated")).put("type",metadata.getString("type"));
            try {
                JSONObject cfg=config();
                if(!isServer()) { cfg.remove("secret"); out.put("config",cfg); }
            } catch (Exception e) { out.put("locked",true); }
        }
        return out;
    }
    synchronized String read(boolean custom) { return custom && cache!=null ? cache : bundled; }
    synchronized String scope(boolean custom) { return custom && cache!=null ? metadata.optString("scope") : "bundled"; }
    synchronized boolean isServer() { return "ha".equals(metadata.optString("type")); }
    synchronized boolean matches(JSONObject session) {
        try {
            return isServer() && Feed.scope(session).equals(Feed.scope(config()))
                    && session.getString("account").equals(new JSONObject(cache).getString("account"));
        } catch(Exception | StackOverflowError e) { return false; }
    }
    synchronized JSONObject seal(JSONObject cfg) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key(true));
        byte[] sealed=cipher.doFinal(cfg.toString().getBytes(StandardCharsets.UTF_8));
        return new JSONObject().put("iv",encode(cipher.getIV())).put("sealed",encode(sealed));
    }
    synchronized void save(JSONObject cfg,String text) throws Exception {
        String key=Feed.scope(cfg);
        // Keep the original bookmark namespace from an existing 0.3.0 snapshot,
        // even if its HTTPS host used different casing or a trailing slash.
        if(isServer() && "ha".equals(cfg.optString("type"))) {
            try {
                if(key.equals(Feed.scope(config()))) key=metadata.getString("scope");
            } catch(Exception ignored) {
                // A user can replace an unreadable snapshot with a new connection.
            }
        }
        // Keep the sole HA session in the Keystore-sealed analytics preferences.
        // The article snapshot is only a reference to a server and account.
        JSONObject source = "ha".equals(cfg.getString("type")) ?
                new JSONObject().put("type","ha").put("host",cfg.getString("host"))
                        .put("account",cfg.getString("account")) : cfg;
        JSONObject header=seal(source)
            .put("scope",key).put("type",cfg.getString("type")).put("updated",System.currentTimeMillis());
        FileOutputStream out=file.startWrite();
        try {
            out.write((header.toString()+"\n").getBytes(StandardCharsets.UTF_8));
            out.write(text.getBytes(StandardCharsets.UTF_8));
            file.finishWrite(out);
        } catch(Exception e) { file.failWrite(out); throw e; }
        cache=text; metadata=header; damaged=false;
    }
    synchronized void forget() throws Exception {
        file.delete();
        cache=null; metadata=new JSONObject(); damaged=false;
    }
}
