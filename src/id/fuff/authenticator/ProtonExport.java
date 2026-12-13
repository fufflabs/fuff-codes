package id.fuff.authenticator;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;
import org.json.JSONArray;
import org.json.JSONObject;

/** Interoperates with Proton Authenticator's version 1 JSON exports. */
final class ProtonExport {
    private ProtonExport() {}

    static JSONObject read(byte[] data) throws Exception {
        String json = new String(data, StandardCharsets.UTF_8);
        if (json.startsWith("\uFEFF")) json = json.substring(1);
        JSONObject document = new JSONObject(json);
        if (document.getInt("version") != 1) throw new IllegalArgumentException();
        return document;
    }

    static boolean encrypted(JSONObject document) {
        return !document.has("entries") && document.has("salt") && document.has("content");
    }

    static byte[] decrypt(JSONObject export, char[] password) throws Exception {
        byte[] salt = Base64.getDecoder().decode(export.getString("salt"));
        byte[] sealed = Base64.getDecoder().decode(export.getString("content"));
        if (salt.length != 16 || sealed.length < 28) throw new IllegalArgumentException();

        Argon2Parameters params = new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
                .withVersion(Argon2Parameters.ARGON2_VERSION_13)
                .withMemoryAsKB(19 * 1024).withIterations(2).withParallelism(1)
                .withSalt(salt).build();
        byte[] key = new byte[32];
        try {
            Argon2BytesGenerator generator = new Argon2BytesGenerator();
            generator.init(params);
            generator.generateBytes(password, key);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, sealed, 0, 12));
            cipher.updateAAD("proton.authenticator.export.v1".getBytes(StandardCharsets.US_ASCII));
            return cipher.doFinal(sealed, 12, sealed.length - 12);
        } finally {
            Arrays.fill(key, (byte) 0);
        }
    }

    static final class Result {
        final List<Entry> entries = new ArrayList<>();
        int skipped;
    }

    static Result parse(JSONObject document) throws Exception {
        JSONArray array = document.getJSONArray("entries");
        Result result = new Result();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i).getJSONObject("content");
            if (!"Totp".equals(item.getString("entry_type"))) {
                result.skipped++;
                continue;
            }
            try {
                result.entries.add(Entry.scan(item.getString("uri")));
            } catch (IllegalArgumentException invalid) {
                result.skipped++;
            }
        }
        return result;
    }
}
