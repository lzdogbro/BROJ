package top.hcode.hoj.manager.oj;

import cn.hutool.json.JSONUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONArray;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.common.exception.CasdoorUnavailableException;
import top.hcode.hoj.common.exception.StatusFailException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.Base64;
import java.security.SecureRandom;
import java.security.MessageDigest;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class CasdoorClient {
    private static final int USER_PAGE_SIZE = 500;
    private static final int MAX_USER_PAGES = 100;

    private final CasdoorProperties config;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();

    public static String form(Map<String, String> values) {
        return values.entrySet().stream().map(e -> encode(e.getKey()) + "=" + encode(e.getValue()))
                .collect(Collectors.joining("&"));
    }
    private static String encode(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    /** Look up the central login name using a trusted immutable mapping, never an email match. */
    public String usernameForSubject(String subject) throws StatusFailException {
        String basic = Base64.getEncoder().encodeToString((config.getClientId() + ":" + config.getClientSecret())
                .getBytes(StandardCharsets.UTF_8));
        JSONObject response = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/get-user?"
                + form(Map.of("owner", config.getOrganization(), "userId", subject))))
                .header("Authorization", "Basic " + basic).GET().build());
        if (!"ok".equals(response.getStr("status"))) throw new CasdoorUnavailableException();
        JSONObject user = response.getJSONObject("data");
        // 认证中心查不到这条身份：管理员在 Casdoor 里删了人。OJ 副本还在，但已经没有可登录的身份，
        // 文案要说清「已注销」而不是误导成密码错误；对账任务随后会清掉这份残留。
        if (user == null) throw new StatusFailException("该账号已在统一认证中心注销，请联系管理员");
        if (Boolean.TRUE.equals(user.getBool("isForbidden")) || Boolean.TRUE.equals(user.getBool("isDeleted")))
            throw new StatusFailException("该账号已被禁用，请联系管理员");
        if (!subject.equals(user.getStr("id")) || !config.getOrganization().equals(user.getStr("owner"))
                || user.getStr("name", "").isBlank())
            throw new StatusFailException("认证身份与原账号不匹配，请联系管理员");
        return user.getStr("name");
    }

        /**
     * 列出组织内全部用户的不可变 id（subject）。仅用于定期对账：
     * Casdoor 是账号权威，OJ 侧只是登录时惰性复制的副本，需要把「已注销」的副本清掉。
     * 任何异常都向上抛，由调用方跳过本轮，绝不把「中心不可用」当成「账号已删」。
     */
    public Set<String> listUserIds() throws StatusFailException {
        String basic = Base64.getEncoder()
                .encodeToString((config.getClientId() + ":" + config.getClientSecret()).getBytes(StandardCharsets.UTF_8));
        Set<String> ids = new HashSet<>();
        for (int page = 1; page <= MAX_USER_PAGES; page++) {
            JSONObject response = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/get-users?"
                    + form(Map.of("owner", config.getOrganization(),
                            "pageSize", String.valueOf(USER_PAGE_SIZE), "p", String.valueOf(page)))))
                    .header("Authorization", "Basic " + basic).GET().build());
            if (!"ok".equals(response.getStr("status"))) throw new CasdoorUnavailableException();
            JSONArray data = response.getJSONArray("data");
            if (data == null || data.isEmpty()) break;
            for (int i = 0; i < data.size(); i++) {
                JSONObject user = data.getJSONObject(i);
                String id = user == null ? null : user.getStr("id");
                if (id != null && !id.isBlank()) ids.add(id);
            }
            if (data.size() < USER_PAGE_SIZE) break;
        }
        return ids;
    }

    /** Casdoor performs password checks and its MFA/captcha policies; OJ never compares a hash. */
    public JSONObject authenticatePassword(String username, String password) throws StatusFailException {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String verifier = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String challenge;
        try {
            challenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        JSONObject response = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/login?"
                + form(Map.of("clientId", config.getClientId(), "responseType", "code",
                    "redirectUri", config.getRedirectUri(), "scope", "openid profile email", "state", verifier,
                    "code_challenge", challenge, "code_challenge_method", "S256"))))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(JSONUtil.toJsonStr(Map.of("type", "code",
                    "signinMethod", "Password", "application", config.getApplication(),
                    "organization", config.getOrganization(), "username", username, "password", password)))).build());
        if (!"ok".equals(response.getStr("status")))
            throw new StatusFailException(signinError(response.getStr("msg")));
        Object data = response.get("data");
        if (!(data instanceof String code) || !code.matches("[A-Za-z0-9_-]{20,256}")
                || Boolean.TRUE.equals(response.getBool("data3")))
            throw new StatusFailException("账号需要额外验证或修改密码，请先在统一认证中心完成");
        return authenticate((String) data, verifier);
    }

    public JSONObject authenticate(String code, String verifier) throws StatusFailException {
        return authenticate(code, verifier, config.getRedirectUri());
    }

    public JSONObject authenticate(String code, String verifier, String redirectUri) throws StatusFailException {
        JSONObject token = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/login/oauth/access_token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(Map.of("grant_type", "authorization_code",
                    "client_id", config.getClientId(), "client_secret", config.getClientSecret(),
                    "redirect_uri", redirectUri, "code", code, "code_verifier", verifier)))).build());
        String accessToken = token.getStr("access_token");
        if (accessToken == null || accessToken.isBlank()) throw new StatusFailException("认证中心拒绝了授权码");
        JSONObject info = get("/api/userinfo", accessToken);
        if (!config.getIssuer().equals(info.getStr("iss")) || !config.getClientId().equals(info.getStr("aud")))
            throw new StatusFailException("认证中心签发者或应用不匹配");
        JSONObject account = get("/api/get-account", accessToken);
        JSONObject user = account.getJSONObject("data");
        if (!"ok".equals(account.getStr("status")) || user == null
                || !config.getOrganization().equals(user.getStr("owner"))
                || !info.getStr("sub", "").equals(user.getStr("id"))
                || Boolean.TRUE.equals(user.getBool("isForbidden")) || Boolean.TRUE.equals(user.getBool("isDeleted")))
            throw new StatusFailException("认证中心账号不可用或不属于本站组织");
        return info;
    }
    /** Casdoor 建号的结果：区分「已存在」才能让中断的注册流程续跑。 */
    public enum SignupOutcome {
        CREATED, ALREADY_EXISTS
    }

    /**
     * Public self sign-up through Casdoor; no administrator credentials are involved.
     * 返回而不是直接抛「已存在」，由调用方决定：本次新建还是上一次中断留下的半成品。
     */
    public SignupOutcome signup(String username, String displayName, String password) throws StatusFailException {
        JSONObject body = new JSONObject();
        body.set("application", config.getApplication());
        body.set("organization", config.getOrganization());
        body.set("username", username);
        body.set("name", displayName);
        body.set("password", password);
        JSONObject response = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/signup"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build());
        if ("ok".equals(response.getStr("status"))) {
            return SignupOutcome.CREATED;
        }
        String msg = response.getStr("msg", "").toLowerCase();
        if (msg.contains("already exists") || msg.contains("exist")) {
            return SignupOutcome.ALREADY_EXISTS;
        }
        throw new StatusFailException(signupError(response.getStr("msg")));
    }

    /**
     * 管理员视角建号（批量导入用）。中文名会被 Casdoor 拒绝，调用方需先判断
     * UsernameUtils.containsCjk 并走直写库。
     */
    public void addUser(String name, String displayName, String password, String email, String id)
            throws StatusFailException {
        JSONObject body = new JSONObject();
        body.set("owner", config.getOrganization());
        body.set("name", name);
        body.set("displayName", displayName == null || displayName.isBlank() ? name : displayName);
        body.set("password", password);
        body.set("type", "normal");
        body.set("id", id);
        if (email != null && !email.isBlank()) body.set("email", email);
        String basic = Base64.getEncoder()
                .encodeToString((config.getClientId() + ":" + config.getClientSecret()).getBytes(StandardCharsets.UTF_8));
        JSONObject response = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/add-user"))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build());
        if (!"ok".equals(response.getStr("status"))) {
            String msg = response.getStr("msg", "").toLowerCase();
            if (msg.contains("already exists") || msg.contains("exist")) {
                throw new StatusFailException("用户名已存在");
            }
            if (msg.contains("password")) {
                throw new StatusFailException("密码不符合要求（至少 8 位，不能含空格）");
            }
            if (msg.contains("username")) {
                throw new StatusFailException("用户名格式不被认证中心接受");
            }
            throw new StatusFailException("认证中心建号失败，请稍后重试");
        }
    }

    /** 把 Casdoor 的登录失败原话翻译成用户看得懂、能据此行动的中文。 */
    private static String signinError(String message) {
        String msg = message == null ? "" : message.toLowerCase();
        if (msg.contains("too many times") || msg.contains("please wait"))
            return "登录失败次数过多，账号已临时锁定，请 15 分钟后再试";
        if (msg.contains("remaining chances") || msg.contains("is incorrect")) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+) remaining chances").matcher(msg);
            return m.find() ? "用户名或密码错误，再错 " + m.group(1) + " 次将临时锁定 15 分钟" : "用户名或密码错误";
        }
        if (msg.contains("doesn't exist") || msg.contains("not found")) return "用户名或密码错误";
        return "用户名或密码错误，或认证中心要求额外验证；请检查账号状态";
    }

    private static String signupError(String message) {
        String msg = message == null ? "" : message.toLowerCase();
        if (msg.contains("password")) return "密码不符合要求（至少 8 位，且不能包含空格）";
        if (msg.contains("does not allow") || msg.contains("sign up") || msg.contains("signup")) return "本站暂未开放注册";
        return "注册失败，请稍后重试";
    }

    /**
     * Reset the password of a user inside this application's organization.
     * Authentication uses the application's own client credentials, which Casdoor scopes to broj.
     */
    public void resetPassword(String username, String newPassword) throws StatusFailException {
        String basic = Base64.getEncoder().encodeToString((config.getClientId() + ":" + config.getClientSecret())
                .getBytes(StandardCharsets.UTF_8));
        JSONObject response = send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + "/api/set-password"))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(Map.of(
                        "userOwner", config.getOrganization(),
                        "userName", username,
                        "newPassword", newPassword)))).build());
        if (!"ok".equals(response.getStr("status"))) throw new StatusFailException("修改密码失败，请稍后重试");
    }

    private JSONObject get(String path, String token) throws StatusFailException {
        return send(HttpRequest.newBuilder(URI.create(config.getEndpoint() + path))
                .header("Authorization", "Bearer " + token).GET().build());
    }
    private JSONObject send(HttpRequest request) throws StatusFailException {
        try {
            HttpRequest timed = HttpRequest.newBuilder(request, (k, v) -> true).timeout(Duration.ofSeconds(10)).build();
            HttpResponse<String> response = http.send(timed, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) throw new IllegalStateException();
            return JSONUtil.parseObj(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new StatusFailException("认证请求被中断，请重试");
        } catch (Exception e) {
            // Never expose upstream bodies, credentials, or access tokens in logs/errors.
            // 区分「中心不可用」与「中心拒绝」：前者绝不能被当成账号被禁而把用户踢下线。
            throw new CasdoorUnavailableException();
        }
    }
}
