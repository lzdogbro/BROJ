package top.hcode.hoj.manager.oj;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import top.hcode.hoj.dao.assignment.*;
import top.hcode.hoj.dao.problem.ProblemEntityService;
import top.hcode.hoj.dao.judge.JudgeEntityService;
import top.hcode.hoj.manager.assignment.AssignmentAccessService;
import top.hcode.hoj.pojo.entity.assignment.*;
import top.hcode.hoj.pojo.entity.problem.Problem;
import top.hcode.hoj.pojo.entity.judge.Judge;
import top.hcode.hoj.shiro.AccountProfile;
import top.hcode.hoj.validator.AssignmentValidator;
import top.hcode.hoj.common.exception.StatusForbiddenException;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class AssignmentIdentityTest {
    private <T> T service(Class<T> type) {
        return mock(type, withSettings().mockMaker("mock-maker-subclass"));
    }

    @Test void acceptsOriginalIdsWithoutDisplayLabelsAndRejectsDuplicateProblems() {
        var validator = new AssignmentValidator();
        assertDoesNotThrow(() -> validator.validateProblemList(List.of(
            new AssignmentProblem().setPid(7L), new AssignmentProblem().setPid(8L))));
        assertThrows(Exception.class, () -> validator.validateProblemList(List.of(
            new AssignmentProblem().setPid(7L), new AssignmentProblem().setPid(7L))));
    }

    @Test void submissionUsesOriginalProblemAndChecksMembershipWithoutLegacyLabels() throws Exception {
        var manager = new BeforeDispatchInitManager();
        var assignments = service(AssignmentEntityService.class);
        var access = service(AssignmentAccessService.class);
        var links = service(AssignmentProblemEntityService.class);
        var problems = service(ProblemEntityService.class);
        var judges = service(JudgeEntityService.class);
        ReflectionTestUtils.setField(manager, "assignmentEntityService", assignments);
        ReflectionTestUtils.setField(manager, "assignmentAccessService", access);
        ReflectionTestUtils.setField(manager, "assignmentProblemEntityService", links);
        ReflectionTestUtils.setField(manager, "problemEntityService", problems);
        ReflectionTestUtils.setField(manager, "judgeEntityService", judges);
        when(assignments.getById(40L)).thenReturn(new Assignment().setId(40L).setIsDeleted(0).setStatus(1));
        doNothing().when(access).requireSubmit(any(), any());
        when(problems.getOne(any())).thenAnswer(call -> {
            QueryWrapper<Problem> query = call.getArgument(0);
            assertTrue(query.getSqlSegment().contains("problem_id"));
            assertTrue(query.getParamNameValuePairs().containsValue("CTK07"));
            return new Problem().setId(7L).setProblemId("CTK07").setAuth(1);
        });
        when(links.getOne(any(), eq(false))).thenAnswer(call -> {
            QueryWrapper<AssignmentProblem> query = call.getArgument(0);
            String sql = query.getSqlSegment();
            assertTrue(sql.contains("aid"));
            assertTrue(sql.contains("pid"));
            assertFalse(sql.contains("display_id"));
            assertTrue(query.getParamNameValuePairs().containsValue(40L));
            assertTrue(query.getParamNameValuePairs().containsValue(7L));
            return new AssignmentProblem().setAid(40L).setPid(7L).setDisplayId("C");
        });
        var profile = new AccountProfile(); profile.setUid("student");
        var judge = new Judge();
        manager.initAssignmentSubmission(40L, "CTK07", profile, judge);
        assertEquals(7L, judge.getPid());
        assertEquals(40L, judge.getAid());
        assertEquals("CTK07", judge.getDisplayPid());
        verify(judges).save(judge);
        doReturn(null).when(links).getOne(any(), eq(false));
        assertThrows(StatusForbiddenException.class,
            () -> manager.initAssignmentSubmission(40L, "CTK07", profile, new Judge()));
        verify(judges, times(1)).save(any());
    }
}
