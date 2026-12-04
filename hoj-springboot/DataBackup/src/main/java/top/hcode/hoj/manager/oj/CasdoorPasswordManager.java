package top.hcode.hoj.manager.oj;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.json.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.dao.user.*;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.dto.LoginDTO;
import top.hcode.hoj.pojo.entity.user.*;
import top.hcode.hoj.pojo.vo.*;
import top.hcode.hoj.utils.*;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CasdoorPasswordManager {
    private final CasdoorProperties config;
    private final CasdoorClient client;
    private final CasdoorIdentityManager identities;
    private final CasdoorIdentityMapper mappings;
    private final UserInfoEntityService users;
    private final UserRoleEntityService roles;
    private final SessionEntityService sessions;
    private final RedisUtils redis;
    private final JwtUtils jwt;

    public UserInfoVO login(LoginDTO dto, HttpServletRequest request, HttpServletResponse response, boolean admin)
            throws StatusFailException {
        return login(dto, request, response, admin, false);
    }

    /**
     * @param allowProvision 是否允许为尚无映射的 Casdoor 身份自动开通 OJ 账号。
     *                       登录路径沿用 autoProvision 开关；OJ 内注册路径显式传 true。
     */
    public UserInfoVO login(LoginDTO dto, HttpServletRequest request, HttpServletResponse response,
            boolean admin, boolean allowProvision) throws StatusFailException {
        String name = dto.getUsername() == null ? "" : dto.getUsername().trim();
        String password = dto.getPassword();
        if (name.isBlank() || name.length() > 255 || password == null || password.isEmpty() || password.length() > 1024)
            throw new StatusFailException("请输入有效的用户名和密码");
        String key = "casdoor:password-fail:" + IpUtils.getUserIpAddr(request) + ":" + name;
        Object previous = redis.get(key);
        int failures = previous instanceof Number ? ((Number) previous).intValue() : 0;
        if (failures >= 20) throw new StatusFailException("登录失败次数过多，请半小时后重试");
        try {
            UserInfo local = users.getOne(new QueryWrapper<UserInfo>().eq("username", name), false);
            String subject = null;
            String centralName = name;
            if (local != null) {
                if (local.getStatus() != 0) throw new StatusFailException("账号已被禁用");
                subject = mappings.findSubject(config.getIssuer(), local.getUuid());
                if (subject == null) throw new StatusFailException("账号尚未完成迁移，请联系管理员");
                centralName = client.usernameForSubject(subject);
            }
            JSONObject profile = client.authenticatePassword(centralName, password);
            if (subject != null && !subject.equals(profile.getStr("sub")))
                throw new StatusFailException("认证身份与原账号不匹配");
            String uid = identities.resolve(profile, allowProvision);
            UserRolesVO user = roles.getUserRoles(uid, null);
            if (user == null || user.getStatus() != 0) throw new StatusFailException("账号不可用");
            List<String> roleList = user.getRoles().stream().map(Role::getRole).toList();
            if (admin && roleList.stream().noneMatch(role -> List.of("root", "admin", "problem_admin").contains(role)))
                throw new StatusFailException("该账号没有 OJ 管理权限");
            sessions.save(new Session().setUid(uid).setIp(IpUtils.getUserIpAddr(request)).setUserAgent(request.getHeader("User-Agent")));
            sessions.checkRemoteLogin(uid);
            response.setHeader("Authorization", jwt.generateToken(uid));
            response.setHeader("Access-Control-Expose-Headers", "Authorization");
            response.setHeader("Cache-Control", "no-store");
            redis.del(key);
            UserInfoVO result = new UserInfoVO();
            BeanUtil.copyProperties(user, result, "roles");
            result.setRoleList(roleList);
            return result;
        } catch (StatusFailException e) {
            redis.set(key, failures + 1, 1800);
            throw e;
        }
    }
}
