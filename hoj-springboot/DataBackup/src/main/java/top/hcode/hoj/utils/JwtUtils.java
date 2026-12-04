package top.hcode.hoj.utils;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import top.hcode.hoj.shiro.ShiroConstant;

import jakarta.annotation.PostConstruct;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Date;


@Slf4j(topic = "hoj")
@Data
@Component
@ConfigurationProperties(prefix = "hoj.jwt")
public class JwtUtils {

    @Autowired
    private top.hcode.hoj.config.CasdoorProperties casdoor;

    private String secret;

    private long expire;

    private String header;

    private long checkRefreshExpire;

    @Autowired
    private RedisUtils redisUtils;

    /**
     * 用配置的 secret 构造 HMAC-SHA512 密钥（与 jjwt 0.9.1 的字符串签名行为一致）
     */
    private SecretKey getKey() {
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA512");
    }

    /**
     * 启动时检查 JWT 密钥是否为已知弱默认值，避免使用公开默认密钥导致 token 可被伪造
     */
    @PostConstruct
    public void validateSecret() {
        if (secret == null || secret.isBlank()
                || "default".equals(secret)
                || "hoj-secret-init".equals(secret)
                || "hoj123456".equals(secret)) {
            log.error("===================================================================");
            log.error("JWT secret 仍为弱默认值，存在 token 被伪造的风险！请设置环境变量 JWT_TOKEN_SECRET 为强随机密钥。");
            log.error("===================================================================");
        }
    }

    /**
     * 生成jwt token
     */
    public String generateToken(String userId) {
        Date nowDate = new Date();
        //过期时间
        Date expireDate = new Date(nowDate.getTime() + expire * 1000);

        String token = Jwts.builder()
                .header().add("type", "JWT").and()
                .subject(userId)
                .claim("auth_source", casdoor.isEnabled() ? "casdoor" : "local")
                .issuedAt(nowDate)
                .expiration(expireDate)
                .signWith(getKey())
                .compact();
        redisUtils.set(ShiroConstant.SHIRO_TOKEN_KEY + userId, token, expire);
        redisUtils.set(ShiroConstant.SHIRO_TOKEN_REFRESH + userId, "1", checkRefreshExpire);
        return token;
    }

    /**
     * 生成微信登录态的 jwt token（subject = openid，Redis 前缀与平台隔离）
     */
    public String generateWechatToken(String openid) {
        Date nowDate = new Date();
        Date expireDate = new Date(nowDate.getTime() + expire * 1000);

        String token = Jwts.builder()
                .header().add("type", "JWT").and()
                .subject(openid)
                .claim("auth_source", "wechat")
                .issuedAt(nowDate)
                .expiration(expireDate)
                .signWith(getKey())
                .compact();
        redisUtils.set(ShiroConstant.WECHAT_TOKEN_KEY + openid, token, expire);
        return token;
    }

    public boolean hasWechatToken(String openid) {
        return redisUtils.hasKey(ShiroConstant.WECHAT_TOKEN_KEY + openid);
    }

    public void cleanWechatToken(String openid) {
        redisUtils.del(ShiroConstant.WECHAT_TOKEN_KEY + openid);
    }

    public Claims getClaimByToken(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(getKey())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            // Wechat credentials are a separate parent identity domain.
            Object source = claims.get("auth_source");
            if (casdoor.isEnabled() && !"casdoor".equals(source) && !"wechat".equals(source)) return null;
            if (!casdoor.isEnabled() && "casdoor".equals(source)) return null;
            return claims;
        } catch (Exception e) {
            log.debug("validate is token error ", e);
            return null;
        }
    }

    public void cleanToken(String uid) {
        redisUtils.del(ShiroConstant.SHIRO_TOKEN_KEY + uid, ShiroConstant.SHIRO_TOKEN_REFRESH + uid, "presence:connections:" + uid);
    }

    public boolean hasToken(String uid) {
        return redisUtils.hasKey(ShiroConstant.SHIRO_TOKEN_KEY + uid);
    }

    /**
     * token是否过期
     *
     * @return true：过期
     */
    public boolean isTokenExpired(Date expiration) {
        return expiration.before(new Date());
    }


}
