package top.hcode.hoj.manager.oj;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import top.hcode.hoj.dao.pk.PkMatchEntityService;
import top.hcode.hoj.pojo.vo.PkMatchVO;
import top.hcode.hoj.shiro.AccountProfile;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PkHistoryTest {
    @Test void historyIncludesBothPlayersScoreChangesButNotCancelledInvites() {
        var service = mock(PkMatchEntityService.class, withSettings().mockMaker("mock-maker-subclass"));
        var subject = mock(Subject.class, withSettings().mockMaker("mock-maker-subclass"));
        var profile = new AccountProfile(); profile.setUid("me");
        when(subject.getPrincipal()).thenReturn(profile);
        var manager = new PkManager();
        ReflectionTestUtils.setField(manager, "pkMatchEntityService", service);
        var records = List.of(match(2), match(3), match(4), match(6));
        var page = new Page<PkMatchVO>(1, 10, 4); page.setRecords(records);
        when(service.getPkHistory(any(), eq("me"))).thenReturn(page);
        ThreadContext.bind(subject);
        try {
            var result = manager.getPkHistory(10, 1);
            assertEquals(4, result.getTotal());
            assertEquals(10, records.get(0).getInitiatorScoreChange());
            assertEquals(-2, records.get(0).getOpponentScoreChange());
            assertEquals(-2, records.get(1).getInitiatorScoreChange());
            assertEquals(10, records.get(1).getOpponentScoreChange());
            assertEquals(0, records.get(2).getInitiatorScoreChange());
            assertEquals(0, records.get(2).getOpponentScoreChange());
            assertNull(records.get(3).getInitiatorScoreChange());
            assertNull(records.get(3).getOpponentScoreChange());
        } finally { ThreadContext.unbindSubject(); }
    }
    private PkMatchVO match(int status) {
        var record = new PkMatchVO(); record.setStatus(status); return record;
    }
}
