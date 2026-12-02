package dev.pots.ledger.adapter.in.rest;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Checks that a webhook body was signed by someone who knows the shared secret.
 *
 * <p>The signature is the HMAC-SHA256 of the exact bytes of the body, sent as
 * {@code sha256=<hex>}. It must be computed over the raw body, before any JSON parsing:
 * parsing and re-serialising could change whitespace or field order and break the match.
 */
public final class WebhookSignature {

    private static final String PREFIX = "sha256=";

    private WebhookSignature() {
    }

    /**
     * Tells whether a signature matches a body.
     *
     * @param secret shared secret
     * @param body raw request body
     * @param signature value of the signature header, may be null
     * @return true if the signature is the one expected for this body
     */
    public static boolean matches(String secret, String body, String signature) {
        if (signature == null) {
            return false;
        }
        // MessageDigest.isEqual takes the same time whether the first or the last byte
        // differs, so response times do not reveal how much of a forged signature was right.
        return MessageDigest.isEqual(
                sign(secret, body).getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * Computes the signature of a body.
     *
     * @param secret shared secret
     * @param body raw request body
     * @return the header value, {@code sha256=<hex>}
     */
    public static String sign(String secret, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return PREFIX + HexFormat.of().formatHex(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }
}
