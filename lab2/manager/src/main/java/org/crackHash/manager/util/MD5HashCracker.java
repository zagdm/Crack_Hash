package org.crackHash.manager.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public class MD5HashCracker {
    private static final MessageDigest md;
    static {
        try {
            md = MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    public static String hash(String input) {
        byte[] messageDigest = md.digest(input.getBytes());
        StringBuilder hexString = new StringBuilder();
        for (byte b : messageDigest) hexString.append(String.format("%02x", b));
        return hexString.toString();
    }
}
