package com.semcache.gateway;

import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import redis.clients.jedis.JedisPooled;
import redis.clients.jedis.commands.ProtocolCommand;
import redis.clients.jedis.exceptions.JedisDataException;

/**
 * Stores and searches cached answers in Redis (needs Redis Stack for vector search).
 *
 * Every entry is a Redis HASH with fields: user_id, model, prompt, response, embedding.
 * - Per-user namespace: every search is filtered by user_id.
 * - TTL: every entry gets an EXPIRE, so Redis deletes it automatically.
 */
@Component
public class CacheStore {

    private static final String INDEX = "semcache_idx";
    private static final String PREFIX = "semcache:";
    private static final int DIM = 384; // must match the embedding model

    private final JedisPooled redis;
    private final long ttlSeconds;
    private final double maxDistance;

    public CacheStore(JedisPooled redis,
                      @Value("${semcache.ttl-seconds}") long ttlSeconds,
                      @Value("${semcache.max-distance}") double maxDistance) {
        this.redis = redis;
        this.ttlSeconds = ttlSeconds;
        this.maxDistance = maxDistance;
    }

    private static ProtocolCommand cmd(String name) {
        byte[] raw = name.getBytes(StandardCharsets.UTF_8);
        return () -> raw;
    }

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(Object o) {
        return o instanceof byte[] bytes ? new String(bytes, StandardCharsets.UTF_8) : String.valueOf(o);
    }

    @PostConstruct
    void createIndex() {
        try {
            redis.sendCommand(cmd("FT.CREATE"), b(INDEX), b("ON"), b("HASH"),
                    b("PREFIX"), b("1"), b(PREFIX),
                    b("SCHEMA"),
                    b("user_id"), b("TAG"),
                    b("model"), b("TAG"),
                    b("embedding"), b("VECTOR"), b("HNSW"), b("6"),
                    b("TYPE"), b("FLOAT32"), b("DIM"), b(String.valueOf(DIM)),
                    b("DISTANCE_METRIC"), b("COSINE"));
        } catch (JedisDataException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage().toLowerCase();
            if (!msg.contains("already exists")) {
                throw e;
            }
        }
    }

    /** Returns the cached answer if a similar prompt from the SAME user and model exists. */
    public Optional<String> lookup(String userId, String model, float[] vector) {
        String query = "(@user_id:{" + VectorUtil.sanitizeTag(userId) + "} @model:{"
                + VectorUtil.sanitizeTag(model) + "})=>[KNN 1 @embedding $vec AS score]";

        Object result = redis.sendCommand(cmd("FT.SEARCH"), b(INDEX), b(query),
                b("PARAMS"), b("2"), b("vec"), VectorUtil.toBytes(vector),
                b("SORTBY"), b("score"),
                b("RETURN"), b("2"), b("response"), b("score"),
                b("DIALECT"), b("2"));

        List<?> rows = (List<?>) result;
        if (rows.size() < 3 || ((Long) rows.get(0)) == 0L) {
            return Optional.empty();
        }
        List<?> fields = (List<?>) rows.get(2);
        String response = null;
        double distance = Double.MAX_VALUE;
        for (int i = 0; i + 1 < fields.size(); i += 2) {
            String name = text(fields.get(i));
            String value = text(fields.get(i + 1));
            if (name.equals("response")) {
                response = value;
            } else if (name.equals("score")) {
                distance = Double.parseDouble(value);
            }
        }
        // cosine distance: 0 = identical meaning, larger = more different
        if (response != null && distance <= maxDistance) {
            return Optional.of(response);
        }
        return Optional.empty();
    }

    public void store(String userId, String model, String prompt, String response, float[] vector) {
        byte[] key = b(PREFIX + UUID.randomUUID());
        Map<byte[], byte[]> fields = new HashMap<>();
        fields.put(b("user_id"), b(VectorUtil.sanitizeTag(userId)));
        fields.put(b("model"), b(VectorUtil.sanitizeTag(model)));
        fields.put(b("prompt"), b(prompt));
        fields.put(b("response"), b(response));
        fields.put(b("embedding"), VectorUtil.toBytes(vector));
        redis.hset(key, fields);
        redis.expire(key, ttlSeconds);
    }
}
