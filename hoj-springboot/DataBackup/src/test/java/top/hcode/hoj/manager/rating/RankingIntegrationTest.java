package top.hcode.hoj.manager.rating;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import top.hcode.hoj.pojo.vo.PkMatchVO;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Dedicated disposable DB only. Never point this fixture at application data. */
@EnabledIfEnvironmentVariable(named = "RATING_INTEGRATION", matches = "true")
class RankingIntegrationTest {
    JdbcTemplate jdbc;
    RankingService service;

    @BeforeEach void setup() {
        int port = Integer.parseInt(System.getenv("RATING_TEST_MYSQL_PORT"));
        var ds = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + port +
                "/rating_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai", "root", "");
        jdbc = new JdbcTemplate(ds);
        for (String table : List.of("judge", "pk_match", "problem", "user_role", "role", "user_info")) jdbc.execute("DROP TABLE IF EXISTS " + table);
        jdbc.execute("CREATE TABLE user_info(uuid varchar(32) PRIMARY KEY,username varchar(100),nickname varchar(100),avatar varchar(100),gender varchar(20),status int DEFAULT 0)");
        jdbc.execute("CREATE TABLE role(id bigint PRIMARY KEY,role varchar(50))");
        jdbc.execute("CREATE TABLE user_role(uid varchar(32),role_id bigint)");
        jdbc.execute("CREATE TABLE problem(id bigint PRIMARY KEY,auth int DEFAULT 1,gid bigint,type int DEFAULT 0)");
        jdbc.execute("CREATE TABLE judge(submit_id bigint PRIMARY KEY AUTO_INCREMENT,uid varchar(32),pid bigint,status int,cid bigint DEFAULT 0,gid bigint,submit_time datetime DEFAULT '2026-09-01 12:00:00')");
        jdbc.execute("CREATE TABLE pk_match(id bigint PRIMARY KEY,problem_id bigint,initiator_uid varchar(32),opponent_uid varchar(32),status int,winner_uid varchar(32),surrender_uid varchar(32),initiator_submit_id bigint,opponent_submit_id bigint,start_time datetime,end_time datetime)");
        service = new RankingService(jdbc, new DataSourceTransactionManager(ds));
        for (int i = 0; i < 22; i++) jdbc.update("INSERT INTO user_info(uuid,username) VALUES(?,?)", "u" + i, "user" + i);
        jdbc.update("INSERT INTO role VALUES(1,'admin')");
        jdbc.update("INSERT INTO user_role VALUES('u21',1)");
        jdbc.update("UPDATE user_info SET status=1 WHERE uuid='u20'");
        for (int i = 1; i <= 55; i++) jdbc.update("INSERT INTO problem(id,type) VALUES(?,?)", i, i % 2);
    }

    @Test void deduplicatesACMOIExcludesInvalidSamplesAndCapsTop50() {
        for (int i = 1; i <= 55; i++) jdbc.update("INSERT INTO judge(uid,pid,status) VALUES('u0',?,0)", i);
        for (int i = 0; i < 30; i++) jdbc.update("INSERT INTO judge(uid,pid,status) VALUES('u0',1,0)");
        for (int i = 1; i < 20; i++) jdbc.update("INSERT INTO judge(uid,pid,status) VALUES(?,1,-1)", "u" + i);
        jdbc.update("INSERT INTO judge(uid,pid,status) VALUES('u20',1,-1),('u21',1,-1),('u1',2,8),('u2',2,-2),('u3',2,4),('u4',2,5)");
        jdbc.update("INSERT INTO judge(uid,pid,status,cid) VALUES('u5',2,0,123)");
        jdbc.update("INSERT INTO judge(uid,pid,status,gid) VALUES('u6',2,0,123)");
        var snap = service.snapshot();
        assertEquals(20, snap.problems().get(1L).attempted());
        assertEquals(1, snap.problems().get(1L).accepted());
        assertEquals(2, snap.problems().get(2L).attempted());
        assertEquals(100, snap.problems().get(55L).score());
        var row = snap.problemRank().getFirst();
        assertEquals(55, row.get("solvedCount"));
        assertEquals(50, row.get("countedCount"));
        assertEquals(4900 + RatingFormula.problemScore(20, 1), row.get("rating"));
        assertEquals(1, snap.problemRank().size());
        long before = jdbc.queryForObject("SELECT COUNT(*) FROM judge", Long.class);
        assertSame(snap, service.snapshot());
        assertEquals(before, jdbc.queryForObject("SELECT COUNT(*) FROM judge", Long.class));
        // Rejudge revokes the only AC for problem 1 on the next complete snapshot.
        jdbc.update("UPDATE judge SET status=-1 WHERE pid=1 AND uid='u0'");
        ReflectionTestUtils.setField(service, "cached", null);
        assertEquals(5000, service.snapshot().problemRank().getFirst().get("rating"));
    }

    @Test void sourceReplayFeedsHistoryLiveScoresAndTiedRanksWithoutLegacyTables() {
        jdbc.update("INSERT INTO judge(submit_id,uid,pid,status,submit_time) VALUES(100,'u0',1,0,'2026-09-20 10:10:00')");
        jdbc.update("INSERT INTO pk_match VALUES(1,1,'u0','u1',2,'u0',NULL,100,NULL,'2026-09-20 10:00:00','2026-09-20 10:10:00')");
        jdbc.update("INSERT INTO judge(submit_id,uid,pid,status,submit_time) VALUES(101,'u2',2,0,'2026-09-20 10:10:00')");
        jdbc.update("INSERT INTO pk_match VALUES(2,2,'u2','u3',2,'u2',NULL,101,NULL,'2026-09-20 10:00:00','2026-09-20 10:10:00')");
        var snap = service.snapshot();
        assertTrue(snap.problemRank().isEmpty()); // PK submissions do not inflate practice points.
        assertEquals(new BigDecimal("2018"), service.ladderScore("u0"));
        assertEquals(RatingFormula.INITIAL, service.ladderScore("u4"));
        assertEquals(List.of(1, 1, 3, 3), snap.battleRank().stream().map(r -> r.get("rank")).toList());
        PkMatchVO match = new PkMatchVO(); match.setId(1L); match.setStatus(2);
        match.setInitiatorUid("u0"); match.setOpponentUid("u1");
        service.enrich(match);
        assertEquals(service.history("u0").getFirst(), match.getInitiatorLadder());
        assertEquals(service.ladderScore("u0"), match.getInitiatorLadderScore());
        ReflectionTestUtils.setField(service, "cached", null);
        assertEquals(snap.ladder(), service.snapshot().ladder());
        assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM pk_match", Integer.class));
    }
}
