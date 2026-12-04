package top.hcode.hoj.controller.oj;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.json.JSONUtil;
import cn.hutool.json.JSONObject;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;
import top.hcode.hoj.annotation.AnonApi;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.common.result.CommonResult;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.manager.oj.*;
import top.hcode.hoj.dao.user.*;
import top.hcode.hoj.pojo.dto.CasdoorRegisterDTO;
import top.hcode.hoj.pojo.entity.user.*;
import top.hcode.hoj.pojo.vo.*;
import top.hcode.hoj.utils.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/auth/casdoor")
@RequiredArgsConstructor
public class CasdoorController {
    private final CasdoorProperties config;
    private final CasdoorClient client;
    private final CasdoorIdentityManager identities;
    private final CasdoorAccountManager accounts;
    private final RedisTemplate<String, Object> redisTemplate;
    private final UserRoleEntityService roles;
    private final SessionEntityService sessions;
    private final JwtUtils jwt;
    private static final String COOKIE = "hoj_casdoor_state";
    private static final SecureRandom RANDOM = new SecureRandom();

    @GetMapping("/config")
    @AnonApi
    public CommonResult<Map<String, Object>> configuration() {
        return CommonResult.successResponse(Map.of("enabled", config.isEnabled(),
                "registerEnabled", accounts.isRegisterEnabled(),
                "accountUrl", config.isEnabled() ? config.getIssuer() + "/account" : "",
                "emailReady", accounts.isEmailReady(),
                "smsReady", accounts.isSmsReady()));
    }

    /**
     * Register inside the OJ: creates the account in Casdoor server-side, then signs the user in,
     * so the browser never visits the unified-auth centre.
     */
    @PostMapping("/register")
    @AnonApi
    public CommonResult<UserInfoVO> register(@RequestBody CasdoorRegisterDTO body,
            HttpServletRequest request, HttpServletResponse response) throws Exception {
        requireEnabled();
        response.setHeader("Cache-Control", "no-store");
        return CommonResult.successResponse(accounts.register(body.getUsername(), body.getDisplayName(),
                body.getPassword(), request, response));
    }

    /** 忘记密码：第一步，向账号已绑定的邮箱发送验证码（账号不存在时静默返回）。 */
    @PostMapping("/forgot/request")
    @AnonApi
    public CommonResult<Void> forgotRequest(@RequestBody Map<String, String> body,
            HttpServletRequest request) throws Exception {
        requireEnabled();
        accounts.requestPasswordReset(body.get("account"), body.getOrDefault("channel", "email"), request);
        return CommonResult.successResponse();
    }

    /** 忘记密码：第二步，校验验证码并把新密码写回 Casdoor。 */
    @PostMapping("/forgot/confirm")
    @AnonApi
    public CommonResult<Void> forgotConfirm(@RequestBody Map<String, String> body) throws Exception {
        requireEnabled();
        accounts.resetPasswordByCode(body.get("account"), body.get("code"), body.get("password"));
        return CommonResult.successResponse();
    }

    /** 已登录用户绑定/更换找回邮箱：发送验证码到新邮箱。 */
    @PostMapping("/email/request")
    public CommonResult<Void> emailRequest(@RequestBody Map<String, String> body) throws Exception {
        requireEnabled();
        accounts.requestEmailCode(ShiroUtils.getProfile().getUid(), body.get("email"));
        return CommonResult.successResponse();
    }

    /** 已登录用户绑定/更换找回邮箱：校验验证码并保存。 */
    @PostMapping("/email/confirm")
    public CommonResult<Void> emailConfirm(@RequestBody Map<String, String> body) throws Exception {
        requireEnabled();
        accounts.confirmEmail(ShiroUtils.getProfile().getUid(), body.get("email"), body.get("code"));
        return CommonResult.successResponse();
    }

    /** 当前登录用户已绑定的找回手机号。 */
    @GetMapping("/phone")
    public CommonResult<Map<String, String>> currentPhone() throws Exception {
        requireEnabled();
        String phone = accounts.currentPhone(ShiroUtils.getProfile().getUid());
        return CommonResult.successResponse(Map.of("phone", phone == null ? "" : phone));
    }

    /** 已登录用户绑定/更换找回手机号：发送短信验证码。 */
    @PostMapping("/phone/request")
    public CommonResult<Void> phoneRequest(@RequestBody Map<String, String> body) throws Exception {
        requireEnabled();
        accounts.requestPhoneCode(ShiroUtils.getProfile().getUid(), body.get("phone"));
        return CommonResult.successResponse();
    }

