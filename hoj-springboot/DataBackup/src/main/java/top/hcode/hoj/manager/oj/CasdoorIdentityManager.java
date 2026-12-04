package top.hcode.hoj.manager.oj;

import cn.hutool.json.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.config.NacosSwitchConfig;
import top.hcode.hoj.dao.user.*;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.entity.user.*;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.manager.msg.NoticeManager;
import top.hcode.hoj.utils.UsernameUtils;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CasdoorIdentityManager {
    private final CasdoorProperties config;
    private final CasdoorIdentityMapper identities;
    private final UserInfoEntityService users;
    private final UserRoleEntityService roles;
    private final UserRecordEntityService records;
    private final NacosSwitchConfig switches;
    private final NoticeManager notices;

    @Transactional(rollbackFor = Exception.class)
    public String resolve(JSONObject profile) throws StatusFailException {
        return resolve(profile, config.isAutoProvision());
    }

    /**
     * @param allowProvision 是否允许为尚无映射的身份自动开通 OJ 账号。
     *                       「首次登录即开通」由 autoProvision 开关控制；
     *                       OJ 内主动注册的调用方应显式传 true，避免 autoProvision=false 时注册必然失败。
     */
    @Transactional(rollbackFor = Exception.class)
    public String resolve(JSONObject profile, boolean allowProvision) throws StatusFailException {
        String subject = profile.getStr("sub");
        if (subject == null || subject.isBlank() || subject.length() > 100)
            throw new StatusFailException("认证中心返回的身份无效");
        String uid = identities.findUid(config.getIssuer(), subject);
        boolean staleMapping = false;
        if (uid != null) {
            UserInfo user = users.getById(uid);
            if (user == null) {
                // 历史残留：映射指向的 OJ 账号已被删除。清掉映射再按新身份处理，
                // 否则该 subject 会永久卡在「OJ 账号不存在」，auto-provision 也救不回来。
                identities.deleteBySubject(config.getIssuer(), subject);
                uid = null;
                staleMapping = true;
            } else if (user.getStatus() != 0) {
                throw new StatusFailException("OJ 账号已被禁用");
            } else {
                return uid;
            }
        }
        if (!allowProvision || !switches.getWebConfig().getRegister())
            throw new StatusFailException(staleMapping
                    ? "原 OJ 账号已被删除，如需继续使用请重新注册或联系管理员"
                    : "账号尚未迁移，请联系管理员完成身份映射");
        String name = profile.getStr("preferred_username");
        String email = Boolean.TRUE.equals(profile.getBool("email_verified")) ? profile.getStr("email") : null;
        if (!UsernameUtils.isValid(name) || (email != null && email.length() > 255))
            throw new StatusFailException(UsernameUtils.hint());
        QueryWrapper<UserInfo> query = new QueryWrapper<UserInfo>().eq("username", name);
        if (email != null && !email.isBlank()) query.or().eq("email", email);
        if (users.count(query) != 0) throw new StatusFailException("存在同名或同邮箱旧账号，请通过迁移工具绑定");
        uid = UUID.randomUUID().toString().replace("-", "");
        // No local credential: Casdoor owns password authentication.
        if (!users.save(new UserInfo().setUuid(uid).setUsername(name).setEmail(email).setPassword("!casdoor"))
                || !roles.save(new UserRole().setUid(uid).setRoleId(1002L))
                || !records.save(new UserRecord().setUid(uid)))
            throw new StatusFailException("创建 OJ 业务账号失败");
        identities.insert(config.getIssuer(), subject, uid);
        notices.syncNoticeToNewRegisterUser(uid);
        return uid;
    }
}
