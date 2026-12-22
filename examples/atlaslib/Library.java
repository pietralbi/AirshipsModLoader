package org.example.atlas;

import aml.api.*;
import java.security.*;

public final class Library implements AirshipsMod {
    public void initialize(ModContext context) {}

    public static boolean matches(byte[] input, byte[] expected) {
        try {
            return MessageDigest.isEqual(MessageDigest.getInstance("SHA-256").digest(input), expected);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
