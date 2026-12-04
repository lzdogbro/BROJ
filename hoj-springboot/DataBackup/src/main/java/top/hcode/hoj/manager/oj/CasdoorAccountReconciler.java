package top.hcode.hoj.manager.oj;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import top.hcode.hoj.config.CasdoorProperties;
import top.hcode.hoj.dao.user.SessionEntityService;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.dao.user.UserRecordEntityService;
import top.hcode.hoj.dao.user.UserRoleEntityService;
import top.hcode.hoj.mapper.CasdoorIdentityMapper;
import top.hcode.hoj.pojo.entity.user.Session;
import top.hcode.hoj.pojo.entity.user.UserRecord;
import top.hcode.hoj.pojo.entity.user.UserRole;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 定期对账：Casdoor 是账号权威，OJ 侧账号只是登录时惰性创建的副本。
 * 管理员直接在 Casdoor 删人不会通知 OJ，副本会一直挂着、占住用户名，
 * 因此每小时比对一次，把「认证中心已注销」的 OJ 账号清理掉。
 *
 * 安全措施：
 * 1. 取不到 Casdoor 用户列表（网络/鉴权异常）→ 跳过本轮；
 * 2. Casdoor 返回空列表 → 跳过本轮（避免中心异常导致全站被清）；
 * 3. 待删数量超过存活用户数 → 只告警不删（异常阈值）；
 * 4. 删除前把五张表的原始行导出成 SQL，备份失败则中止；
 * 5. 删除顺序保证「映射最后删」：中途失败时下轮仍能重新发现并补删。
 * 提交记录（judge 等）保留，不删。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CasdoorAccountReconciler {

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final String BACKUP_DIR = System.getProperty("hoj.reconcile.backup-dir",
            "/hoj/log/backend/reconcile");
    private static final List<String> TABLES = List.of("user_info", "user_role", "user_record", "casdoor_identity",
            "session");

    private final CasdoorProperties config;
    private final CasdoorClient client;
    private final CasdoorIdentityMapper identities;
    private final UserRoleEntityService roles;
    private final UserRecordEntityService records;
    private final SessionEntityService sessions;
    private final UserInfoEntityService users;
    private final JdbcTemplate jdbc;

    @Scheduled(cron = "0 17 * * * *")
    public void reconcile() {
        if (!config.isEnabled()) return;
        Set<String> alive;
        try {
            alive = client.listUserIds();
        } catch (Exception e) {
            log.warn("[reconcile] 取不到 Casdoor 用户列表，跳过本轮对账：{}", e.getMessage());
            return;
        }
        if (alive.isEmpty()) {
            log.warn("[reconcile] Casdoor 返回空用户列表，跳过本轮对账（避免误删）");
            return;
        }
        List<String> orphanUids = new ArrayList<>();
        for (Map<String, Object> mapping : identities.listMappingsByIssuer(config.getIssuer())) {
            Object subject = mapping.get("subject");
            Object uid = mapping.get("uid");
            if (subject == null || uid == null) continue;
            if (!alive.contains(subject.toString())) orphanUids.add(uid.toString());
        }
        log.info("[reconcile] 对账完成：Casdoor 存活 {} 个身份，无需要清理的副本", alive.size());
        if (orphanUids.isEmpty()) return;
        if (orphanUids.size() > Math.max(5, alive.size())) {
            log.error("[reconcile] 待清理 {} 个账号，超过存活用户数 {}，疑似异常，暂停本轮",
                    orphanUids.size(), alive.size());
            return;
        }
        String backup;
        try {
            backup = backup(orphanUids);
        } catch (Exception e) {
            log.error("[reconcile] 备份失败，暂停删除：{}", e.getMessage(), e);
            return;
        }
        List<String> names = jdbc.queryForList(
                "SELECT username FROM user_info WHERE uuid IN (" + placeholders(orphanUids.size()) + ")",
                String.class, orphanUids.toArray());
        for (String uid : orphanUids) {
            roles.remove(new QueryWrapper<UserRole>().eq("uid", uid));
            records.remove(new QueryWrapper<UserRecord>().eq("uid", uid));
            sessions.remove(new QueryWrapper<Session>().eq("uid", uid));
        }
        for (String uid : orphanUids) {
            users.removeById(uid);
        }
        for (String uid : orphanUids) {
            identities.deleteByUid(uid);
        }
        log.warn("[reconcile] 已清理 {} 个在认证中心注销的 OJ 账号：{}；备份 {}", orphanUids.size(), names, backup);
    }

    /** 把待删账号的原始行导出成可回放的 SQL；写不进备份就不删。 */
    private String backup(List<String> uids) throws Exception {
        Path dir = Paths.get(BACKUP_DIR);
        Files.createDirectories(dir);
        Path file = dir.resolve("casdoor-reconcile-" + LocalDateTime.now().format(STAMP) + ".sql");
        StringBuilder sql = new StringBuilder("# 对账清理前备份 " + LocalDateTime.now() + "\nSET NAMES utf8mb4;\n");
        for (String table : TABLES) {
            String column = "user_info".equals(table) ? "uuid" : "uid";
            List<Map<String, Object>> rows = jdbc.queryForList(
                    "SELECT * FROM " + table + " WHERE " + column + " IN (" + placeholders(uids.size()) + ")",
                    uids.toArray());
            for (Map<String, Object> row : rows) {
                sql.append("INSERT INTO ").append(table).append(" (")
                        .append(String.join(",", row.keySet())).append(") VALUES (")
                        .append(row.values().stream().map(this::literal).collect(Collectors.joining(",")))
                        .append(");\n");
            }
        }
        Files.writeString(file, sql.toString(), StandardCharsets.UTF_8);
        return file.toString();
    }

    private String literal(Object value) {
        if (value == null) return "NULL";
        if (value instanceof Number) return value.toString();
        if (value instanceof Boolean) return ((Boolean) value) ? "1" : "0";
        return "'" + value.toString().replace("\\", "\\\\").replace("'", "''") + "'";
    }

    private static String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }
}
