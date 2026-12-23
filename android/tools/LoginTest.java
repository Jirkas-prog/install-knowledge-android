package cz.jirkas.installknowledge;

import com.sun.net.httpserver.HttpsServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.generators.PKCS5S2ParametersGenerator;
import org.bouncycastle.crypto.params.KeyParameter;
import org.json.JSONObject;

/** Synthetic HTTPS SCRAM peer. Derive a verifier independently with the bundled Bouncy Castle provider. */
final class LoginTest {
    private static final String HEADER = "p=tls-server-end-point,,";
    private static final String USER = "Čtenář, A=B";
    private static final String PASS = "  Žlutý čaj 42  ";
    private String first, challenge, reply, suffix, previousNonce, session;
    private final byte[] salt = new byte[16], salted, binding;
    private boolean wrongSignature;
    private int count;

    private LoginTest(X509Certificate certificate) throws Exception {
        new SecureRandom().nextBytes(salt);
        PKCS5S2ParametersGenerator kdf = new PKCS5S2ParametersGenerator(new SHA256Digest());
        kdf.init(PASS.getBytes(StandardCharsets.UTF_8),salt,600000);
        salted=((KeyParameter)kdf.generateDerivedParameters(256)).getKey();
        byte[] gs2=HEADER.getBytes(StandardCharsets.US_ASCII);
        byte[] hash=MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        binding=Arrays.copyOf(gs2,gs2.length+hash.length);
        System.arraycopy(hash,0,binding,gs2.length,hash.length);
    }
    private static void expect(boolean good) {
        if(!good) throw new AssertionError("Unexpected SCRAM exchange");
    }
    private static String base64(byte[] value) { return Base64.getEncoder().encodeToString(value); }
    private static byte[] mac(byte[] key,String data) throws Exception {
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key,"HmacSHA256"));
        return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
    }
    private static byte[] random(int n) { byte[] r=new byte[n];new SecureRandom().nextBytes(r);return r; }
    private synchronized void serve(HttpExchange exchange) throws IOException {
        int status=200;
        JSONObject out=new JSONObject();
        try {
            count++;
            String path=exchange.getRequestURI().toString();
            String auth=exchange.getRequestHeaders().getFirst("Authorization");
            String raw=new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            JSONObject json=new JSONObject(raw);
            expect("POST".equals(exchange.getRequestMethod()));
            expect(exchange.getRequestHeaders().getFirst("X-Install-Key")==null && !raw.contains("čaj"));
            if(path.equals("/v1/logout")) {
                expect(session!=null && ("Bearer "+session).equals(auth) && json.length()==0);
                session=null;
                out.put("ok",true);
            } else if(path.equals("/v1/login/start")) {
                expect(auth==null && json.length()==1);
                first=json.getString("clientFirst");
                expect(first.startsWith(HEADER+"n=Čtenář=2C A=3DB,r="));
                String nonce=first.split(",r=",2)[1];
                expect(nonce.length()==32 && !nonce.equals(previousNonce));
                previousNonce=nonce;
                suffix=nonce+base64(random(18));
                reply="r="+suffix+",s="+base64(salt)+",i=600000";
                challenge=UUID.randomUUID().toString();
                out.put("challenge",challenge).put("serverFirst",reply);
            } else {
                expect(path.equals("/v1/login/finish") && auth==null && json.length()==2);
                expect(challenge!=null && challenge.equals(json.getString("challenge")));
                challenge=null;
                String[] last=json.getString("clientFinal").split(",p=",2);
                expect(last.length==2 && last[0].equals("c="+base64(binding)+",r="+suffix));
                String transcript=first.substring(HEADER.length())+","+reply+","+last[0];
                byte[] client=mac(salted,"Client Key");
                byte[] signature=mac(MessageDigest.getInstance("SHA-256").digest(client),transcript);
                byte[] proof=Base64.getDecoder().decode(last[1]);
                expect(proof.length==client.length);
                for(int i=0;i<client.length;i++) proof[i]^=signature[i];
                if(!MessageDigest.isEqual(proof,client)) status=401;
                else {
                    byte[] verification=mac(mac(salted,"Server Key"),transcript);
                    if(wrongSignature) verification[0]^=1;
                    String token=Base64.getUrlEncoder().withoutPadding().encodeToString(random(32));
                    if(!wrongSignature) session=token;
                    out.put("serverFinal","v="+base64(verification)).put("token",token)
                            .put("account","synthetic").put("name",USER)
                            .put("expires",System.currentTimeMillis()/1000L+3600);
                }
            }
        } catch(Exception | AssertionError error) { status=500; }
        byte[] bytes=out.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type","application/json");
        exchange.sendResponseHeaders(status,bytes.length);
        try { exchange.getResponseBody().write(bytes); } finally { exchange.close(); }
    }

    private interface Request { void call() throws Exception; }
    private static void fails(String code,Request action) throws Exception {
        try { action.call(); throw new AssertionError("Expected "+code); }
        catch(IOException error) { expect(code.equals(error.getMessage())); }
    }
    static void run(HttpsServer server, X509Certificate certificate, String origin, String pin) throws Exception {
        LoginTest test=new LoginTest(certificate);
        server.createContext("/v1/login/",test::serve);
        server.createContext("/v1/logout",test::serve);
        fails("CONFIG",()->FeedSource.login(origin,"   ",PASS));
        fails("CONFIG",()->FeedSource.login(origin,USER,"too short"));
        fails("CONFIG",()->FeedSource.login(origin+"/other",USER,PASS));
        fails("CONFIG",()->FeedSource.login(origin,USER,"a".repeat(129)));
        fails("CONFIG",()->FeedSource.login(origin,"a".repeat(65),PASS));
        expect(test.count==0);
        try(ScramClient bad=new ScramClient(USER,PASS)) {
            fails("AUTH",()->bad.respond("r="+"a".repeat(48)+",s="+base64(test.salt)+",i=600000",new byte[32]));
        }
        try(ScramClient bad=new ScramClient(USER,PASS)) {
            String nonce=bad.first().split(",r=",2)[1];
            fails("AUTH",()->bad.respond("r="+nonce+"extra,s="+base64(test.salt)+",i=1",new byte[32]));
        }
        fails("AUTH",()->FeedSource.login(origin,USER,PASS.trim()));
        test.wrongSignature=true;
        fails("AUTH",()->FeedSource.login(origin,USER,PASS));
        test.wrongSignature=false;
        JSONObject cfg=FeedSource.login(origin,"  C\u030ctenář, Ａ=B  ",PASS.replace("4","４"));
        expect(test.count==6 && cfg.getString("name").equals(USER) && cfg.getString("account").equals("synthetic"));
        expect(!cfg.has("password") && cfg.getString("pin").equals(pin) && cfg.getString("secret").equals(test.session));
        JSONObject reuse=new JSONObject().put("type","ha").put("useSession",true);
        expect(FeedSource.useSession(reuse,cfg)==cfg);
        fails("CONFIG",()->FeedSource.useSession(reuse.put("host",origin),cfg));
        fails("AUTH",()->FeedSource.useSession(null,new JSONObject(cfg.toString()).put("expires",0)));
        fails("TLS",()->FeedSource.logout(new JSONObject(cfg.toString()).put("pin","0".repeat(64))));
        expect(test.count==6 && test.session!=null);
        FeedSource.logout(cfg);
        expect(test.count==7 && test.session==null);
        System.out.println("OK: SCRAM-PLUS, Unicode, server signature, channel binding, session isolation and logout");
    }
}