    /** 已登录用户绑定/更换找回手机号：校验并保存。 */
    @PostMapping("/phone/confirm")
    public CommonResult<Void> phoneConfirm(@RequestBody Map<String, String> body) throws Exception {
        requireEnabled();
        accounts.confirmPhone(ShiroUtils.getProfile().getUid(), body.get("phone"), body.get("code"));
        return CommonResult.successResponse();
    }

    @GetMapping("/start")
    @AnonApi
    public CommonResult<Map<String, String>> start(HttpServletResponse response) throws Exception {
        return startFor(response, config.getRedirectUri());
    }

    @GetMapping("/dogti/start")
    @AnonApi
    public CommonResult<Map<String, String>> startDogti(HttpServletResponse response) throws Exception {
        return startFor(response, config.getDogtiRedirectUri());
    }

    private CommonResult<Map<String, String>> startFor(HttpServletResponse response, String redirectUri) throws Exception {
        requireEnabled();
        String state = random();
        String binding = random();
        String verifier = random();
        String challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        redisTemplate.opsForValue().set("casdoor:state:" + state,
                JSONUtil.toJsonStr(Map.of("binding", binding, "verifier", verifier, "redirectUri", redirectUri)), 5, TimeUnit.MINUTES);
        cookie(response, binding, 300);
        response.setHeader("Cache-Control", "no-store");
        return CommonResult.successResponse(Map.of("state", state, "url", config.getIssuer() + "/login/oauth/authorize?"
                + CasdoorClient.form(Map.of("client_id", config.getClientId(), "response_type", "code",
                    "redirect_uri", redirectUri, "scope", "openid profile email", "state", state,
                    "code_challenge", challenge, "code_challenge_method", "S256"))));
    }

    @PostMapping("/callback")
    @AnonApi
    public CommonResult<UserInfoVO> callback(@RequestBody Map<String, String> body,
            HttpServletRequest request, HttpServletResponse response) throws Exception {
        requireEnabled();
        response.setHeader("Cache-Control", "no-store");
        String state = body.get("state");
        String code = body.get("code");
        if (state == null || !state.matches("[A-Za-z0-9_-]{43}") || code == null || code.isBlank() || code.length() > 4096)
            throw new StatusFailException("无效的认证回调");
        String binding = request.getCookies() == null ? "" : Arrays.stream(request.getCookies())
                .filter(c -> COOKIE.equals(c.getName())).map(Cookie::getValue).findFirst().orElse("");
        // GETDEL is atomic: one authorization transaction can be consumed only once.
        Object stored = redisTemplate.opsForValue().getAndDelete("casdoor:state:" + state);
        if (!(stored instanceof String)) throw new StatusFailException("登录请求已过期或已使用，请重新登录");
        JSONObject pending = JSONUtil.parseObj((String) stored);
        if (!MessageDigest.isEqual(binding.getBytes(StandardCharsets.UTF_8),
                pending.getStr("binding").getBytes(StandardCharsets.UTF_8)))
            throw new StatusFailException("登录请求与当前浏览器不匹配");
        cookie(response, "", 0);
        String redirectUri = pending.getStr("redirectUri", config.getRedirectUri());
        if (!redirectUri.equals(config.getRedirectUri()) && !redirectUri.equals(config.getDogtiRedirectUri()))
            throw new StatusFailException("认证回调配置已变更，请重新登录");
        JSONObject profile = redirectUri.equals(config.getRedirectUri())
                ? client.authenticate(code, pending.getStr("verifier"))
                : client.authenticate(code, pending.getStr("verifier"), redirectUri);
        String uid = identities.resolve(profile);
        UserRolesVO user = roles.getUserRoles(uid, null);
        if (user == null || user.getStatus() != 0) throw new StatusFailException("OJ 账号不可用");
        sessions.save(new Session().setUid(uid).setIp(IpUtils.getUserIpAddr(request))
                .setUserAgent(request.getHeader("User-Agent")));
        sessions.checkRemoteLogin(uid);
        response.setHeader("Authorization", jwt.generateToken(uid));
        response.setHeader("Access-Control-Expose-Headers", "Authorization");
        UserInfoVO result = new UserInfoVO();
        BeanUtil.copyProperties(user, result, "roles");
        result.setRoleList(user.getRoles().stream().map(Role::getRole).collect(Collectors.toList()));
        return CommonResult.successResponse(result);
    }
    private void requireEnabled() throws StatusFailException {
        if (!config.isEnabled()) throw new StatusFailException("Casdoor 认证未启用");
    }
    private void cookie(HttpServletResponse response, String value, int age) {
        response.addHeader("Set-Cookie", ResponseCookie.from(COOKIE, value).httpOnly(true)
                .secure(config.getRedirectUri().startsWith("https://")).sameSite("Lax")
                .path("/api/auth/casdoor").maxAge(age).build().toString());
    }
    private static String random() {
        byte[] bytes = new byte[32]; RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
