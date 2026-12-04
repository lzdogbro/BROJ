package top.hcode.hoj.manager.presence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import top.hcode.hoj.common.exception.StatusFailException;
import java.util.*;

@Service
public class PresenceManager {
    private final JdbcTemplate jdbc;
    private final PresenceConnections connections;

    public PresenceManager(JdbcTemplate jdbc, PresenceConnections connections) {
        this.jdbc = jdbc;
        this.connections = connections;
    }

    /** Shared DB locks serialize preferences, invite creation and acceptance across instances. */
    public void lockUsers(String... uids) throws StatusFailException {
        if (Arrays.stream(uids).anyMatch(Objects::isNull)) throw new StatusFailException("用户不存在");
        for (String uid : new TreeSet<>(Arrays.asList(uids))) {
            if (uid == null || jdbc.queryForList(
                    "SELECT uuid FROM user_info WHERE uuid=? FOR UPDATE", String.class, uid).isEmpty()) {
                throw new StatusFailException("用户不存在");
            }
        }
    }

    public Map<String, Object> heartbeat(String uid, String connectionId) throws StatusFailException {
        if (connectionId == null || !connectionId.matches("[A-Za-z0-9_-]{16,80}")) {
            throw new StatusFailException("连接标识不正确");
        }
        connections.heartbeat(uid, connectionId);
        return mine(uid);
    }

    public String preference(String uid) {
        List<String> values = jdbc.queryForList(
                "SELECT preference FROM user_presence_setting WHERE uid=?", String.class, uid);
        return values.isEmpty() ? "online" : values.get(0);
    }

    public Map<String, Object> mine(String uid) throws StatusFailException {
        return Map.of("preference", preference(uid), "status", statuses(List.of(uid)).get(uid),
                "inPk", isBusy(uid));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public Map<String, Object> setPreference(String uid, String preference) throws StatusFailException {
        if (!"online".equals(preference) && !"invisible".equals(preference)) {
            throw new StatusFailException("状态只能设置为在线或隐身");
        }
        lockUsers(uid);
        jdbc.update("INSERT INTO user_presence_setting(uid,preference) VALUES (?,?) " +
                "ON DUPLICATE KEY UPDATE preference=?", uid, preference, preference);
        if ("invisible".equals(preference)) {
            jdbc.update("UPDATE pk_match SET status=6 WHERE status=0 AND (initiator_uid=? OR opponent_uid=?)", uid, uid);
        }
        return mine(uid);
    }

    public boolean isBusy(String uid) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM pk_match WHERE status=1 AND (initiator_uid=? OR opponent_uid=?))",
                Boolean.class, uid, uid));
    }

    public void requireAvailable(String self, String opponent) throws StatusFailException {
        if ("invisible".equals(preference(self))) {
            throw new StatusFailException("切换为在线后可进行约战");
        }
        Map<String, String> states = statuses(List.of(self, opponent));
        if (!"online".equals(states.get(self))) {
            throw new StatusFailException("你当前不可约战，请确认连接正常且没有进行中的对战");
        }
        if (!"online".equals(states.get(opponent))) {
            // Do not reveal whether the opponent is invisible, offline or busy while invisible.
            throw new StatusFailException("对方当前不可邀请");
        }
    }

    public Map<String, String> statuses(List<String> uids) throws StatusFailException {
        if (uids == null || uids.size() > 100 || uids.stream().anyMatch(
                uid -> uid == null || !uid.matches("[A-Za-z0-9_-]{1,32}"))) {
            throw new StatusFailException("每次最多查询100个有效用户ID");
        }
        List<String> ids = new ArrayList<>(new LinkedHashSet<>(uids));
        Map<String, String> result = new LinkedHashMap<>();
        ids.forEach(uid -> result.put(uid, "offline"));
        if (ids.isEmpty()) return result;
        String marks = String.join(",", Collections.nCopies(ids.size(), "?"));
        List<String> visible = jdbc.queryForList("SELECT u.uuid FROM user_info u " +
                "LEFT JOIN user_presence_setting p ON p.uid=u.uuid WHERE u.status=0 " +
                "AND COALESCE(p.preference,'online')='online' AND u.uuid IN (" + marks + ")",
                String.class, ids.toArray());
        List<Object> args = new ArrayList<>(ids);
        args.addAll(ids);
        Set<String> busy = new HashSet<>();
        jdbc.query("SELECT initiator_uid,opponent_uid FROM pk_match WHERE status=1 " +
                "AND (initiator_uid IN (" + marks + ") OR opponent_uid IN (" + marks + "))",
                rs -> { busy.add(rs.getString(1)); busy.add(rs.getString(2)); }, args.toArray());
        for (String uid : visible) {
            if (connections.isOnline(uid)) result.put(uid, busy.contains(uid) ? "busy" : "online");
        }
        return result;
    }
}
