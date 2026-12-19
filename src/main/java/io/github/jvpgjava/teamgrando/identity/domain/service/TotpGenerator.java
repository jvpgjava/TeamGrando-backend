package io.github.jvpgjava.teamgrando.identity.domain.service;

import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.util.Locale;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class TotpGenerator {

    public static final int TIME_STEP_SECONDS = 30;
    private static final int CODE_DIGITS = 6;
    private static final int MODULO = 1_000_000;
    private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private TotpGenerator() {}

    public static String encodeBase32(byte[] data) {
        StringBuilder out = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int bitsLeft = 0;
        for (byte b : data) {
            buffer = (buffer << 8) | (b & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                int index = (buffer >> (bitsLeft - 5)) & 0x1F;
                bitsLeft -= 5;
                out.append(BASE32_ALPHABET.charAt(index));
            }
        }
        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            out.append(BASE32_ALPHABET.charAt(index));
        }
        return out.toString();
    }

    public static byte[] decodeBase32(String base32) {
        String clean =
                base32.replace("=", "").replace(" ", "").replace("-", "").toUpperCase(Locale.ROOT);
        byte[] result = new byte[clean.length() * 5 / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int outIndex = 0;
        for (int i = 0; i < clean.length(); i++) {
            int val = BASE32_ALPHABET.indexOf(clean.charAt(i));
            if (val < 0) {
                throw new IllegalArgumentException("Invalid Base32 character");
            }
            buffer = (buffer << 5) | val;
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                result[outIndex++] = (byte) ((buffer >> (bitsLeft - 8)) & 0xFF);
                bitsLeft -= 8;
            }
        }
        return result;
    }

    public static String generateCode(String base32Secret, Instant instant) {
        return generateCodeForStep(decodeBase32(base32Secret), timeStep(instant));
    }

    public static OptionalLong verifyCode(
            String base32Secret, String candidateCode, Instant now, int allowedStepSkew) {
        if (candidateCode == null || !candidateCode.matches("^\\d{" + CODE_DIGITS + "}$")) {
            return OptionalLong.empty();
        }
        byte[] keyBytes = decodeBase32(base32Secret);
        long currentStep = timeStep(now);
        for (long offset = -allowedStepSkew; offset <= allowedStepSkew; offset++) {
            long step = currentStep + offset;
            if (step >= 0
                    && constantTimeEquals(generateCodeForStep(keyBytes, step), candidateCode)) {
                return OptionalLong.of(step);
            }
        }
        return OptionalLong.empty();
    }

    public static long timeStep(Instant instant) {
        return Math.floorDiv(instant.getEpochSecond(), TIME_STEP_SECONDS);
    }

    private static String generateCodeForStep(byte[] keyBytes, long step) {
        try {
            byte[] counter = ByteBuffer.allocate(8).putLong(step).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(keyBytes, "HmacSHA1"));
            byte[] hash = mac.doFinal(counter);
            int offset = hash[hash.length - 1] & 0x0F;
            int binary =
                    ((hash[offset] & 0x7F) << 24)
                            | ((hash[offset + 1] & 0xFF) << 16)
                            | ((hash[offset + 2] & 0xFF) << 8)
                            | (hash[offset + 3] & 0xFF);
            int otp = binary % MODULO;
            return String.format(Locale.ROOT, "%0" + CODE_DIGITS + "d", otp);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Unable to compute TOTP HMAC-SHA1", ex);
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < a.length(); i++) {
            diff |= a.charAt(i) ^ b.charAt(i);
        }
        return diff == 0;
    }
}
