package com.semcache.gateway;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public final class VectorUtil {
    private VectorUtil() {}

    /** Redis wants vectors as raw little-endian float32 bytes. */
    public static byte[] toBytes(float[] vector) {
        ByteBuffer buf = ByteBuffer.allocate(vector.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : vector) {
            buf.putFloat(f);
        }
        return buf.array();
    }

    /** Redis TAG fields break on special characters, so keep only letters, digits, underscore. */
    public static String sanitizeTag(String value) {
        if (value == null || value.isBlank()) {
            return "anon";
        }
        return value.replaceAll("[^A-Za-z0-9_]", "_");
    }
}
