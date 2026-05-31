package org.learning.util;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;

public final class RedisUtil {

    private static final RedisClient CLIENT;
    private static final StatefulRedisConnection<String, String> CONNECTION;

    static {
        CLIENT = RedisClient.create("redis://localhost:6379");
        CONNECTION = CLIENT.connect();
    }

    private RedisUtil() {
    }

    public static RedisCommands<String, String> getCommands() {
        return CONNECTION.sync();
    }

    public static void shutdown() {
        CONNECTION.close();
        CLIENT.shutdown();
    }
}
