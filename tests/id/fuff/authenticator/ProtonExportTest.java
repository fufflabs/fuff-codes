package id.fuff.authenticator;

import java.nio.charset.StandardCharsets;
import javax.crypto.AEADBadTagException;
import org.json.JSONObject;

public final class ProtonExportTest {
    // Produced independently with argon2-cffi and Python cryptography.
    private static final String ENVELOPE =
            "{\"version\":1,\"salt\":\"AAECAwQFBgcICQoLDA0ODw==\",\"content\":\""
            + "AAECAwQFBgcICQoLPjOAaTnYUKgsBPkMutnQqaM+3VdwaC/9prY8TK5YEbe1V8EEJHn2Lc3lJA2p0lpEK4WbJYATA1ijLAv3jvIk5rnXuCtEKbvkVEaFORjWKmOdNgI3WJeOYRybdOmZJOhn0o7G4oqVy2CRDU863U4GMoiD9vWiPTUjxqZutZr7AOUErwlYl1fR+XqLtuO/MGeNoZKPrx407mqKmyDckTw0NIdDbHl6f/6QronIDrj4U7z1T0Y4TjAjD9rs5Tp1OUL7LOmMp06Y3rRDYY0z/M/pkU/Klpt+Rx1SxgcaCfg="
            + "\"}";

    public static void main(String[] args) throws Exception {
        JSONObject envelope = ProtonExport.read(ENVELOPE.getBytes(StandardCharsets.UTF_8));
        if (!ProtonExport.encrypted(envelope)) throw new AssertionError("encrypted JSON");
        JSONObject clear = ProtonExport.read(ProtonExport.decrypt(envelope, "Wölkchen ☁".toCharArray()));
        if (ProtonExport.encrypted(clear)) throw new AssertionError("plain JSON");
        JSONObject content = clear.getJSONArray("entries").getJSONObject(0).getJSONObject("content");
        if (!content.getString("uri").endsWith("digits=8&algorithm=SHA256&period=60")) {
            throw new AssertionError("export data");
        }
        reject(envelope, "Falsches Passwort");
        String payload = envelope.getString("content");
        envelope.put("content", (payload.startsWith("A") ? "B" : "A") + payload.substring(1));
        reject(envelope, "Wölkchen ☁");
        System.out.println("Proton export fixture, Unicode password and authenticated encryption passed.");
    }

    private static void reject(JSONObject envelope, String password) throws Exception {
        try {
            ProtonExport.decrypt(envelope, password.toCharArray());
        } catch (AEADBadTagException expected) {
            return;
        }
        throw new AssertionError("invalid password or modified payload accepted");
    }
}
