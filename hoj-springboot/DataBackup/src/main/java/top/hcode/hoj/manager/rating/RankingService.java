package top.hcode.hoj.manager.rating;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import top.hcode.hoj.pojo.vo.PkMatchVO;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/** Read-only migration: rebuild a single immutable snapshot from source records, then publish atomically.
 * No writes to judge, pk_match, CF rating, or legacy scores; restart/rejudge is naturally replayable.
 */
@Service
public class RankingService {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate readTransaction;
    private volatile Snapshot cached;
    private static final long CACHE_MILLIS = 60_000;
    private static final String ELIGIBLE = "u.status=0 AND NOT EXISTS (SELECT 1 FROM user_role ur " +
            "JOIN role r ON r.id=ur.role_id WHERE ur.uid=u.uuid AND r.role IN ('root','admin','problem_admin'))";

    public record ProblemRating(long pid, int attempted, int accepted, int score, boolean provisional) {}
    public record Snapshot(long created, LocalDateTime calculatedAt, Map<String, Map<String, Object>> users,
                           Map<Long, ProblemRating> problems, List<Map<String, Object>> problemRank,
                           List<Map<String, Object>> battleRank, LadderReplay.Result ladder) {}

    public RankingService(JdbcTemplate jdbc, PlatformTransactionManager transactionManager) {
        this.jdbc = jdbc;
        readTransaction = new TransactionTemplate(transactionManager);
        readTransaction.setReadOnly(true);
        readTransaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
        readTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public Snapshot snapshot() { return snapshot(false); }

    private synchronized Snapshot snapshot(boolean force) {
        if (!force && cached != null && System.currentTimeMillis() - cached.created < CACHE_MILLIS) return cached;
        Snapshot built = readTransaction.execute(status -> rebuild());
        cached = Objects.requireNonNull(built);
        return built;
    }

    private Snapshot rebuild() {
        Map<String, Map<String, Object>> users = new HashMap<>();
        jdbc.queryForList("SELECT u.uuid AS uid,u.username,u.nickname,u.avatar,u.gender FROM user_info u WHERE " + ELIGIBLE)
                .forEach(u -> users.put((String) u.get("uid"), Collections.unmodifiableMap(u)));
        // A student contributes one sample per problem across languages and entry points.
        List<Map<String, Object>> attempts = jdbc.queryForList("""
                SELECT j.uid,j.pid,MAX(j.status=0) AS accepted FROM judge j
                JOIN problem p ON p.id=j.pid JOIN user_info u ON u.uuid=j.uid
                WHERE p.auth=1 AND p.gid IS NULL AND j.cid=0 AND j.gid IS NULL
                  AND j.status IN (-3,-1,0,1,2,3,8) AND
                """ + ELIGIBLE + """
                  AND NOT EXISTS (SELECT 1 FROM pk_match m WHERE m.problem_id=j.pid
                    AND (m.initiator_uid=j.uid OR m.opponent_uid=j.uid)
                    AND m.start_time IS NOT NULL AND j.submit_time>=m.start_time
                    AND (m.end_time IS NULL OR j.submit_time<=m.end_time))
                GROUP BY j.uid,j.pid
                """);
        Map<Long, int[]> samples = new HashMap<>();
        Map<String, Set<Long>> solved = new HashMap<>();
        for (Map<String, Object> row : attempts) {
            long pid = ((Number) row.get("pid")).longValue();
            int ac = ((Number) row.get("accepted")).intValue();
            int[] sample = samples.computeIfAbsent(pid, k -> new int[2]);
            sample[0]++; sample[1] += ac;
            if (ac == 1) solved.computeIfAbsent((String) row.get("uid"), k -> new HashSet<>()).add(pid);
        }
        Map<Long, ProblemRating> problems = new HashMap<>();
        for (Long pid : jdbc.queryForList("SELECT id FROM problem WHERE auth=1 AND gid IS NULL", Long.class)) {
            int[] sample = samples.getOrDefault(pid, new int[2]);
            problems.put(pid, new ProblemRating(pid, sample[0], sample[1],
                    RatingFormula.problemScore(sample[0], sample[1]), sample[0] < 20));
        }
        List<Map<String, Object>> problemRank = new ArrayList<>();
        solved.forEach((uid, pids) -> {
            if (!users.containsKey(uid)) return;
            List<Integer> points = pids.stream().map(pid -> problems.get(pid).score).sorted(Comparator.reverseOrder()).toList();
            Map<String, Object> row = new HashMap<>(users.get(uid));
            row.put("rating", points.stream().limit(50).mapToInt(Integer::intValue).sum());
            row.put("totalScore", points.stream().mapToLong(Integer::longValue).sum());
            row.put("solvedCount", points.size()); row.put("countedCount", Math.min(50, points.size()));
            problemRank.add(row);
        });
        List<LadderReplay.Match> matches = jdbc.query("""
                SELECT m.*,EXISTS(SELECT 1 FROM judge j WHERE j.status=0
                    AND (j.submit_id=m.initiator_submit_id OR j.submit_id=m.opponent_submit_id)) AS accepted
                FROM pk_match m WHERE m.status IN (2,3,4)
                ORDER BY m.end_time,m.id
                """, (rs, n) -> new LadderReplay.Match(rs.getLong("id"), rs.getString("initiator_uid"),
                rs.getString("opponent_uid"), rs.getInt("status"), rs.getString("winner_uid"), rs.getString("surrender_uid"),
                rs.getTimestamp("start_time") == null ? null : rs.getTimestamp("start_time").toLocalDateTime(),
                rs.getTimestamp("end_time") == null ? null : rs.getTimestamp("end_time").toLocalDateTime(), rs.getBoolean("accepted")));
        LadderReplay.Result ladder = LadderReplay.replay(matches);
        List<Map<String, Object>> battleRank = new ArrayList<>();
        ladder.scores().forEach((uid, score) -> {
            if (!users.containsKey(uid)) return;
            Map<String, Object> row = new HashMap<>(users.get(uid));
            row.put("rating", score); row.put("ratedCount", ladder.counts().get(uid));
            row.put("provisional", ladder.counts().get(uid) < 10);
            battleRank.add(row);
        });
        return new Snapshot(System.currentTimeMillis(), LocalDateTime.now(), Map.copyOf(users), Map.copyOf(problems),
                rank(problemRank), rank(battleRank), ladder);
    }

    private static List<Map<String, Object>> rank(List<Map<String, Object>> rows) {
        rows.sort(Comparator.<Map<String, Object>, BigDecimal>comparing(r -> new BigDecimal(r.get("rating").toString()))
                .reversed().thenComparing(r -> (String) r.get("uid")));
        BigDecimal previous = null;
        int rank = 0;
        for (int i = 0; i < rows.size(); i++) {
            BigDecimal score = new BigDecimal(rows.get(i).get("rating").toString());
            if (previous == null || previous.compareTo(score) != 0) rank = i + 1;
            rows.get(i).put("rank", rank); previous = score;
        }
        return rows.stream().map(Collections::unmodifiableMap).toList();
    }

    public Map<String, Object> rankPage(boolean battle, int current, int limit, String search) {
        Snapshot s = snapshot();
        current = Math.max(1, Math.min(current, 100000)); limit = Math.max(1, Math.min(limit, 100));
        String keyword = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        List<Map<String, Object>> rows = (battle ? s.battleRank : s.problemRank).stream()
                .filter(r -> keyword.isEmpty() || (r.get("username") + " " + r.get("nickname")).toLowerCase(Locale.ROOT).contains(keyword)).toList();
        int start = Math.min(rows.size(), (current - 1) * limit);
        Page<Map<String, Object>> page = new Page<>(current, limit, rows.size());
        page.setRecords(rows.subList(start, Math.min(rows.size(), start + limit)));
        return Map.of("page", page, "calculatedAt", s.calculatedAt, "formulaVersion", RatingFormula.VERSION);
    }

    public BigDecimal ladderScore(String uid) {
        return snapshot().ladder.scores().getOrDefault(uid, RatingFormula.INITIAL);
    }

    public List<LadderReplay.Entry> history(String uid) {
        return snapshot().ladder.ledger().stream().filter(e -> e.uid().equals(uid)).toList();
    }

    public void enrich(PkMatchVO match) {
        if (match == null) return;
        Snapshot s = snapshot();
        if (match.getStatus() >= 2 && match.getStatus() <= 4 && match.getEndTime() != null && match.getStartTime() != null &&
                s.ladder.ledger().stream().noneMatch(e -> e.matchId() == match.getId())) s = snapshot(true);
        match.setInitiatorLadderScore(s.ladder.scores().getOrDefault(match.getInitiatorUid(), RatingFormula.INITIAL));
        match.setOpponentLadderScore(s.ladder.scores().getOrDefault(match.getOpponentUid(), RatingFormula.INITIAL));
        for (LadderReplay.Entry entry : s.ladder.ledger()) {
            if (entry.matchId() != match.getId()) continue;
            if (entry.uid().equals(match.getInitiatorUid())) match.setInitiatorLadder(entry);
            else match.setOpponentLadder(entry);
        }
    }
}
