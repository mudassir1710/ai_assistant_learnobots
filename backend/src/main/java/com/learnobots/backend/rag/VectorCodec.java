package com.learnobots.backend.rag;

import java.nio.ByteBuffer;

/** Converts a float vector to bytes (for the database) and back. */
public final class VectorCodec {

    private VectorCodec() {
    }

    public static byte[] encode(float[] vector) {
        ByteBuffer buf = ByteBuffer.allocate(vector.length * Float.BYTES);
        for (float f : vector) {
            buf.putFloat(f);
        }
        return buf.array();
    }

    /** Returns null for null or malformed input, so callers can fall back to re-embedding. */
    public static float[] decode(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length % Float.BYTES != 0) {
            return null;
        }
        ByteBuffer buf = ByteBuffer.wrap(bytes);
        float[] v = new float[bytes.length / Float.BYTES];
        for (int i = 0; i < v.length; i++) {
            v[i] = buf.getFloat();
        }
        return v;
    }
}
