package cz.jirkas.installknowledge;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.security.spec.PSSParameterSpec;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Base64;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** One SCRAM-SHA-256-PLUS exchange (RFC 5802, 7677, 5929). No Android dependencies. */
final class ScramClient implements AutoCloseable {
    private static final String GS2 = "p=tls-server-end-point,,";
    private static final Pattern FIRST = Pattern.compile("r=([!-+\\--~]{33,256}),s=([A-Za-z0-9+/]{22}==),i=600000");
    private final String bare, nonce;
    private final char[] password;
    private byte[] signature;
    private boolean used;

    ScramClient(String name, String secret) throws IOException {
        String user = normalize(name, true);
        password = normalize(secret, false).toCharArray();
        byte[] random = new byte[24];
        new SecureRandom().nextBytes(random);
        nonce = encode(random);
        bare = "n=" + user.replace("=", "=3D").replace(",", "=2C") + ",r=" + nonce;
    }

    private static String normalize(String value, boolean name) throws IOException {
        if (value == null || value.length() > 4096) throw new IOException("CONFIG");
        String text = Normalizer.normalize(value, Normalizer.Form.NFKC);
        if (name) text = text.trim();
        int n = text.codePointCount(0, text.length());
        if (n < (name ? 1 : 12) || n > (name ? 64 : 128)
                || text.matches("(?s).*[\\p{Cc}\\p{Cs}\\p{Zl}\\p{Zp}].*")) throw new IOException("CONFIG");
        return text;
    }

    static byte[] binding(X509Certificate certificate) throws GeneralSecurityException {
        String algorithm = certificate.getSigAlgName().toUpperCase(Locale.ROOT).replace("-", "");
        if ("RSASSAPSS".equals(algorithm)) {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("RSASSA-PSS");
            try { parameters.init(certificate.getSigAlgParams()); }
            catch (IOException e) { throw new GeneralSecurityException("TLS"); }
            algorithm = parameters.getParameterSpec(PSSParameterSpec.class)
                    .getDigestAlgorithm().toUpperCase(Locale.ROOT).replace("-", "");
        }
        String digest;
        if (algorithm.startsWith("SHA384")) digest = "SHA-384";
        else if (algorithm.startsWith("SHA512/") || algorithm.startsWith("SHA512(")) throw new GeneralSecurityException("TLS");
        else if (algorithm.startsWith("SHA512")) digest = "SHA-512";
        else if (algorithm.startsWith("SHA256") || algorithm.startsWith("SHA1") || algorithm.startsWith("MD5"))
            digest = "SHA-256";
        else throw new GeneralSecurityException("TLS");
        return MessageDigest.getInstance(digest).digest(certificate.getEncoded());
    }

    private static String encode(byte[] bytes) { return Base64.getEncoder().encodeToString(bytes); }
    private static byte[] mac(byte[] key, String value) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));
    }
    private static void wipe(byte[] bytes) { if (bytes != null) Arrays.fill(bytes, (byte)0); }

    String first() { return GS2 + bare; }

    String respond(String serverFirst, byte[] endpoint) throws GeneralSecurityException, IOException {
        if (used || serverFirst == null || serverFirst.length() > 350 || endpoint == null
                || (endpoint.length != 32 && endpoint.length != 48 && endpoint.length != 64))
            throw new IOException("AUTH");
        used = true;
        Matcher m = FIRST.matcher(serverFirst);
        if (!m.matches() || !m.group(1).startsWith(nonce)) throw new IOException("AUTH");
        byte[] salt = Base64.getDecoder().decode(m.group(2));
        if (salt.length != 16 || !encode(salt).equals(m.group(2))) throw new IOException("AUTH");
        byte[] gs2 = GS2.getBytes(StandardCharsets.US_ASCII);
        byte[] binding = Arrays.copyOf(gs2, gs2.length + endpoint.length);
        System.arraycopy(endpoint, 0, binding, gs2.length, endpoint.length);
        String last = "c=" + encode(binding) + ",r=" + m.group(1);
        String auth = bare + "," + serverFirst + "," + last;
        PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
        byte[] salted = null, client = null, stored = null, proof = null, server = null;
        try {
            salted = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
            client = mac(salted, "Client Key");
            stored = MessageDigest.getInstance("SHA-256").digest(client);
            proof = mac(stored, auth);
            for (int i = 0; i < proof.length; i++) proof[i] ^= client[i];
            server = mac(salted, "Server Key");
            signature = mac(server, auth);
            return last + ",p=" + encode(proof);
        } finally {
            spec.clearPassword();
            Arrays.fill(password, '\0');
            wipe(salted); wipe(client); wipe(stored); wipe(proof); wipe(server);
        }
    }

    void verify(String serverFinal) throws IOException {
        try {
            if (signature == null || serverFinal == null || !serverFinal.matches("v=[A-Za-z0-9+/]{43}="))
                throw new IOException("AUTH");
            String encoded = serverFinal.substring(2);
            byte[] actual = Base64.getDecoder().decode(encoded);
            if (!encode(actual).equals(encoded) || !MessageDigest.isEqual(signature, actual))
                throw new IOException("AUTH");
        } finally { close(); }
    }

    @Override public void close() {
        used = true;
        Arrays.fill(password, '\0');
        wipe(signature); signature = null;
    }
}
