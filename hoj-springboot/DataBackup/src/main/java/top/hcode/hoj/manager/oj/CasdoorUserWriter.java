package top.hcode.hoj.manager.oj;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.utils.PasswordUtils;
import top.hcode.hoj.utils.UsernameUtils;

import java.util.UUID;

/**
 * 在 Casdoor 认证中心建号（供批量导入等管理操作使用），返回 Casdoor 用户 id。
 *
 * 策略：
 * - 纯 ASCII 用户名：调 Casdoor 管理接口 /api/add-user（应用凭据）
 * - 中文用户名：直接写 casdoor.user 表（最稳，不依赖镜像是否打了 Unicode 补丁）
 *
 * 建号前会查重；冲突抛「用户名已存在」，由调用方计入失败列表。
 */
@Service
@RequiredArgsConstructor
public class CasdoorUserWriter {

    private final CasdoorProperties config;
    private final CasdoorClient client;
    private final JdbcTemplate jdbcTemplate;

    public String create(String name, String displayName, String password, String email) throws StatusFailException {
        String id = UUID.randomUUID().toString();
        if (UsernameUtils.containsCjk(name)) {
            return createByDatabase(name, displayName, password, id);
        }
        client.addUser(name, displayName, password, email, id);
        return id;
    }

    private String createByDatabase(String name, String displayName, String password, String id)
            throws StatusFailException {
        Integer exists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM casdoor.`user` WHERE owner = ? AND name = ?",
                Integer.class, config.getOrganization(), name);
        if (exists != null && exists > 0) {
            throw new StatusFailException("用户名已存在");
        }
        try {
            jdbcTemplate.update(
                    "INSERT INTO casdoor.`user` (owner, name, id, display_name, type, password, password_type,"
                            + " signup_application, is_admin, created_time, updated_time)"
                            + " VALUES (?, ?, ?, ?, 'normal', ?, 'bcrypt', ?, 0, NOW(), NOW())",
                    config.getOrganization(), name, id, displayName,
                    PasswordUtils.encode(password), config.getApplication());
        } catch (DuplicateKeyException e) {
            throw new StatusFailException("用户名已存在");
        }
        return id;
    }
}
