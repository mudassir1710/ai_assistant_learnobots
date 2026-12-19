package com.learnobots.backend.rag;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class VectorCodecTest {

    @Test
    void roundTripKeepsEveryValue() {
        float[] v = {0.25f, -1.5f, 3.14159f, 0f};
        byte[] bytes = VectorCodec.encode(v);
        assertEquals(16, bytes.length);
        assertArrayEquals(v, VectorCodec.decode(bytes));
    }

    @Test
    void badInputGivesNull() {
        assertNull(VectorCodec.decode(null));
        assertNull(VectorCodec.decode(new byte[0]));
        assertNull(VectorCodec.decode(new byte[]{1, 2, 3}));
    }
}
