package com.semcache.gateway;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import org.junit.jupiter.api.Test;

class VectorUtilTest {

    @Test
    void vectorIsEncodedAsLittleEndianFloat32() {
        byte[] bytes = VectorUtil.toBytes(new float[] {1.5f, -2.0f});
        assertEquals(8, bytes.length);
        ByteBuffer buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        assertEquals(1.5f, buf.getFloat());
        assertEquals(-2.0f, buf.getFloat());
    }

    @Test
    void tagsAreSanitizedSoUsersCannotInjectRedisQuerySyntax() {
        assertEquals("alice", VectorUtil.sanitizeTag("alice"));
        assertEquals("a_b_c_", VectorUtil.sanitizeTag("a-b c}"));
        assertEquals("anon", VectorUtil.sanitizeTag(" "));
        assertEquals("anon", VectorUtil.sanitizeTag(null));
    }

    @Test
    void lastUserMessageIsUsedAsThePrompt() {
        ChatRequest req = new ChatRequest("m", List.of(
                new Message("system", "be nice"),
                new Message("user", "first"),
                new Message("assistant", "ok"),
                new Message("user", "second")));
        assertEquals("second", req.lastUserMessage());
    }

    @Test
    void emptyMessagesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new ChatRequest("m", List.of()).lastUserMessage());
    }
}
