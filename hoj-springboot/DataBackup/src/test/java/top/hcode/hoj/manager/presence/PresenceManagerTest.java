package top.hcode.hoj.manager.presence;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import top.hcode.hoj.common.exception.StatusFailException;
import java.sql.ResultSet;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PresenceManagerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class, withSettings().mockMaker("mock-maker-subclass"));
    private final PresenceConnections connections = mock(PresenceConnections.class, withSettings().mockMaker("mock-maker-subclass"));
    private final PresenceManager manager = new PresenceManager(jdbc, connections);

    @Test void invisibleBusyAndOfflineAreIndistinguishable() throws Exception {
        // The DB returns only visible enabled users; hidden is excluded even when in a PK.
        when(jdbc.queryForList(contains("LEFT JOIN"), eq(String.class), any(Object[].class)))
                .thenReturn(List.of("online", "busy", "disconnected"));
        when(connections.isOnline("online")).thenReturn(true);
        when(connections.isOnline("busy")).thenReturn(true);
        doAnswer(call -> {
            RowCallbackHandler handler = call.getArgument(1);
            ResultSet rs = mock(ResultSet.class, withSettings().mockMaker("mock-maker-subclass"));
            when(rs.getString(1)).thenReturn("busy");
            when(rs.getString(2)).thenReturn("hidden");
            handler.processRow(rs);
            return null;
        }).when(jdbc).query(startsWith("SELECT initiator_uid"), any(RowCallbackHandler.class), any(Object[].class));
        assertEquals(Map.of("online", "online", "busy", "busy", "hidden", "offline", "disconnected", "offline"),
                manager.statuses(List.of("online", "busy", "hidden", "disconnected")));
        verify(connections, never()).isOnline("hidden");
    }

    @Test void validatesBatchAndHeartbeatBeforeAccessingStorage() {
        assertThrows(StatusFailException.class, () -> manager.statuses(Collections.nCopies(101, "a")));
        assertThrows(StatusFailException.class, () -> manager.statuses(Arrays.asList("a", null)));
        assertThrows(StatusFailException.class, () -> manager.heartbeat("a", "bad"));
        assertThrows(StatusFailException.class, () -> manager.setPreference("a", "busy"));
        verifyNoInteractions(jdbc, connections);
    }

    @Test void accountLocksAlwaysHaveTheSameOrder() throws Exception {
        when(jdbc.queryForList(contains("FOR UPDATE"), eq(String.class), anyString())).thenReturn(List.of("found"));
        manager.lockUsers("b", "a", "b");
        var order = inOrder(jdbc);
        order.verify(jdbc).queryForList(contains("FOR UPDATE"), eq(String.class), eq("a"));
        order.verify(jdbc).queryForList(contains("FOR UPDATE"), eq(String.class), eq("b"));
        order.verifyNoMoreInteractions();
    }

    @Test void heartbeatCannotOverwriteInvisiblePreference() throws Exception {
        when(jdbc.queryForList(startsWith("SELECT preference"), eq(String.class), eq("a")))
                .thenReturn(List.of("invisible"));
        when(jdbc.queryForList(contains("LEFT JOIN"), eq(String.class), any(Object[].class))).thenReturn(List.of());
        assertEquals("invisible", manager.heartbeat("a", "tab_connection_12345").get("preference"));
        verify(connections).heartbeat("a", "tab_connection_12345");
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test void invisibleCancelsOnlyPendingInvites() throws Exception {
        when(jdbc.queryForList(contains("FOR UPDATE"), eq(String.class), eq("a"))).thenReturn(List.of("a"));
        when(jdbc.queryForList(startsWith("SELECT preference"), eq(String.class), eq("a")))
                .thenReturn(List.of("invisible"));
        when(jdbc.queryForList(contains("LEFT JOIN"), eq(String.class), any(Object[].class))).thenReturn(List.of());
        manager.setPreference("a", "invisible");
        verify(jdbc).update("UPDATE pk_match SET status=6 WHERE status=0 AND (initiator_uid=? OR opponent_uid=?)", "a", "a");
    }

    @Test void selfInvisibleCannotStartOrAcceptPk() {
        when(jdbc.queryForList(startsWith("SELECT preference"), eq(String.class), eq("a"))).thenReturn(List.of("invisible"));
        assertThrows(StatusFailException.class, () -> manager.requireAvailable("a", "b"));
        verifyNoInteractions(connections);
    }
}
