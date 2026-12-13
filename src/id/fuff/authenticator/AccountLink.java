package id.fuff.authenticator;

import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import javax.net.ssl.HttpsURLConnection;

final class AccountLink {
    static final String ORIGIN = "https://fufi.eu.pythonanywhere.com";
    private static final String CLIENT = "fuff-codes-android";
    private static final String CALLBACK = ORIGIN + "/fuff-codes/callback/";
    private static final long TIMEOUT_MS = 15 * 60 * 1000;
    private final SharedPreferences preferences;

    AccountLink(SharedPreferences preferences) {
        this.preferences = preferences;
    }

    Uri start() {
        String state = random(), verifier = random();
        try {
            String challenge = encode(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            if (!preferences.edit().putString("oauth_state", state).putString("oauth_verifier", verifier)
                    .putLong("oauth_started", System.currentTimeMillis()).commit()) throw new IllegalStateException();
            return Uri.parse(ORIGIN + "/authorize/").buildUpon()
                    .appendQueryParameter("client_id", CLIENT).appendQueryParameter("redirect_uri", CALLBACK)
                    .appendQueryParameter("response_type", "code").appendQueryParameter("scope", "openid profile picture")
                    .appendQueryParameter("state", state).appendQueryParameter("code_challenge", challenge)
                    .appendQueryParameter("code_challenge_method", "S256").build();
        } catch (java.security.GeneralSecurityException error) {
            throw new IllegalStateException(error);
        }
    }

    static boolean callback(Uri uri) {
        if (uri == null || !uri.isHierarchical() || uri.getFragment() != null
                || uri.toString().length() > 4096) return false;
        String path = uri.buildUpon().clearQuery().build().toString();
        return CALLBACK.equals(path) || "fuffcodes://login/callback".equals(path);
    }

    boolean pending(Uri uri) {
        if (!callback(uri)) return false;
        String state = preferences.getString("oauth_state", "");
        return !state.isEmpty() && uri.getQueryParameters("state").size() == 1
                && state.equals(uri.getQueryParameter("state"));
    }

    void cancel() {
        preferences.edit().remove("oauth_state").remove("oauth_verifier").remove("oauth_started").apply();
    }

    static final class Profile {
        final String name, picture;
        Profile(String name, String picture) { this.name = name; this.picture = picture; }
    }

    Profile finish(Uri uri) throws Exception {
        String verifier = preferences.getString("oauth_verifier", "");
        long age = System.currentTimeMillis() - preferences.getLong("oauth_started", 0);
        if (!pending(uri) || verifier.isEmpty() || age < 0 || age > TIMEOUT_MS) throw new IllegalArgumentException();
        if (!preferences.edit().remove("oauth_state").remove("oauth_verifier")
                .remove("oauth_started").commit()) throw new IllegalStateException();
        if ("access_denied".equals(uri.getQueryParameter("error"))
                && uri.getQueryParameter("code") == null) return null;
        String code = uri.getQueryParameter("code");
        if (uri.getQueryParameters("iss").size() != 1 || uri.getQueryParameters("code").size() != 1
                || !ORIGIN.equals(uri.getQueryParameter("iss")) || code == null || code.isEmpty()
                || code.length() > 512 || uri.getQueryParameter("error") != null) {
            throw new IllegalArgumentException();
        }
        Uri form = new Uri.Builder().appendQueryParameter("grant_type", "authorization_code")
                .appendQueryParameter("client_id", CLIENT).appendQueryParameter("redirect_uri", CALLBACK)
                .appendQueryParameter("code", code).appendQueryParameter("code_verifier", verifier).build();
        JSONObject tokens = request("/token/", form.getEncodedQuery(), null);
        String access = tokens.getString("access_token");
        String refresh = tokens.optString("refresh_token");
        try {
            JSONObject profile = request("/userinfo/", null, access);
            String name = profile.getString("preferred_username");
            if (name.isEmpty() || name.length() > 150 || profile.getString("sub").isEmpty()) {
                throw new IllegalArgumentException();
            }
            String picture = null;
            try {
                byte[] image = picture(access);
                if (image != null) picture = Base64.encodeToString(image, Base64.NO_WRAP);
            } catch (java.io.IOException ignored) {
                // The profile remains usable when its image is temporarily unavailable.
            }
            return new Profile(name, picture);
        } finally {
            // Profile is a local snapshot. No account tokens are retained on the phone.
            revoke(refresh, "refresh_token");
            revoke(access, "access_token");
        }
    }

    private static byte[] picture(String access) throws java.io.IOException {
        HttpsURLConnection http = (HttpsURLConnection) new URL(ORIGIN + "/api/v1/profile-picture/").openConnection();
        http.setConnectTimeout(6000);
        http.setReadTimeout(6000);
        http.setInstanceFollowRedirects(false);
        http.setUseCaches(false);
        http.setRequestProperty("Authorization", "Bearer " + access);
        try {
            int status = http.getResponseCode();
            if (status == 404) return null;
            if (status != 200 || !"image/jpeg".equalsIgnoreCase(http.getContentType())) throw new java.io.IOException();
            try (InputStream input = http.getInputStream(); ByteArrayOutputStream data = new ByteArrayOutputStream()) {
                byte[] buffer = new byte[4096];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (data.size() + count > 256000) throw new java.io.IOException();
                    data.write(buffer, 0, count);
                }
                return data.toByteArray();
            }
        } finally { http.disconnect(); }
    }

    private static void revoke(String token, String hint) {
        if (token.isEmpty()) return;
        try {
            Uri form = new Uri.Builder().appendQueryParameter("client_id", CLIENT)
                    .appendQueryParameter("token", token).appendQueryParameter("token_type_hint", hint).build();
            request("/revoke_token/", form.getEncodedQuery(), null);
        } catch (Exception ignored) {
            // The token never becomes part of a persistent app session.
        }
    }

    private static JSONObject request(String path, String form, String access) throws Exception {
        HttpsURLConnection http = (HttpsURLConnection) new URL(ORIGIN + path).openConnection();
        http.setConnectTimeout(6000);
        http.setReadTimeout(6000);
        http.setInstanceFollowRedirects(false);
        http.setUseCaches(false);
        http.setRequestProperty("Accept", "application/json");
        try {
            if (access != null) http.setRequestProperty("Authorization", "Bearer " + access);
            if (form != null) {
                http.setRequestMethod("POST");
                http.setDoOutput(true);
                http.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
                byte[] body = form.getBytes(StandardCharsets.UTF_8);
                http.setFixedLengthStreamingMode(body.length);
                try (java.io.OutputStream output = http.getOutputStream()) { output.write(body); }
            }
            if (http.getResponseCode() != 200) throw new java.io.IOException();
            try (InputStream input = http.getInputStream()) {
                ByteArrayOutputStream data = new ByteArrayOutputStream();
                byte[] buffer = new byte[2048];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (data.size() + read > 65536) throw new java.io.IOException();
                    data.write(buffer, 0, read);
                }
                return data.size() == 0 ? new JSONObject() : new JSONObject(data.toString("UTF-8"));
            }
        } finally {
            http.disconnect();
        }
    }

    private static String random() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return encode(bytes);
    }

    private static String encode(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_PADDING | Base64.NO_WRAP);
    }
}
