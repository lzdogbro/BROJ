package top.hcode.hoj.casdoor;

import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.dao.user.*;
import top.hcode.hoj.manager.oj.*;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.dto.LoginDTO;
import top.hcode.hoj.pojo.entity.user.UserInfo;
import top.hcode.hoj.utils.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class CasdoorPasswordTest {
    @Test
    void mappedUsernameCannotAuthenticateAsAnotherCentralSubject() throws Exception {
        CasdoorProperties config = new CasdoorProperties();
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorIdentityManager identities = mock(CasdoorIdentityManager.class);
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        JwtUtils jwt = mock(JwtUtils.class);
        CasdoorPasswordManager manager = new CasdoorPasswordManager(config, client, identities, mapping, users,
                mock(UserRoleEntityService.class), mock(SessionEntityService.class), mock(RedisUtils.class), jwt);
        when(users.getOne(any(), eq(false))).thenReturn(new UserInfo().setUuid("original"));
        when(mapping.findSubject(config.getIssuer(), "original")).thenReturn("expected-subject");
        when(client.usernameForSubject("expected-subject")).thenReturn("central-name");
        when(client.authenticatePassword("central-name", "password")).thenReturn(JSONUtil.createObj().set("sub", "different-subject"));
        LoginDTO dto = new LoginDTO(); dto.setUsername("原用户名"); dto.setPassword("password");
        assertThrows(Exception.class, () -> manager.login(dto, new MockHttpServletRequest(), new MockHttpServletResponse(), false));
        verifyNoInteractions(identities, jwt);
    }
}
