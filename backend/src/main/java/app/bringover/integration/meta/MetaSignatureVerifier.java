package app.bringover.integration.meta;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

@Component
public class MetaSignatureVerifier {

    private static final String PREFIX = "sha256=";

    private final byte[] verifyTokenBytes;
    private final byte[] appSecretBytes;

    public MetaSignatureVerifier(
            @Value("${app.integrations.meta.verify-token}") String verifyToken,
            @Value("${app.integrations.meta.app-secret}") String appSecret
    ) {
        this.verifyTokenBytes = verifyToken.getBytes(StandardCharsets.UTF_8);
        this.appSecretBytes = appSecret.getBytes(StandardCharsets.UTF_8);
    }

    public void requireValidVerifyToken(String mode, String token) {
        if (!"subscribe".equals(mode) || token == null
                || !MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), verifyTokenBytes)) {
            throw new BadCredentialsException("Invalid Meta webhook verification token.");
        }
    }

    public void requireValidSignature(String signatureHeader, byte[] rawBody) {
        if (signatureHeader == null || !signatureHeader.startsWith(PREFIX)) {
            throw new BadCredentialsException("Missing or malformed X-Hub-Signature-256 header.");
        }
        String expected = PREFIX + computeHmacSha256Hex(rawBody);
        if (!MessageDigest.isEqual(
                signatureHeader.getBytes(StandardCharsets.UTF_8),
                expected.getBytes(StandardCharsets.UTF_8)
        )) {
            throw new BadCredentialsException("Invalid Meta webhook signature.");
        }
    }

    public String computeHmacSha256Hex(byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(appSecretBytes, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256.", ex);
        }
    }
}
