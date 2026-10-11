package com.pulseport.gym;

import java.security.SecureRandom;
import java.util.HexFormat;

/**
 * Branch QR tokens (BR-02): 256 random bits as 64 hex characters, unguessable and fixed for the
 * life of the branch.
 */
public final class MemberQrTokens {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private MemberQrTokens() {}

    public static String newToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
