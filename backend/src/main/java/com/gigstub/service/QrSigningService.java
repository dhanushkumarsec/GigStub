package com.gigstub.service;

import com.gigstub.config.GigStubProperties;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class QrSigningService {

    private static final String HMAC_ALGO = "HmacSHA256";
    private final SecretKeySpec secretKey;

    public QrSigningService(GigStubProperties properties) {
        String rawSecret = properties.getQr().getSigningSecret();
        this.secretKey = new SecretKeySpec(rawSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGO);
    }

    public String createPayload(String ticketCode, UUID eventId, String seatCode) {
        String data = "GIGSTUB|v1|" + ticketCode + "|" + eventId + "|" + seatCode;
        String sig = sign(data).substring(0, 16);
        return data + "|" + sig;
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGO);
            mac.init(secretKey);
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(raw);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to sign ticket QR payload", ex);
        }
    }
}
