package id.fuff.authenticator;

import android.net.Uri;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONException;
import org.json.JSONObject;

final class Entry {
    final String id, service, account, key, algorithm, group;
    final int digits, period, rank;
    final boolean favorite;

    Entry(String id, String service, String account, String key, String algorithm,
          int digits, int period, boolean favorite) {
        this(id, service, account, key, algorithm, digits, period, favorite, "");
    }

    Entry(String id, String service, String account, String key, String algorithm,
          int digits, int period, boolean favorite, String group) {
        this(id, service, account, key, algorithm, digits, period, favorite, group, Integer.MAX_VALUE);
    }

    Entry(String id, String service, String account, String key, String algorithm,
          int digits, int period, boolean favorite, String group, int rank) {
        this.rank = rank;
        this.group = group.trim();
        this.id = UUID.fromString(id).toString();
        this.service = service.trim();
        this.account = account.trim();
        this.key = key.replaceAll("\\s|=", "").toUpperCase(Locale.ROOT);
        this.algorithm = algorithm.toUpperCase(Locale.ROOT);
        this.digits = digits;
        this.period = period;
        this.favorite = favorite;
        if (this.service.isEmpty() || this.service.length() > 100 || this.account.length() > 100
                || this.group.length() > 40
                || !Arrays.asList("SHA1", "SHA256", "SHA512").contains(this.algorithm)
                || (digits != 6 && digits != 8) || period < 15 || period > 120) {
            throw new IllegalArgumentException();
        }
        Arrays.fill(Totp.decode(key), (byte) 0);
    }

    static Entry scan(String payload) {
        if (payload == null || payload.length() > 2048) throw new IllegalArgumentException();
        Uri uri = Uri.parse(payload);
        if (!"otpauth".equals(uri.getScheme()) || !"totp".equals(uri.getEncodedAuthority())) {
            throw new IllegalArgumentException();
        }
        if (uri.getPathSegments().size() != 1 || uri.getFragment() != null) throw new IllegalArgumentException();
        for (String parameter : Arrays.asList("secret", "digits", "period", "algorithm", "issuer")) {
            if (uri.getQueryParameters(parameter).size() > 1) throw new IllegalArgumentException();
        }
        String label = or(uri.getLastPathSegment(), "");
        String[] parts = label.split(":", 2);
        String issuer = or(uri.getQueryParameter("issuer"), parts.length > 1 ? parts[0] : label);
        return new Entry(UUID.randomUUID().toString(), issuer, parts.length == 1 && issuer.equals(label) ? "" : parts[parts.length - 1],
                or(uri.getQueryParameter("secret"), ""), or(uri.getQueryParameter("algorithm"), "SHA1"),
                Integer.parseInt(or(uri.getQueryParameter("digits"), "6")),
                Integer.parseInt(or(uri.getQueryParameter("period"), "30")), false);
    }

    private static String or(String value, String fallback) {
        return value == null ? fallback : value;
    }

    static Entry read(JSONObject data) throws JSONException {
        return new Entry(data.getString("id"), data.getString("service"), data.getString("account"),
                data.getString("key"), data.getString("algorithm"), data.getInt("digits"),
                data.getInt("period"), data.getBoolean("favorite"), data.optString("group", ""), data.optInt("rank", Integer.MAX_VALUE));
    }

    JSONObject write() throws JSONException {
        return new JSONObject().put("id", id).put("service", service).put("account", account)
                .put("key", key).put("algorithm", algorithm).put("digits", digits)
                .put("period", period).put("favorite", favorite).put("group", group).put("rank", rank);
    }

    Entry named(String service, String account, boolean favorite) {
        return new Entry(id, service, account, key, algorithm, digits, period, favorite, group, rank);
    }

    String code(long seconds) {
        byte[] secret = Totp.decode(key);
        try {
            return Totp.code(secret, algorithm, digits, period, seconds);
        } finally {
            Arrays.fill(secret, (byte) 0);
        }
    }
}
