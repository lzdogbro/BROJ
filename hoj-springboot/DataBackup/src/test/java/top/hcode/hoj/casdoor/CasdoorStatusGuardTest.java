package top.hcode.hoj.casdoor;

import org.junit.jupiter.api.Test;
import top.hcode.hoj.common.exception.CasdoorUnavailableException;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.manager.oj.CasdoorClient;
import top.hcode.hoj.manager.oj.CasdoorStatusGuard;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.utils.RedisUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 认证中心状态守卫：正常放行、封禁拦截、中心不可用时 fail-open、未迁移账号跳过。
 */
class CasdoorStatusGuardTest {

    private static final String UID = "uid-1";
    private static final String SUBJECT = "sub-1";

    private static CasdoorProperties enabledConfig() {
        CasdoorProperties config = new CasdoorProperties();
        config.setEnabled(true);
        return config;
    }

    private static CasdoorStatusGuard guard(CasdoorProperties config, CasdoorClient client,
            CasdoorIdentityMapper mapping, RedisUtils redis) {
        return new CasdoorStatusGuard(config, client, mapping, redis);
    }

    @Test
    void activeAccountIsAllowedAndCachedAsOk() throws Exception {
        CasdoorProperties config = enabledConfig();
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        RedisUtils redis = mock(RedisUtils.class);

        when(mapping.findSubject(config.getIssuer(), UID)).thenReturn(SUBJECT);
        when(client.usernameForSubject(SUBJECT)).thenReturn("alice");

        assertTrue(guard(config, client, mapping, redis).isActive(UID));

        verify(redis).set(eq("casdoor:active:" + UID), eq("ok"), eq(60L));
        verify(redis).set(contains("casdoor:subject:"), eq(SUBJECT), eq(3600L));
    }

    @Test
    void forbiddenAccountIsRejectedAndCachedAsDenied() throws Exception {
        CasdoorProperties config = enabledConfig();
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        RedisUtils redis = mock(RedisUtils.class);

        when(mapping.findSubject(config.getIssuer(), UID)).thenReturn(SUBJECT);
        when(client.usernameForSubject(SUBJECT))
                .thenThrow(new StatusFailException("用户名或密码错误，或账号已被禁用"));

        assertFalse(guard(config, client, mapping, redis).isActive(UID));

        verify(redis).set(eq("casdoor:active:" + UID), eq("denied"), eq(300L));
    }

    /** 认证中心抖动不能被当成封禁，否则一次超时就把全站用户踢下线。 */
    @Test
    void unavailableCenterFailsOpenWithShortCache() throws Exception {
        CasdoorProperties config = enabledConfig();
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        RedisUtils redis = mock(RedisUtils.class);

        when(mapping.findSubject(config.getIssuer(), UID)).thenReturn(SUBJECT);
        when(client.usernameForSubject(SUBJECT)).thenThrow(new CasdoorUnavailableException());

        assertTrue(guard(config, client, mapping, redis).isActive(UID));

        verify(redis).set(eq("casdoor:active:" + UID), eq("ok"), eq(5L));
    }

    @Test
    void accountWithoutMappingSkipsCenterCheck() {
        CasdoorProperties config = enabledConfig();
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        RedisUtils redis = mock(RedisUtils.class);

        when(mapping.findSubject(config.getIssuer(), UID)).thenReturn(null);

        assertTrue(guard(config, client, mapping, redis).isActive(UID));
        verifyNoInteractions(client);
    }

    @Test
    void cachedDenialShortCircuits() {
        CasdoorProperties config = enabledConfig();
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        RedisUtils redis = mock(RedisUtils.class);

        when(redis.get("casdoor:active:" + UID)).thenReturn("denied");

        assertFalse(guard(config, client, mapping, redis).isActive(UID));
        verify(mapping, never()).findSubject(any(), any());
        verifyNoInteractions(client);
    }
}
