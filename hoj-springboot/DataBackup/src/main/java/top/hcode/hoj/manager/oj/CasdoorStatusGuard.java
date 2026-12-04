package top.hcode.hoj.manager.oj;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import top.hcode.hoj.common.exception.CasdoorUnavailableException;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.utils.RedisUtils;

/**
 * 统一认证中心的账号状态守卫。
 *
 * OJ 签发的是自己的 JWT，Center 侧封禁/删除默认要等用户下次登录才生效。
 * 这里在 Shiro 鉴权链上按 uid 复核一次中心状态，并用短 TTL 缓存把开销摊平：
 * - ok       60s
 * - denied  300s（已判封禁就不再反复打认证中心）
 * - unknown   5s（中心不可用时 fail-open，只影响可用性、不放宽权限）
 *
 * subject 映射不可变，按 (issuer, uid) 缓存 1h；没有映射的账号（未迁移）直接放行，
 * 交给原有的 OJ 权限链处理。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CasdoorStatusGuard {

    private static final String ACTIVE_KEY = "casdoor:active:";
    private static final String SUBJECT_KEY = "casdoor:subject:";
    private static final String NONE = "NONE";
    private static final int OK_TTL = 60;
    private static final int DENIED_TTL = 300;
    private static final int UNAVAILABLE_TTL = 5;
    private static final int SUBJECT_TTL = 3600;

    private final CasdoorProperties config;
    private final CasdoorClient client;
    private final CasdoorIdentityMapper identities;
    private final RedisUtils redis;

    /**
     * @return false 表示该账号在认证中心已不可用（被禁用或已删除），应立刻拒绝本次请求
     */
    public boolean isActive(String uid) {
        if (!config.isEnabled() || uid == null || uid.isBlank()) {
            return true;
        }
        Object cached = redis.get(ACTIVE_KEY + uid);
        if ("ok".equals(cached)) {
            return true;
        }
        if ("denied".equals(cached)) {
            return false;
        }
        String subject = subjectOf(uid);
        if (subject == null) {
            // 未迁移账号没有中心身份，状态判断继续交给 OJ 自己的权限链
            return true;
        }
        try {
            client.usernameForSubject(subject); // 内部已校验 isForbidden / isDeleted / owner
            redis.set(ACTIVE_KEY + uid, "ok", OK_TTL);
            return true;
        } catch (CasdoorUnavailableException e) {
            // fail-open：中心抖动不该导致全站 401，5 秒内不再重试
            redis.set(ACTIVE_KEY + uid, "ok", UNAVAILABLE_TTL);
            return true;
        } catch (StatusFailException e) {
            redis.set(ACTIVE_KEY + uid, "denied", DENIED_TTL);
            log.warn("[casdoor] uid {} 在统一认证中心已不可用: {}", uid, e.getMessage());
            return false;
        }
    }

    /** 映射不可变：命中缓存直接返回；未建立映射返回 null。 */
    private String subjectOf(String uid) {
        String key = SUBJECT_KEY + config.getIssuer() + ":" + uid;
        Object cached = redis.get(key);
        if (cached instanceof String value) {
            return NONE.equals(value) ? null : value;
        }
        String subject = identities.findSubject(config.getIssuer(), uid);
        redis.set(key, subject == null ? NONE : subject, SUBJECT_TTL);
        return subject;
    }
}
