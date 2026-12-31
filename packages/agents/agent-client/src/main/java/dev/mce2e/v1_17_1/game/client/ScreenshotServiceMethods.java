package dev.mce2e.v1_17_1.game.client;

import java.math.BigInteger;

class ScreenshotServiceMethods {
    private static String sha256Hex(byte[] bytes) throws NoSuchAlgorithmException {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(bytes);
        return String.format("%064x", new BigInteger(1, hash));
    }
}
