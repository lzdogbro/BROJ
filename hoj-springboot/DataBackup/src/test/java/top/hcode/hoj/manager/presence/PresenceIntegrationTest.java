package top.hcode.hoj.manager.presence;

import com.baomidou.mybatisplus.extension.spring.MybatisSqlSessionFactoryBean;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.redis.connection.jedis.JedisConnectionFactory;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import top.hcode.hoj.common.exception.StatusFailException;
import top.hcode.hoj.dao.pk.impl.PkMatchEntityServiceImpl;
import top.hcode.hoj.manager.oj.PkManager;
import top.hcode.hoj.mapper.PkMatchMapper;
import top.hcode.hoj.shiro.AccountProfile;
import top.hcode.hoj.shiro.ShiroConstant;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Opt-in integration test. Only run against disposable localhost presence_test containers. */
@EnabledIfEnvironmentVariable(named = "PRESENCE_INTEGRATION", matches = "true")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PresenceIntegrationTest {
    JdbcTemplate jdbc;
    JedisConnectionFactory redisFactory;
    StringRedisTemplate redis;
    PresenceConnections connections;
    PresenceManager presence;
    PkManager pk;
    TransactionTemplate transaction;
    PkMatchEntityServiceImpl matches;
    top.hcode.hoj.manager.oj.PkLobbyManager lobby;

    @BeforeAll void setup() throws Exception {
        int mysqlPort = Integer.parseInt(System.getenv("PRESENCE_TEST_MYSQL_PORT"));
        int redisPort = Integer.parseInt(System.getenv("PRESENCE_TEST_REDIS_PORT"));
        var ds = new DriverManagerDataSource("jdbc:mysql://127.0.0.1:" + mysqlPort +
                "/presence_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC", "root", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE IF NOT EXISTS user_info(uuid varchar(32) PRIMARY KEY, status int DEFAULT 0, " +
                "username varchar(32), nickname varchar(32), avatar varchar(255), gender varchar(16)) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS user_record(uid varchar(32) PRIMARY KEY, pk_score int DEFAULT 0) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS problem(id bigint PRIMARY KEY, problem_id varchar(32), title varchar(32), auth int DEFAULT 1, gid bigint, difficulty int DEFAULT 0) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS pk_match(id bigint PRIMARY KEY AUTO_INCREMENT, problem_id bigint," +
                "initiator_uid varchar(32), opponent_uid varchar(32), status int, winner_uid varchar(32), " +
                "initiator_submit_id bigint, opponent_submit_id bigint, start_time datetime(3), end_time datetime(3)," +
                "surrender_uid varchar(32), gmt_create datetime(3), gmt_modified datetime(3)) ENGINE=InnoDB");
        jdbc.execute("CREATE TABLE IF NOT EXISTS user_acproblem(uid varchar(32), pid bigint)");
        jdbc.execute("CREATE TABLE IF NOT EXISTS judge(uid varchar(32), pid bigint, status int)");
        // Verify the actual migration twice, not a test-only substitute.
        String migration = Files.readString(Path.of("../../sqlAndsetting/hoj-presence-update.sql"));
        jdbc.execute(migration);
        jdbc.execute(migration);
        redisFactory = new JedisConnectionFactory(new RedisStandaloneConfiguration("127.0.0.1", redisPort));
        redisFactory.afterPropertiesSet();
        redisFactory.start();
        redis = new StringRedisTemplate(redisFactory);
        connections = new PresenceConnections(redisFactory);
        presence = new PresenceManager(jdbc, connections);
        lobby = new top.hcode.hoj.manager.oj.PkLobbyManager(jdbc, connections, presence);
        transaction = new TransactionTemplate(new DataSourceTransactionManager(ds));
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        var factory = new MybatisSqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setMapperLocations(new FileSystemResource("src/main/java/top/hcode/hoj/mapper/xml/PkMatchMapper.xml"));
        var session = new SqlSessionTemplate(factory.getObject());
        matches = new PkMatchEntityServiceImpl();
        ReflectionTestUtils.setField(matches, "baseMapper", session.getMapper(PkMatchMapper.class));
        ReflectionTestUtils.setField(matches, "pkMatchMapper", session.getMapper(PkMatchMapper.class));
        pk = new PkManager();
        ReflectionTestUtils.setField(pk, "pkMatchEntityService", matches);
        ReflectionTestUtils.setField(pk, "presenceManager", presence);
        ReflectionTestUtils.setField(pk, "lobbyManager", lobby);
        ReflectionTestUtils.setField(pk, "sqlSessionTemplate", session);
    }

    @BeforeEach void seed() {
        // This database exists exclusively in the disposable test container.
        jdbc.update("DELETE FROM pk_match");
        jdbc.update("DELETE FROM user_presence_setting");
        jdbc.update("DELETE FROM user_info");
        jdbc.update("DELETE FROM user_record");
        jdbc.update("DELETE FROM problem");
        jdbc.update("DELETE FROM user_acproblem");
        jdbc.update("DELETE FROM judge");
        jdbc.update("INSERT INTO problem(id,problem_id,title) VALUES(1,'P1','Test')");
        for (String uid : List.of("a", "b", "c")) {
            jdbc.update("INSERT INTO user_info(uuid,username) VALUES(?,?)", uid, uid);
            jdbc.update("INSERT INTO user_record(uid) VALUES(?)", uid);
            redis.opsForValue().set(ShiroConstant.SHIRO_TOKEN_KEY + uid, "test-session");
            connections.clear(uid);
            connections.heartbeat(uid, "connection_123456");
        }
    }

    @AfterAll void cleanup() { if (redisFactory != null) redisFactory.destroy(); }

    @Test void redisLeasesHandleMultipleTabsExpiryAndLogout() throws Exception {
        connections.heartbeat("a", "other_tab_123456");
        assertEquals(2L, redis.opsForZSet().size("presence:connections:a"));
        redis.opsForZSet().remove("presence:connections:a", "connection_123456");
        assertTrue(connections.isOnline("a"));
        long ttl = redis.getExpire("presence:connections:a", TimeUnit.MILLISECONDS);
        assertTrue(ttl > 80000 && ttl <= 90000);
        redis.expire("presence:connections:a", java.time.Duration.ofMillis(1));
        Thread.sleep(10);
        assertFalse(connections.isOnline("a"));
        connections.heartbeat("a", "other_tab_123456");
        redis.delete(ShiroConstant.SHIRO_TOKEN_KEY + "a");
        assertFalse(connections.isOnline("a"), "late heartbeat after logout must not restore online");
    }

    @Test void invisibleMasksBusyAndSurvivesOtherDeviceHeartbeat() throws Exception {
        jdbc.update("INSERT INTO pk_match(problem_id,initiator_uid,opponent_uid,status,gmt_create,start_time) VALUES(1,'a','b',1,NOW(3),NOW(3))");
        assertEquals("busy", presence.statuses(List.of("a")).get("a"));
        transaction.executeWithoutResult(s -> {
            try { presence.setPreference("a", "invisible"); }
            catch (Exception e) { throw new RuntimeException(e); }
        });
        presence.heartbeat("a", "another_device_12345");
        assertEquals("offline", presence.statuses(List.of("a")).get("a"));
        assertEquals("invisible", presence.mine("a").get("preference"));
        assertEquals(1, jdbc.queryForObject("SELECT status FROM pk_match LIMIT 1", Integer.class));
    }

    @Test void concurrentAcceptsStartOnlyOneMatch() throws Exception {
        jdbc.update("INSERT INTO pk_match(id,problem_id,initiator_uid,opponent_uid,status,gmt_create) VALUES(10,1,'a','b',0,NOW(3)),(11,1,'a','c',0,NOW(3))");
        var concurrentMatches = spy(matches);
        var bothRead = new CyclicBarrier(2);
        var initialRead = ThreadLocal.withInitial(() -> true);
        doAnswer(call -> {
            Object result = call.callRealMethod();
            if (initialRead.get()) {
                initialRead.set(false);
                bothRead.await(5, TimeUnit.SECONDS);
            }
            return result;
        }).when(concurrentMatches).getById(org.mockito.ArgumentMatchers.any(java.io.Serializable.class));
        ReflectionTestUtils.setField(pk, "pkMatchEntityService", concurrentMatches);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CountDownLatch(1);
            Future<Boolean> first = executor.submit(() -> { start.await(); return accept(10L, "b"); });
            Future<Boolean> second = executor.submit(() -> { start.await(); return accept(11L, "c"); });
            start.countDown();
            boolean one = first.get(10, TimeUnit.SECONDS), two = second.get(10, TimeUnit.SECONDS);
            assertNotEquals(one, two, "exactly one acceptance should succeed");
        }
        ReflectionTestUtils.setField(pk, "pkMatchEntityService", matches);
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM pk_match WHERE status=1", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM pk_match WHERE status=0", Integer.class));
    }

    @Test void expiredOrInvisibleInvitesCannotStartMatches() throws Exception {
        jdbc.update("INSERT INTO pk_match(id,problem_id,initiator_uid,opponent_uid,status,gmt_create) VALUES(10,1,'a','b',0,DATE_SUB(NOW(3),INTERVAL 61 SECOND))");
        assertFalse(accept(10L, "b"));
        jdbc.update("UPDATE pk_match SET gmt_create=NOW(3) WHERE id=10");
        transaction.executeWithoutResult(s -> {
            try { presence.setPreference("a", "invisible"); }
            catch (Exception e) { throw new RuntimeException(e); }
        });
        assertFalse(accept(10L, "b"));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM pk_match WHERE status=1", Integer.class));
    }

    @Test void abandonedMatchEventuallyReleasesBusyState() throws Exception {
        jdbc.update("INSERT INTO pk_match(id,problem_id,initiator_uid,opponent_uid,status,gmt_create,start_time) " +
                "VALUES(10,1,'a','b',1,DATE_SUB(NOW(3),INTERVAL 21 MINUTE),DATE_SUB(NOW(3),INTERVAL 21 MINUTE))");
        ReflectionTestUtils.setField(pk, "judgeEntityService", mock(top.hcode.hoj.dao.judge.JudgeEntityService.class,
                withSettings().mockMaker("mock-maker-subclass")));
        assertEquals("busy", presence.statuses(List.of("a")).get("a"));
        transaction.executeWithoutResult(s -> {
            try { pk.finishExpiredMatch(10L); }
            catch (Exception e) { throw new RuntimeException(e); }
        });
        assertEquals(4, jdbc.queryForObject("SELECT status FROM pk_match WHERE id=10", Integer.class));
        assertEquals("online", presence.statuses(List.of("a")).get("a"));
    }

    @Test void lobbyFiltersOnlineBeforePaginationAndMasksInvisibleUsers() throws Exception {
        jdbc.update("INSERT INTO user_presence_setting VALUES('b','invisible')");
        jdbc.update("INSERT INTO user_info(uuid,username) VALUES('d','d'),('e','e')");
        redis.opsForValue().set(ShiroConstant.SHIRO_TOKEN_KEY + "d", "test-session");
        connections.heartbeat("d", "connection_123456");
        jdbc.update("INSERT INTO pk_match(problem_id,initiator_uid,opponent_uid,status,gmt_create,start_time) VALUES(1,'d','e',1,NOW(3),NOW(3))");
        var online = lobby.users("a", "", true, 1, 1);
        assertEquals(1, online.getTotal());
        assertEquals("c", online.getRecords().get(0).get("uid"));
        var all = lobby.users("a", "", false, 1, 20);
        assertEquals(4, all.getTotal());
        var states = new HashMap<String, String>();
        all.getRecords().forEach(user -> states.put((String)user.get("uid"), (String)user.get("presence")));
        assertEquals(Map.of("b", "offline", "c", "online", "d", "busy", "e", "offline"), states);
        assertEquals(1, lobby.users("a", "c", false, 1, 20).getTotal());
    }

    @Test void randomProblemExcludesBothPlayersSolvedAndRestrictedProblems() throws Exception {
        jdbc.update("INSERT INTO problem(id,problem_id,title,auth,gid) VALUES(2,'P2','Solved',1,NULL),(3,'P3','Private',2,NULL),(4,'P4','Group',1,1),(5,'P5','Available',1,NULL)");
        jdbc.update("INSERT INTO user_acproblem VALUES('a',1)");
        jdbc.update("INSERT INTO judge VALUES('b',2,0)");
        assertEquals("P5", lobby.chooseProblem(null, "a", "b"));
        assertEquals("P1", lobby.chooseProblem("P1", "a", "b"), "custom challenges may use solved problems");
        assertThrows(StatusFailException.class, () -> lobby.chooseProblem("P3", "a", "b"));
        assertThrows(StatusFailException.class, () -> lobby.chooseProblem("P4", "a", "b"));
        assertEquals(3, lobby.problems("").size());
        jdbc.update("INSERT INTO judge VALUES('b',5,0)");
        assertThrows(StatusFailException.class, () -> lobby.chooseProblem(null, "a", "b"));
    }

    private boolean accept(Long id, String uid) {
        AccountProfile profile = new AccountProfile(); profile.setUid(uid);
        Subject subject = mock(Subject.class, withSettings().mockMaker("mock-maker-subclass"));
        when(subject.getPrincipal()).thenReturn(profile);
        ThreadContext.bind(subject);
        try {
            return Boolean.TRUE.equals(transaction.execute(s -> {
                try { pk.respondToPkInvite(id, true); return true; }
                catch (StatusFailException e) { s.setRollbackOnly(); return false; }
            }));
        } finally { ThreadContext.unbindSubject(); }
    }
}
