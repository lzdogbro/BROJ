package top.hcode.hoj.manager.oj;

import cn.hutool.core.lang.Validator;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.config.NacosSwitchConfig;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.manager.email.EmailManager;
import top.hcode.hoj.manager.sms.SmsManager;
import top.hcode.hoj.pojo.dto.LoginDTO;
import top.hcode.hoj.pojo.entity.user.UserInfo;
import top.hcode.hoj.pojo.vo.UserInfoVO;
import top.hcode.hoj.utils.IpUtils;
import top.hcode.hoj.utils.PasswordUtils;
import top.hcode.hoj.utils.RedisUtils;
import top.hcode.hoj.utils.UsernameUtils;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * OJ 侧的账号操作代理：
 * - 注册（Casdoor 公开 signup）与自动登录；
 * - 找回密码（邮箱 / 手机号验证码）：OJ 发码，验证通过后用应用凭据把密码写回 Casdoor；
 * - 绑定找回邮箱 / 手机号。
 * 账号凭据只存在于 Casdoor，OJ 不保存密码。
 *
 * 重置限制（防滥用）：
 * - 同一账号 5 天内最多成功重置 1 次；
 * - 一次重置流程（验证码有效期 10 分钟）内最多获取 2 条验证码，邮箱/手机号共用计数。
 */
@Service
@RequiredArgsConstructor
public class CasdoorAccountManager {
    private static final Pattern PHONE = Pattern.compile("^1[3-9]\\d{9}$");
    private static final int CODE_TTL_SECONDS = 600;
    private static final int CODE_MAX_ATTEMPTS = 5;
    private static final int CODES_PER_RESET = 2;
    private static final int RESET_COOLDOWN_SECONDS = 5 * 24 * 60 * 60;

    private final CasdoorProperties config;
    private final CasdoorClient client;
    private final CasdoorPasswordManager passwords;
    private final RedisUtils redis;
    private final JdbcTemplate jdbcTemplate;
    private final UserInfoEntityService users;
    private final EmailManager emailManager;
    private final SmsManager smsManager;
    private final NacosSwitchConfig switches;

    public boolean isEmailReady() {
        try {
            return emailManager.isOk();
        } catch (Exception e) {
            // Nacos 配置尚未就绪时按“未配置”处理，避免 /config 直接 500
            return false;
        }
    }

