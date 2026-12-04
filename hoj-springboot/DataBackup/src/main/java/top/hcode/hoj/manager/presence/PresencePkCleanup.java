package top.hcode.hoj.manager.presence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import top.hcode.hoj.manager.oj.PkManager;
import lombok.extern.slf4j.Slf4j;

/** End abandoned matches so closing both browsers cannot leave players permanently busy. */
@Component
@Slf4j
public class PresencePkCleanup {
    private final JdbcTemplate jdbc;
    private final PkManager pk;
    public PresencePkCleanup(JdbcTemplate jdbc, PkManager pk) { this.jdbc = jdbc; this.pk = pk; }

    @Scheduled(fixedDelay = 30000, initialDelay = 30000)
    public void cleanup() {
        for (Long id : jdbc.queryForList("SELECT id FROM pk_match WHERE status=1 " +
                "AND start_time <= DATE_SUB(NOW(), INTERVAL 20 MINUTE) ORDER BY id LIMIT 100", Long.class)) {
            try { pk.finishExpiredMatch(id); }
            catch (Exception e) { log.warn("Unable to finalize expired PK {}", id, e); }
        }
        jdbc.update("UPDATE pk_match SET status=7 WHERE status=0 AND gmt_create <= DATE_SUB(NOW(), INTERVAL 60 SECOND)");
    }
}
