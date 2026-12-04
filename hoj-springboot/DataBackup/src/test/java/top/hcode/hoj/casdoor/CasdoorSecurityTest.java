package top.hcode.hoj.casdoor;

import cn.hutool.json.JSONUtil;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.hcode.hoj.config.*;
import top.hcode.hoj.controller.oj.CasdoorController;
import top.hcode.hoj.dao.user.*;
import top.hcode.hoj.manager.oj.*;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.entity.user.UserInfo;
import top.hcode.hoj.manager.msg.NoticeManager;
import top.hcode.hoj.utils.JwtUtils;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CasdoorSecurityTest {
    @Test
    @SuppressWarnings("unchecked")
    void callbackRequiresBrowserBindingAndCannotReplay() throws Exception {
        CasdoorProperties config = new CasdoorProperties(); config.setEnabled(true);
        RedisTemplate<String, Object> redis = mock(RedisTemplate.class);
        ValueOperations<String, Object> values = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(values);
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorController controller = new CasdoorController(config, client, mock(CasdoorIdentityManager.class), mock(CasdoorAccountManager.class),
                redis, mock(UserRoleEntityService.class), mock(SessionEntityService.class), mock(JwtUtils.class));
        String state = "a".repeat(43);
        when(values.getAndDelete("casdoor:state:" + state)).thenReturn(
                JSONUtil.toJsonStr(Map.of("binding", "expected", "verifier", "secret")), null);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("hoj_casdoor_state", "attacker"));
        assertThrows(Exception.class, () -> controller.callback(Map.of("code", "code", "state", state), request, new MockHttpServletResponse()));
        request.setCookies(new Cookie("hoj_casdoor_state", "expected"));
        assertThrows(Exception.class, () -> controller.callback(Map.of("code", "code", "state", state), request, new MockHttpServletResponse()));
        verifyNoInteractions(client);
    }

    @Test
    void importedSubjectPreservesUidAndBannedUsersAreDenied() throws Exception {
        CasdoorProperties config = new CasdoorProperties();
        CasdoorIdentityMapper mappings = mock(CasdoorIdentityMapper.class);
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        UserRoleEntityService roles = mock(UserRoleEntityService.class);
        CasdoorIdentityManager manager = new CasdoorIdentityManager(config, mappings, users, roles,
                mock(UserRecordEntityService.class), mock(NacosSwitchConfig.class), mock(NoticeManager.class));
        when(mappings.findUid(config.getIssuer(), "subject")).thenReturn("original-uid");
        when(users.getById("original-uid")).thenReturn(new UserInfo().setUuid("original-uid").setStatus(0));
        assertEquals("original-uid", manager.resolve(JSONUtil.createObj().set("sub", "subject").set("preferred_username", "renamed")));
        verifyNoInteractions(roles);
        when(users.getById("original-uid")).thenReturn(new UserInfo().setStatus(-1));
        assertThrows(Exception.class, () -> manager.resolve(JSONUtil.createObj().set("sub", "subject")));
    }

    @Test
    void unknownSubjectCannotClaimExistingUsernameWhenProvisioningDisabled() {
        CasdoorProperties config = new CasdoorProperties();
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        CasdoorIdentityManager manager = new CasdoorIdentityManager(config, mock(CasdoorIdentityMapper.class), users,
                mock(UserRoleEntityService.class), mock(UserRecordEntityService.class), mock(NacosSwitchConfig.class), mock(NoticeManager.class));
        assertThrows(Exception.class, () -> manager.resolve(JSONUtil.createObj().set("sub", "unknown").set("preferred_username", "root")));
        verifyNoInteractions(users);
    }

    @Test
    void enabledConfigurationRejectsRemoteHttpAndMissingCredentials() {
        CasdoorProperties config = new CasdoorProperties(); config.setEnabled(true);
        assertThrows(IllegalStateException.class, config::validate);
        config.setClientId("client"); config.setClientSecret("secret");
        config.setEndpoint("http://example.com");
        assertThrows(IllegalStateException.class, config::validate);
        config.setEndpoint("http://localhost:8001");
        assertDoesNotThrow(config::validate);
        config.setEndpoint("http://casdoor:8000");
        config.setAllowInsecureEndpoint(true);
        assertDoesNotThrow(config::validate);
        config.setIssuer("http://casdoor:8000");
        assertThrows(IllegalStateException.class, config::validate);
    }
}
