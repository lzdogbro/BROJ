package top.hcode.hoj.utils;

import cn.hutool.crypto.SecureUtil;
import cn.hutool.crypto.digest.BCrypt;

/**
 * 密码工具类。
 * <p>
 * 新密码统一使用 BCrypt 加密；校验时兼容历史 MD5 密码，使老账号无需改密即可继续登录，
 * 并在后续改密/注册时平滑迁移到 BCrypt。
 */
public final class PasswordUtils {

    private static final String BCRYPT_PREFIX = "$2";

    private PasswordUtils() {
    }

    /**
     * 加密明文密码（BCrypt）
     */
    public static String encode(String rawPassword) {
        return BCrypt.hashpw(rawPassword);
    }

    /**
     * 校验明文密码与库中密文是否匹配。
     * <p>
     * 库中密文若为 BCrypt（以 "$2" 开头）走 BCrypt 校验；否则回退到历史 MD5 校验，保证老账号可继续登录。
     */
    public static boolean matches(String rawPassword, String storedHash) {
        if (rawPassword == null || storedHash == null) {
            return false;
        }
        if (storedHash.startsWith(BCRYPT_PREFIX)) {
            try {
                return BCrypt.checkpw(rawPassword, storedHash);
            } catch (Exception e) {
                return false;
            }
        }
        // 兼容历史 MD5 密码
        return SecureUtil.md5(rawPassword).equalsIgnoreCase(storedHash);
    }
}
