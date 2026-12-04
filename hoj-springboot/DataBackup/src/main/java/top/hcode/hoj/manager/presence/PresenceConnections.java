package top.hcode.hoj.manager.presence;

import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;
import java.util.List;

/** Per-tab leases. Closing a tab never removes the leases of other tabs/devices. */
@Component
public class PresenceConnections {
    private final StringRedisTemplate redis;
    private static final DefaultRedisScript<Long> HEARTBEAT = new DefaultRedisScript<>(
            "local t=redis.call('TIME'); local now=t[1]*1000+math.floor(t[2]/1000); " +
            "redis.call('ZREMRANGEBYSCORE',KEYS[1],'-inf',now-90000); " +
            "redis.call('ZADD',KEYS[1],now,ARGV[1]); redis.call('PEXPIRE',KEYS[1],90000); return 1", Long.class);

    public PresenceConnections(RedisConnectionFactory factory) {
        redis = new StringRedisTemplate(factory);
    }

    public void heartbeat(String uid, String connectionId) {
        redis.execute(HEARTBEAT, List.of(key(uid)), connectionId);
    }

    public boolean isOnline(String uid) {
        return Boolean.TRUE.equals(redis.hasKey(key(uid))) && Boolean.TRUE.equals(redis.hasKey(
                top.hcode.hoj.shiro.ShiroConstant.SHIRO_TOKEN_KEY + uid));
    }

    public java.util.Set<String> onlineUids() {
        java.util.Set<String> result = new java.util.HashSet<>();
        String prefix = "presence:connections:";
        try (var cursor = redis.scan(org.springframework.data.redis.core.ScanOptions.scanOptions()
                .match(prefix + "*").count(256).build())) {
            while (cursor.hasNext()) {
                String uid = cursor.next().substring(prefix.length());
                if (isOnline(uid)) result.add(uid);
            }
        }
        return result;
    }

    public void clear(String uid) {
        redis.delete(key(uid));
    }

    private String key(String uid) { return "presence:connections:" + uid; }
}
