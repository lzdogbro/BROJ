package top.hcode.hoj.casdoor;

import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.config.NacosSwitchConfig;
import top.hcode.hoj.config.WebConfig;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.dao.user.UserRecordEntityService;
import top.hcode.hoj.dao.user.UserRoleEntityService;
import top.hcode.hoj.manager.email.EmailManager;
import top.hcode.hoj.manager.msg.NoticeManager;
import top.hcode.hoj.manager.oj.CasdoorAccountManager;
import top.hcode.hoj.manager.oj.CasdoorClient;
import top.hcode.hoj.manager.oj.CasdoorIdentityManager;
import top.hcode.hoj.manager.oj.CasdoorPasswordManager;
import top.hcode.hoj.manager.sms.SmsManager;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.entity.user.UserInfo;
import top.hcode.hoj.pojo.vo.UserInfoVO;
import top.hcode.hoj.utils.RedisUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 账号生命周期：删除后的身份映射自愈、注册开关门禁、注册脏号防护与中断续跑。
 */
class CasdoorAccountLifecycleTest {

    private static final String SUBJECT = "subject-1";
    private static final String STALE_UID = "deleted-uid";

    private static CasdoorIdentityManager identityManager(CasdoorProperties config,
            CasdoorIdentityMapper mapping,
            UserInfoEntityService users,
            UserRoleEntityService roles,
            UserRecordEntityService records,
            NacosSwitchConfig switches) {
        return new CasdoorIdentityManager(config, mapping, users, roles, records, switches, mock(NoticeManager.class));
    }

    private static NacosSwitchConfig switchesWithRegister(boolean register) {
        NacosSwitchConfig switches = mock(NacosSwitchConfig.class);
        WebConfig web = mock(WebConfig.class);
        when(switches.getWebConfig()).thenReturn(web);
        when(web.getRegister()).thenReturn(register);
        return switches;
    }

    private static JSONObject profile() {
        return JSONUtil.createObj().set("sub", SUBJECT).set("preferred_username", "alice");
    }

    private static CasdoorAccountManager accountManager(UserInfoEntityService users, CasdoorClient client,
            CasdoorPasswordManager passwords, boolean registerOpen) {
        CasdoorProperties config = new CasdoorProperties();
        config.setEnabled(true);
        return new CasdoorAccountManager(config, client, passwords, mock(RedisUtils.class),
                mock(org.springframework.jdbc.core.JdbcTemplate.class), users,
                mock(EmailManager.class), mock(SmsManager.class), switchesWithRegister(registerOpen));
    }

    /** 映射指向的 OJ 账号已被删除时：清掉残留映射，并允许注册流程重新开通。 */
    @Test
    void staleMappingIsClearedAndAccountReprovisioned() throws Exception {
        CasdoorProperties config = new CasdoorProperties();
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        UserRoleEntityService roles = mock(UserRoleEntityService.class);
        UserRecordEntityService records = mock(UserRecordEntityService.class);
        NacosSwitchConfig switches = switchesWithRegister(true);

        when(mapping.findUid(config.getIssuer(), SUBJECT)).thenReturn(STALE_UID);
        when(users.getById(STALE_UID)).thenReturn(null);
        when(users.count(any())).thenReturn(0L);
        when(users.save(any(UserInfo.class))).thenReturn(true);
        when(roles.save(any())).thenReturn(true);
        when(records.save(any())).thenReturn(true);

        String uid = identityManager(config, mapping, users, roles, records, switches).resolve(profile(), true);

        assertNotEquals(STALE_UID, uid);
        verify(mapping).deleteBySubject(config.getIssuer(), SUBJECT);
        verify(mapping).insert(config.getIssuer(), SUBJECT, uid);
    }

