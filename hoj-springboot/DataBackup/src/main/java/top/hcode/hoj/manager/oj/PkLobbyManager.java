package top.hcode.hoj.manager.oj;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.manager.presence.PresenceConnections;
import top.hcode.hoj.manager.presence.PresenceManager;
import java.util.*;

@Service
public class PkLobbyManager {
    private final JdbcTemplate jdbc;
    private final PresenceConnections connections;
    private final PresenceManager presence;

    public PkLobbyManager(JdbcTemplate jdbc, PresenceConnections connections, PresenceManager presence) {
        this.jdbc = jdbc;
        this.connections = connections;
        this.presence = presence;
    }

    public Page<Map<String, Object>> users(String self, String keyword, boolean onlineOnly, int current, int limit)
            throws StatusFailException {
        current = Math.max(1, Math.min(current, 100000));
        limit = Math.max(1, Math.min(limit, 50));
        Page<Map<String, Object>> page = new Page<>(current, limit);
        String where = " WHERE u.status=0 AND u.uuid<>?";
        List<Object> args = new ArrayList<>(List.of(self));
        String search = normalize(keyword);
        if (!search.isEmpty()) {
            where += " AND (u.username LIKE ? OR u.nickname LIKE ?)";
            args.add("%" + search + "%"); args.add("%" + search + "%");
        }
        if (onlineOnly) {
            Set<String> online = connections.onlineUids();
            if (online.isEmpty()) return page;
            where += " AND u.uuid IN (" + String.join(",", Collections.nCopies(online.size(), "?")) + ")" +
                    " AND NOT EXISTS(SELECT 1 FROM user_presence_setting p WHERE p.uid=u.uuid AND p.preference='invisible')" +
                    " AND NOT EXISTS(SELECT 1 FROM pk_match m WHERE m.status=1 AND (m.initiator_uid=u.uuid OR m.opponent_uid=u.uuid))";
            args.addAll(online);
        }
        page.setTotal(jdbc.queryForObject("SELECT COUNT(*) FROM user_info u" + where, Long.class, args.toArray()));
        List<Object> pagedArgs = new ArrayList<>(args);
        pagedArgs.add(limit); pagedArgs.add((current - 1) * limit);
        List<Map<String, Object>> users = jdbc.queryForList(
                "SELECT u.uuid AS uid,u.username,u.nickname,u.avatar,u.gender FROM user_info u" + where +
                " ORDER BY u.username,u.uuid LIMIT ? OFFSET ?", pagedArgs.toArray());
        Map<String, String> states = presence.statuses(users.stream().map(u -> (String) u.get("uid")).toList());
        users.forEach(u -> u.put("presence", states.get(u.get("uid"))));
        return page.setRecords(users);
    }

    public List<Map<String, Object>> problems(String keyword) throws StatusFailException {
        String search = "%" + normalize(keyword) + "%";
        return jdbc.queryForList("SELECT problem_id AS problemId,title,difficulty FROM problem " +
                "WHERE auth=1 AND gid IS NULL AND (problem_id LIKE ? OR title LIKE ?) ORDER BY id DESC LIMIT 20", search, search);
    }

    /** A null display ID explicitly means random selection. Only public, non-team problems can be challenged. */
    public String chooseProblem(String displayId, String self, String opponent) throws StatusFailException {
        List<String> candidates;
        if (displayId == null) {
            candidates = jdbc.queryForList("SELECT p.problem_id FROM problem p WHERE p.auth=1 AND p.gid IS NULL " +
                    "AND NOT EXISTS(SELECT 1 FROM user_acproblem a WHERE a.pid=p.id AND a.uid IN (?,?)) " +
                    "AND NOT EXISTS(SELECT 1 FROM judge j WHERE j.pid=p.id AND j.status=0 AND j.uid IN (?,?)) " +
                    "ORDER BY RAND() LIMIT 1", String.class, self, opponent, self, opponent);
        } else {
            candidates = jdbc.queryForList("SELECT problem_id FROM problem WHERE auth=1 AND gid IS NULL AND problem_id=?",
                    String.class, normalize(displayId));
        }
        if (candidates.isEmpty()) throw new StatusFailException(displayId == null ?
                "暂时没有双方均未AC的公开题目，请尝试自选题目" : "题目不存在或不是可约战的公开题目");
        return candidates.get(0);
    }

    private String normalize(String value) throws StatusFailException {
        String normalized = value == null ? "" : value.trim();
        if (normalized.length() > 100) throw new StatusFailException("搜索内容不能超过100个字符");
        return normalized;
    }
}
