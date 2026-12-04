package top.hcode.hoj.manager.oj;

import org.junit.jupiter.api.Test;
import top.hcode.hoj.dao.problem.ProblemEntityService;
import top.hcode.hoj.dao.user.UserInfoEntityService;
import top.hcode.hoj.mapper.ProblemPushMapper;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ProblemPushManagerTest {
    private final ProblemPushMapper mapper = mock(ProblemPushMapper.class);
    private final ProblemEntityService problems = mock(ProblemEntityService.class);
    private final UserInfoEntityService users = mock(UserInfoEntityService.class);
    private final ProblemPushManager manager = new ProblemPushManager(mapper, problems, users);

    @Test
    void validatesWholeBatchAndDeduplicatesBeforeWriting() throws Exception {
        when(problems.count(any())).thenReturn(1L);
        when(users.count(any())).thenReturn(2L);
        Date deadline = Date.from(Instant.now().plusSeconds(3600));

        manager.push(7L, List.of("alice", "bob", "alice"), deadline, "teacher");

        verify(mapper).upsertPending(7L, "teacher", "alice", deadline);
        verify(mapper).upsertPending(7L, "teacher", "bob", deadline);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void rejectsInvalidUsersBeforeAnyWrite() {
        when(problems.count(any())).thenReturn(1L);
        when(users.count(any())).thenReturn(1L);

        assertThrows(Exception.class, () -> manager.push(7L, List.of("alice", "missing"),
                Date.from(Instant.now().plusSeconds(3600)), "teacher"));

        verifyNoInteractions(mapper);
    }
}