    /** 同一场景但不允许自动开通（普通登录路径）：清映射，并给出区别于「尚未迁移」的提示。 */
    @Test
    void staleMappingWithoutProvisionReportsDeletedAccount() {
        CasdoorProperties config = new CasdoorProperties();
        CasdoorIdentityMapper mapping = mock(CasdoorIdentityMapper.class);
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        CasdoorIdentityManager manager = identityManager(config, mapping, users,
                mock(UserRoleEntityService.class), mock(UserRecordEntityService.class), switchesWithRegister(true));

        when(mapping.findUid(config.getIssuer(), SUBJECT)).thenReturn(STALE_UID);
        when(users.getById(STALE_UID)).thenReturn(null);

        StatusFailException error = assertThrows(StatusFailException.class, () -> manager.resolve(profile(), false));

        assertTrue(error.getMessage().contains("已被删除"), error.getMessage());
        verify(mapping).deleteBySubject(config.getIssuer(), SUBJECT);
        verify(mapping, never()).insert(any(), any(), any());
    }

    /** OJ 关闭注册时，直连注册接口必须被挡住，且不得在 Casdoor 侧留下脏号。 */
    @Test
    void registerIsRejectedWhenSiteRegistrationClosed() {
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorAccountManager manager = accountManager(mock(UserInfoEntityService.class), client,
                mock(CasdoorPasswordManager.class), false);

        StatusFailException error = assertThrows(StatusFailException.class,
                () -> manager.register("alice", "Alice", "password123",
                        new MockHttpServletRequest(), new MockHttpServletResponse()));

        assertEquals("本站已关闭自助注册", error.getMessage());
        verifyNoInteractions(client);
    }

    /** OJ 已存在同名账号时必须先挡住，不能先在 Casdoor 建号再失败。 */
    @Test
    void registerIsRejectedBeforeCasdoorWhenLocalUsernameExists() {
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        CasdoorClient client = mock(CasdoorClient.class);
        when(users.count(any())).thenReturn(1L);

        CasdoorAccountManager manager = accountManager(users, client, mock(CasdoorPasswordManager.class), true);

        StatusFailException error = assertThrows(StatusFailException.class,
                () -> manager.register("alice", "Alice", "password123",
                        new MockHttpServletRequest(), new MockHttpServletResponse()));

        assertEquals("该用户名已被注册", error.getMessage());
        verifyNoInteractions(client);
    }

    /** 上一次注册中途失败：同一用户名 + 同一密码重试时，应续跑成功而不是报「已被注册」。 */
    @Test
    void registerResumesInterruptedSignup() throws Exception {
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorPasswordManager passwords = mock(CasdoorPasswordManager.class);
        UserInfoVO expected = new UserInfoVO();

        when(users.count(any())).thenReturn(0L);
        when(client.signup("alice", "Alice", "password123")).thenReturn(CasdoorClient.SignupOutcome.ALREADY_EXISTS);
        when(passwords.login(any(), any(), any(), anyBoolean(), anyBoolean())).thenReturn(expected);

        CasdoorAccountManager manager = accountManager(users, client, passwords, true);

        UserInfoVO actual = manager.register("alice", "Alice", "password123",
                new MockHttpServletRequest(), new MockHttpServletResponse());

        assertSame(expected, actual);
        // 注册路径必须显式允许开通 OJ 账号，不受 autoProvision 开关影响
        verify(passwords).login(any(), any(), any(), eq(false), eq(true));
    }

    /** 同名已存在但密码不匹配：这不是续跑，必须按重名处理。 */
    @Test
    void registerReportsTakenUsernameWhenResumeLoginFails() throws Exception {
        UserInfoEntityService users = mock(UserInfoEntityService.class);
        CasdoorClient client = mock(CasdoorClient.class);
        CasdoorPasswordManager passwords = mock(CasdoorPasswordManager.class);

        when(users.count(any())).thenReturn(0L);
        when(client.signup(any(), any(), any())).thenReturn(CasdoorClient.SignupOutcome.ALREADY_EXISTS);
        when(passwords.login(any(), any(), any(), anyBoolean(), anyBoolean()))
                .thenThrow(new StatusFailException("用户名或密码错误"));

        CasdoorAccountManager manager = accountManager(users, client, passwords, true);

        StatusFailException error = assertThrows(StatusFailException.class,
                () -> manager.register("alice", "Alice", "wrong-password",
                        new MockHttpServletRequest(), new MockHttpServletResponse()));

        assertEquals("该用户名已被注册", error.getMessage());
    }
}