    public boolean isSmsReady() {
        try {
            return smsManager.isOk();
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 自助注册是否开放。唯一真源是 OJ 的 webConfig.register（管理端「网站设置」），
     * 与 Casdoor 应用的 enableSignUp 需由运维保持一致，此处只保证 OJ 侧口径统一。
     */
    public boolean isRegisterEnabled() {
        try {
            return config.isEnabled() && switches.getWebConfig().getRegister();
        } catch (Exception e) {
            // Nacos 配置尚未就绪时按「未开放」处理，避免 /config 直接 500
            return false;
        }
    }

    public UserInfoVO register(String username, String displayName, String password,
            HttpServletRequest request, HttpServletResponse response) throws StatusFailException {
        if (!config.isEnabled()) {
            throw new StatusFailException("Casdoor 认证未启用");
        }
        // 前端只在 websiteConfig.register 为真时显示注册入口，这里补上服务端硬门禁：
        // 直连 /api/auth/casdoor/register 也必须被挡住，否则会在 Casdoor 里留下无法开通 OJ 账号的脏号。
        if (!isRegisterEnabled()) {
            throw new StatusFailException("本站已关闭自助注册");
        }
        String name = username == null ? "" : username.trim();
        if (!UsernameUtils.isValid(name)) {
            throw new StatusFailException(UsernameUtils.hint());
        }
        if (password == null || password.length() < 8 || password.length() > 64 || password.contains(" ")) {
            throw new StatusFailException("密码需为 8~64 位且不能包含空格");
        }
        String display = displayName == null || displayName.isBlank() ? name : displayName.trim();
        if (display.length() > 50) {
            throw new StatusFailException("昵称不能超过 50 个字符");
        }
        String limitKey = "casdoor:register:" + IpUtils.getUserIpAddr(request);
        Object used = redis.get(limitKey);
        int count = used instanceof Number ? ((Number) used).intValue() : 0;
        // 校园网常见整栋 NAT 共用一个出口 IP，阈值放宽到 100 次/小时，避免误伤批量注册
        if (count >= 100) {
            throw new StatusFailException("注册过于频繁，请稍后再试");
        }
        redis.set(limitKey, count + 1, 3600);

        // Casdoor 建号后无法回滚，所以能本地判定的冲突必须先挡住：
        // 否则认证中心已建号、OJ 却因「存在同名旧账号」拒绝开通，留下谁也登不进的脏号。
        if (users.count(new QueryWrapper<UserInfo>().eq("username", name)) > 0) {
            throw new StatusFailException("该用户名已被注册");
        }

        // Casdoor 的 /api/signup 硬性拒绝非 ASCII 用户名（"may only contain alphanumeric..."），
        // 含汉字的账号改由 OJ 直接写入 casdoor.user 创建；ASCII 账号仍走 Casdoor 官方注册。
        CasdoorClient.SignupOutcome outcome;
        if (UsernameUtils.containsCjk(name)) {
            createCasdoorUserForCjk(name, display, password);
            outcome = CasdoorClient.SignupOutcome.CREATED;
        } else {
            outcome = client.signup(name, display, password);
        }

        // 注册完直接登录：本次注册就是用户明确意图，显式允许开通 OJ 账号，
        // 不受 autoProvision（仅约束「首次登录即开通」）影响，否则 autoProvision=false 时注册必然失败。
        LoginDTO dto = new LoginDTO();
        dto.setUsername(name);
        dto.setPassword(password);
        try {
            return passwords.login(dto, request, response, false, true);
        } catch (StatusFailException e) {
            if (outcome == CasdoorClient.SignupOutcome.ALREADY_EXISTS) {
                // 账号已存在且这次密码也对不上 —— 就是重名，不是续跑
                throw new StatusFailException("该用户名已被注册");
            }
            // 本次新建却登录失败（DB 抖动、开关刚被关闭等）：账号已能在登录页使用，重试注册也能续跑。
            throw new StatusFailException("注册已提交但自动登录失败，请直接用该账号密码登录；若仍失败请联系管理员");
        }
    }

    /**
     * user.signup_application 存的是应用裸名（broj），不是「owner/name」完整 id；
     * 写成完整 id 会让 Casdoor 登录时报「the application for user xxx is not found」。
     */
    private String casdoorApplicationId() {
        return config.getApplication();
    }

    /**
     * 直接写入 Casdoor 用户表创建账号（仅用于含汉字的用户名）。
     * Casdoor 注册接口不允许非 ASCII 用户名，但它的登录校验只认库里的 bcrypt 密码，
     * 因此手工建的号可以正常登录、也能被 OJ 的正常开通流程接住。
     */
    private void createCasdoorUserForCjk(String name, String display, String password) throws StatusFailException {
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM casdoor.`user` WHERE owner = ? AND name = ?",
                Integer.class, config.getOrganization(), name);
        if (exists != null && exists > 0) {
            throw new StatusFailException("该用户名已被注册");
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO casdoor.`user` (owner, name, id, display_name, type, password, password_type,"
                            + " signup_application, is_admin, created_time, updated_time)"
                            + " VALUES (?, ?, ?, ?, 'normal', ?, 'bcrypt', ?, 0, NOW(), NOW())",
                    config.getOrganization(), name, UUID.randomUUID().toString(), display,
                    PasswordUtils.encode(password), casdoorApplicationId());
        } catch (DuplicateKeyException e) {
            throw new StatusFailException("该用户名已被注册");
        }
    }

    /**
     * 找回密码第一步：按渠道发送验证码。
     * channel = email（默认，走已绑定邮箱）| phone（走已绑定手机号）。
     * 账号不存在时静默返回，避免枚举。
     */
    public void requestPasswordReset(String account, String channel, HttpServletRequest request)
            throws StatusFailException {
        String name = account == null ? "" : account.trim();
        if (name.isBlank() || name.length() > 100) {
            throw new StatusFailException("请输入用户名或邮箱/手机号");
        }
        if (bump("casdoor:forgot:ip:" + IpUtils.getUserIpAddr(request), 3600) > 20) {
            throw new StatusFailException("操作过于频繁，请稍后再试");
        }
        UserInfo user = findUser(name);
        if (user == null) {
            return;
        }
        ensureResetAllowed(user);
        ensureCodeQuota(user);

        boolean phoneChannel = "phone".equalsIgnoreCase(channel);
        if (phoneChannel) {
            if (StrUtil.isBlank(user.getPhone())) {
                throw new StatusFailException("该账号尚未绑定手机号，请先绑定或改用邮箱找回");
            }
            if (!isSmsReady()) {
                throw new StatusFailException("本站暂未配置短信服务，请联系管理员重置密码");
            }
            if (redis.hasKey("casdoor:forgot:lock:" + user.getUuid())) {
                throw new StatusFailException("验证码发送过于频繁，请一分钟后再试");
            }
            String code = RandomUtil.randomNumbers(6);
            storeForgotCode(user.getUuid(), code);
            try {
                smsManager.sendCode(user.getPhone(), code);
            } catch (StatusFailException e) {
                redis.del("casdoor:forgot:code:" + user.getUuid());
                throw e;
            }
            countResetCode(user.getUuid());
            return;
        }

        if (StrUtil.isBlank(user.getEmail())) {
            throw new StatusFailException("该账号尚未绑定邮箱，请联系管理员重置密码");
        }
        if (redis.hasKey("casdoor:forgot:lock:" + user.getUuid())) {
            throw new StatusFailException("验证码发送过于频繁，请一分钟后再试");
        }
        if (!isEmailReady()) {
            throw new StatusFailException("本站暂未配置邮件服务，请联系管理员重置密码");
        }
        String code = RandomUtil.randomNumbers(6);
        storeForgotCode(user.getUuid(), code);
        try {
            emailManager.sendSecurityCode(user.getEmail(), code, "重置密码");
        } catch (Exception e) {
            // 发送失败不能把验证码留在 Redis 里，否则用户会拿着一个永远收不到的码反复尝试
            redis.del("casdoor:forgot:code:" + user.getUuid());
            redis.del("casdoor:forgot:try:" + user.getUuid());
            throw new StatusFailException("验证码发送失败，请稍后再试");
        }
        countResetCode(user.getUuid());
    }

    /** 找回密码第二步：校验验证码并写回新密码。 */
    public void resetPasswordByCode(String account, String code, String newPassword) throws StatusFailException {
        String name = account == null ? "" : account.trim();
        if (code == null || !code.matches("\\d{6}")) {
            throw new StatusFailException("验证码错误或已过期");
        }
        if (newPassword == null || newPassword.length() < 8 || newPassword.length() > 64
                || newPassword.contains(" ")) {
            throw new StatusFailException("密码需为 8~64 位且不能包含空格");
        }
        UserInfo user = findUser(name);
        if (user == null) {
            throw new StatusFailException("验证码错误或已过期");
        }
        ensureResetAllowed(user);
        verifyCode("casdoor:forgot", user.getUuid(), code);
        client.resetPassword(user.getUsername(), newPassword);
        redis.del("casdoor:forgot:code:" + user.getUuid());
        redis.del("casdoor:forgot:try:" + user.getUuid());
        redis.del("casdoor:reset:codes:" + user.getUuid());
        // 5 天内不允许再次重置
        redis.set("casdoor:reset:done:" + user.getUuid(), "1", RESET_COOLDOWN_SECONDS);
    }

    /** 已登录用户绑定/更换找回邮箱：第一步发验证码到新邮箱。 */
    public void requestEmailCode(String uid, String email) throws StatusFailException {
        String address = email == null ? "" : email.trim();
        if (address.length() > 255 || !Validator.isEmail(address)) {
            throw new StatusFailException("邮箱格式不正确");
        }
        if (redis.hasKey("casdoor:bind:lock:" + uid)) {
            throw new StatusFailException("验证码发送过于频繁，请一分钟后再试");
        }
        if (users.count(new QueryWrapper<UserInfo>().eq("email", address).ne("uuid", uid)) > 0) {
            throw new StatusFailException("该邮箱已被其他账号使用");
        }
        if (!isEmailReady()) {
            throw new StatusFailException("本站暂未配置邮件服务，请联系管理员");
        }
        String code = RandomUtil.randomNumbers(6);
        redis.set("casdoor:bind:code:" + uid, code, CODE_TTL_SECONDS);
        redis.set("casdoor:bind:email:" + uid, address, CODE_TTL_SECONDS);
        redis.set("casdoor:bind:try:" + uid, 0, CODE_TTL_SECONDS);
        redis.set("casdoor:bind:lock:" + uid, 1, 60);
        emailManager.sendSecurityCode(address, code, "绑定邮箱");
    }

    /** 已登录用户绑定/更换找回邮箱：第二步校验并写入 OJ 资料。 */
    public void confirmEmail(String uid, String email, String code) throws StatusFailException {
        String address = email == null ? "" : email.trim();
        Object saved = redis.get("casdoor:bind:email:" + uid);
        if (!(saved instanceof String savedEmail) || !savedEmail.equals(address)) {
            throw new StatusFailException("验证码错误或已过期");
        }
        verifyCode("casdoor:bind", uid, code);
        if (users.getById(uid) == null) {
            throw new StatusFailException("账号不存在");
        }
        if (users.count(new QueryWrapper<UserInfo>().eq("email", address).ne("uuid", uid)) > 0) {
            throw new StatusFailException("该邮箱已被其他账号使用");
        }
        // 只更新 email 列：HOJ 的全局字段策略会把实体里的 null 字段一起写回（gender 非空约束会崩）
        if (!users.update(new UpdateWrapper<UserInfo>().set("email", address).eq("uuid", uid))) {
            throw new StatusFailException("邮箱保存失败，请稍后重试");
        }
        redis.del("casdoor:bind:code:" + uid);
        redis.del("casdoor:bind:email:" + uid);
        redis.del("casdoor:bind:try:" + uid);
    }

    /** 已登录用户绑定/更换找回手机号：第一步发短信验证码。 */
    public void requestPhoneCode(String uid, String phone) throws StatusFailException {
        String number = phone == null ? "" : phone.trim();
        if (!PHONE.matcher(number).matches()) {
            throw new StatusFailException("请输入正确的 11 位手机号");
        }
        if (users.count(new QueryWrapper<UserInfo>().eq("phone", number).ne("uuid", uid)) > 0) {
            throw new StatusFailException("该手机号已被其他账号绑定");
        }
        if (redis.hasKey("casdoor:phone:lock:" + uid)) {
            throw new StatusFailException("验证码发送过于频繁，请一分钟后再试");
        }
        if (!isSmsReady()) {
            throw new StatusFailException("本站暂未配置短信服务，请联系管理员");
        }
        String code = RandomUtil.randomNumbers(6);
        redis.set("casdoor:phone:code:" + uid, code, CODE_TTL_SECONDS);
        redis.set("casdoor:phone:target:" + uid, number, CODE_TTL_SECONDS);
        redis.set("casdoor:phone:try:" + uid, 0, CODE_TTL_SECONDS);
        redis.set("casdoor:phone:lock:" + uid, 1, 60);
        try {
            smsManager.sendCode(number, code);
        } catch (StatusFailException e) {
            redis.del("casdoor:phone:code:" + uid);
            throw e;
        }
    }

    /** 已登录用户绑定/更换找回手机号：第二步校验并写入 OJ 资料。 */
    public void confirmPhone(String uid, String phone, String code) throws StatusFailException {
        String number = phone == null ? "" : phone.trim();
        Object saved = redis.get("casdoor:phone:target:" + uid);
        if (!(saved instanceof String savedPhone) || !savedPhone.equals(number)) {
            throw new StatusFailException("验证码错误或已过期");
        }
        verifyCode("casdoor:phone", uid, code);
        if (users.getById(uid) == null) {
            throw new StatusFailException("账号不存在");
        }
        if (users.count(new QueryWrapper<UserInfo>().eq("phone", number).ne("uuid", uid)) > 0) {
            throw new StatusFailException("该手机号已被其他账号绑定");
        }
        if (!users.update(new UpdateWrapper<UserInfo>().set("phone", number).eq("uuid", uid))) {
            throw new StatusFailException("手机号保存失败，请稍后重试");
        }
        redis.del("casdoor:phone:code:" + uid);
        redis.del("casdoor:phone:target:" + uid);
        redis.del("casdoor:phone:try:" + uid);
    }

    /** 当前已绑定的找回手机号（脱敏前原值，仅返回给本人）。 */
    public String currentPhone(String uid) {
        UserInfo user = users.getById(uid);
        return user == null ? null : user.getPhone();
    }

    private void storeForgotCode(String uid, String code) {
        redis.set("casdoor:forgot:code:" + uid, code, CODE_TTL_SECONDS);
        redis.set("casdoor:forgot:try:" + uid, 0, CODE_TTL_SECONDS);
        redis.set("casdoor:forgot:lock:" + uid, 1, 60);
    }

    /** 5 天内只允许成功重置一次。 */
    private void ensureResetAllowed(UserInfo user) throws StatusFailException {
        String key = "casdoor:reset:done:" + user.getUuid();
        if (!redis.hasKey(key)) {
            return;
        }
        long ttl = Math.max(redis.getExpire(key), 0);
        // 向上取整，避免 4.99 天显示成“4 天”
        long days = (ttl + 86399) / 86400;
        long hours = (ttl % 86400 + 3599) / 3600;
        String remain = days > 0 ? days + " 天" : Math.max(hours, 1) + " 小时";
        throw new StatusFailException("该账号 5 天内只能重置一次密码，请在 " + remain + "后再试");
    }

    /** 一次重置流程内最多获取 2 条验证码（邮箱/手机号共用）。 */
    private void ensureCodeQuota(UserInfo user) throws StatusFailException {
        String key = "casdoor:reset:codes:" + user.getUuid();
        Object value = redis.get(key);
        int used = value instanceof Number ? ((Number) value).intValue() : 0;
        if (used >= CODES_PER_RESET) {
            throw new StatusFailException("本次重置最多获取 2 条验证码，请 10 分钟后再试");
        }
    }

    private void countResetCode(String uid) {
        String key = "casdoor:reset:codes:" + uid;
        Object value = redis.get(key);
        int used = value instanceof Number ? ((Number) value).intValue() : 0;
        redis.set(key, used + 1, CODE_TTL_SECONDS);
    }

    private UserInfo findUser(String account) {
        if (account == null || account.isBlank()) {
            return null;
        }
        UserInfo user = users.getOne(new QueryWrapper<UserInfo>().eq("username", account), false);
        if (user == null && account.contains("@")) {
            user = users.getOne(new QueryWrapper<UserInfo>().eq("email", account), false);
        }
        if (user == null && PHONE.matcher(account).matches()) {
            user = users.getOne(new QueryWrapper<UserInfo>().eq("phone", account), false);
        }
        return user;
    }

    private void verifyCode(String prefix, String uid, String code) throws StatusFailException {
        Object stored = redis.get(prefix + ":code:" + uid);
        if (!(stored instanceof String expected) || !expected.equals(code)) {
            Object attempts = redis.get(prefix + ":try:" + uid);
            int count = attempts instanceof Number ? ((Number) attempts).intValue() : 0;
            if (count + 1 >= CODE_MAX_ATTEMPTS) {
                redis.del(prefix + ":code:" + uid);
                redis.del(prefix + ":try:" + uid);
            } else {
                redis.set(prefix + ":try:" + uid, count + 1, CODE_TTL_SECONDS);
            }
            throw new StatusFailException("验证码错误或已过期");
        }
    }

    private int bump(String key, long ttlSeconds) {
        Object value = redis.get(key);
        int count = value instanceof Number ? ((Number) value).intValue() : 0;
        redis.set(key, count + 1, ttlSeconds);
        return count + 1;
    }
}
