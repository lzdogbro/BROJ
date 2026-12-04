package top.hcode.hoj.manager.ti;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.file.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Runs only against a disposable database, never the application DB. */
@EnabledIfEnvironmentVariable(named="DOGTI_INTEGRATION",matches="true")
class TiIntegrationTest {
    JdbcTemplate db; TiService service; TransactionTemplate tx; TiService.Actor current;
    final TiService.Actor teacher=new TiService.Actor("t","teacher","","TEACHER"),student=new TiService.Actor("s","student","","USER"),other=new TiService.Actor("o","other","","TEACHER"),root=new TiService.Actor("r","root","","SUPER_ADMIN"),admin=new TiService.Actor("a","admin","","ADMIN");
    @BeforeEach void setup() throws Exception {
        var ds=new DriverManagerDataSource("jdbc:mysql://127.0.0.1:"+System.getenv("DOGTI_TEST_MYSQL_PORT")+"/dogti_test?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC","root","");
        db=new JdbcTemplate(ds);tx=new TransactionTemplate(new DataSourceTransactionManager(ds));
        for(String t:List.of("ti_audit","ti_setting","ti_attempt","ti_set_user","ti_set","ti_question","ti_role","user_role","role","user_info"))db.execute("DROP TABLE IF EXISTS "+t);
        Path migration=Path.of("../../sqlAndsetting/hoj-dogti-update.sql");
        String sql=Files.readString(migration).replaceAll("(?m)^--.*$","");
        for(int repeat=0;repeat<2;repeat++)for(String s:sql.split(";"))if(!s.isBlank())db.execute(s);
        db.execute("create table user_info(uuid varchar(32) primary key,username varchar(100),avatar varchar(100),status int default 0)");
        db.execute("create table role(id int primary key,role varchar(32))");db.execute("create table user_role(uid varchar(32),role_id int)");
        for(var a:List.of(teacher,student,other,root,admin))db.update("insert into user_info(uuid,username) values(?,?)",a.uid(),a.username());
        service=new TiService(db){@Override public Actor actor(){return current;}};current=teacher;
    }
    Map<String,Object> question(String type){return new LinkedHashMap<>(Map.of("title","测试题 "+type,"type",type,"difficulty","EASY","content","题干","options",List.of("甲","乙"),"answer",List.of(type.equals("JUDGE")?"true":"0"),"analysis","解析","score",5,"published",true));}
    long create(String type){return tx.execute(s->service.saveQuestion(null,question(type)));}
    long start(long q){return tx.execute(s->service.start(Map.of("questionId",q)));}
    void submit(long a,long q,List<String> ans){tx.executeWithoutResult(s->service.saveAnswers(a,Map.of("answers",Map.of(String.valueOf(q),ans)),true));}
    void review(long a,long q,int score){tx.executeWithoutResult(s->service.review(a,Map.of("questionId",q,"score",score,"comment","已批改")));}
    @Test void fullObjectiveAndManualLifecyclePreservesSnapshotsAndPrivacy() {
        long q=create("SINGLE");current=student;long a=start(q);
        var draft=tx.execute(s->service.attempt(a));var qs=(List<Map<String,Object>>)draft.get("questions");assertFalse(qs.getFirst().containsKey("answer"));assertFalse(qs.getFirst().containsKey("analysis"));
        current=teacher;var edit=question("SINGLE");edit.put("answer",List.of("1"));tx.executeWithoutResult(s->service.saveQuestion(q,edit));
        current=student;submit(a,q,List.of("0"));assertEquals(new BigDecimal("5.00"),service.attempt(a).get("score"));
        submit(a,q,List.of("1"));assertEquals(new BigDecimal("5.00"),service.attempt(a).get("score"));
        current=teacher;long manual=create("BLANK");current=student;long b=start(manual);submit(b,manual,List.of("学生答案"));assertEquals("PENDING",service.attempt(b).get("status"));
        assertThrows(TiException.class,()->review(b,manual,5));current=other;assertThrows(TiException.class,()->review(b,manual,5));assertThrows(TiException.class,()->service.attempt(b));
        current=teacher;assertThrows(TiException.class,()->review(b,manual,6));review(b,manual,3);current=student;assertEquals("GRADED",service.attempt(b).get("status"));assertEquals(1,service.mistakes().size());
        current=teacher;review(b,manual,5);current=student;assertTrue(service.mistakes().isEmpty());
    }
    @Test void identitiesUseLiveDogtiRolesAndSharedRootOnly() {
        var subject=org.mockito.Mockito.mock(org.apache.shiro.subject.Subject.class);
        var profile=new top.hcode.hoj.shiro.AccountProfile();profile.setUid("s");
        org.mockito.Mockito.when(subject.getPrincipal()).thenReturn(profile);
        org.apache.shiro.util.ThreadContext.bind(subject);
        try {
            var real=new TiService(db);
            db.update("insert into role values(1,'admin'),(2,'root')");
            db.update("insert into user_role values('s',1)");
            assertEquals("USER",real.actor().role());
            db.update("insert into ti_role(uid,role) values('s','TEACHER')");
            assertEquals("TEACHER",real.actor().role());
            db.update("update ti_role set disabled=1 where uid='s'");
            assertThrows(TiException.class,real::actor);
            profile.setUid("r");db.update("insert into user_role values('r',2)");
            assertEquals("SUPER_ADMIN",real.actor().role());
        } finally { org.apache.shiro.util.ThreadContext.unbindSubject(); }
    }
    @Test void teachersCannotReadOrEditOtherTeachersDrafts() {
        long q=create("SHORT_ANSWER");
        current=other;
        assertThrows(TiException.class,()->service.question(q,true));
        assertThrows(TiException.class,()->service.saveQuestion(q,question("SHORT_ANSWER")));
        assertTrue(((List<?>)service.listQuestions("","",1,true).get("records")).isEmpty());
        current=student;long a=start(q);submit(a,q,List.of("test"));
        assertEquals("student",service.attempts(false).getFirst().get("username"));
        current=other;assertTrue(service.attempts(true).isEmpty());
        current=teacher;assertEquals(1,service.attempts(true).size());
    }
    @Test void roleHierarchyAndBrandSettingsCannotEscalate() {
        current=student;assertThrows(TiException.class,()->create("SINGLE"));assertThrows(TiException.class,()->service.users(""));
        current=teacher;assertThrows(TiException.class,()->service.settings(Map.of()));
        current=admin;assertThrows(TiException.class,()->service.userRole("s",Map.of("role","SUPER_ADMIN")));
        current=root;tx.executeWithoutResult(s->service.userRole("t",Map.of("role","ADMIN")));current=admin;assertThrows(TiException.class,()->service.userRole("t",Map.of("role","USER")));
        current=root;tx.executeWithoutResult(s->service.settings(Map.of("name","测试品牌","logo","/logo.png","description","测试","color","#1677ff")));assertEquals("测试品牌",service.settings().get("name"));
        assertThrows(TiException.class,()->service.settings(Map.of("name","x","logo","javascript:alert(1)","description","","color","#ffffff")));
    }
    @Test void assignedExamsArePrivateTimedAndSingleAttempt() {
        long q=create("JUDGE");current=admin;
        Map<String,Object> b=new LinkedHashMap<>(Map.of("kind","EXAM","title","考试","questionIds",List.of(q),"usernames",List.of("student"),"published",true,"durationMinutes",1,"startsAt",Instant.now().minusSeconds(60).toString(),"endsAt",Instant.now().plusSeconds(3600).toString()));
        long set=tx.execute(s->service.saveSet(null,b));current=other;assertThrows(TiException.class,()->service.set(set,false));
        current=student;long a=tx.execute(s->service.start(Map.of("setId",set)));assertEquals(a,tx.execute(s->service.start(Map.of("setId",set))).longValue());
        db.update("update ti_attempt set deadline=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),a);
        submit(a,q,List.of("true"));var submitted=service.attempt(a);assertEquals("GRADED",submitted.get("status"));assertEquals(new BigDecimal("0.00"),submitted.get("score"));
        var submittedQuestions=(List<Map<String,Object>>)submitted.get("questions");assertFalse(submittedQuestions.getFirst().containsKey("answer"));assertFalse(submittedQuestions.getFirst().containsKey("analysis"));
        db.update("update ti_set set ends_at=? where id=?",java.sql.Timestamp.from(Instant.now().minusSeconds(1)),set);
        assertTrue(((List<Map<String,Object>>)service.attempt(a).get("questions")).getFirst().containsKey("answer"));
        assertEquals(a,tx.execute(s->service.start(Map.of("setId",set))).longValue());
        current=admin;assertThrows(TiException.class,()->service.saveSet(set,b));
    }
}
