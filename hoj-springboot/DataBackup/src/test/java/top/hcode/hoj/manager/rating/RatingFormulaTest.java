package top.hcode.hoj.manager.rating;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RatingFormulaTest {
    @Test void problemValuesHaveColdStartBoundsAndRewardDifficulty() {
        assertEquals(100, RatingFormula.problemScore(0, 0));
        assertEquals(100, RatingFormula.problemScore(19, 0));
        assertEquals(163, RatingFormula.problemScore(20, 10));
        assertEquals(50, RatingFormula.problemScore(100000, 100000));
        assertEquals(500, RatingFormula.problemScore(100000, 0));
        for (int ac = 1; ac <= 100; ac++) {
            assertTrue(RatingFormula.problemScore(100, ac) <= RatingFormula.problemScore(100, ac - 1));
        }
    }

    @Test void equalStrengthWinIs18AndLossIsMinus14WithIntegerRounding() {
        var win = RatingFormula.change(RatingFormula.INITIAL, RatingFormula.INITIAL, 1, true);
        var loss = RatingFormula.change(RatingFormula.INITIAL, RatingFormula.INITIAL, 0, true);
        assertEquals(new BigDecimal("2018"), win.after());
        assertEquals(new BigDecimal("1986"), loss.after());
        assertEquals(new BigDecimal("2.000000"), win.bonus());
        var upset = RatingFormula.change(RatingFormula.INITIAL, new BigDecimal("2200"), 1, true);
        assertTrue(upset.after().compareTo(win.after()) > 0);
        var expectedLoss = RatingFormula.change(RatingFormula.INITIAL, new BigDecimal("2200"), 0, true);
        assertTrue(expectedLoss.after().compareTo(loss.after()) > 0);
    }

    private LadderReplay.Match match(long id, String opponent, LocalDateTime time) {
        return new LadderReplay.Match(id, "a", opponent, 2, "a", null, time, time.plusMinutes(10), true);
    }
    private final LocalDateTime time = LocalDateTime.of(2026, 9, 20, 10, 0);

    @Test void replayIsChronologicalIdempotentAndSuppressesRepeatedOpponents() {
        var first = match(1, "b", time);
        var second = match(2, "b", time.plusHours(1));
        var result = LadderReplay.replay(List.of(second, first, first));
        assertEquals(new BigDecimal("2018"), result.scores().get("a"));
        assertEquals(4, result.ledger().size());
        assertEquals("pair_daily_limit", result.ledger().get(2).reason());
        assertEquals(result, LadderReplay.replay(List.of(first, second)));
    }

    @Test void dailyAndRollingWeekCapsApplyToBothPlayers() {
        var matches = new ArrayList<LadderReplay.Match>();
        for (int i = 0; i < 6; i++) matches.add(match(i, "b" + i, time.plusHours(i)));
        var result = LadderReplay.replay(matches);
        assertEquals(5, result.counts().get("a"));
        assertEquals("daily_limit", result.ledger().get(10).reason());
        matches.clear();
        for (int i = 0; i < 4; i++) matches.add(match(i, "b", time.plusDays(i)));
        result = LadderReplay.replay(matches);
        assertEquals(3, result.counts().get("a"));
        assertEquals("pair_weekly_limit", result.ledger().get(6).reason());
        matches.add(match(5, "b", time.plusDays(7)));
        assertEquals(4, LadderReplay.replay(matches).counts().get("a"));
    }

    @Test void surrenderHasNoBonusAndEmptyDrawDoesNotConsumeQuota() {
        var draw = new LadderReplay.Match(1, "a", "b", 4, null, null, time, time.plusMinutes(20), false);
        var surrender = new LadderReplay.Match(2, "a", "b", 3, "b", "a", time.plusHours(1), time.plusHours(2), false);
        var result = LadderReplay.replay(List.of(draw, surrender));
        assertFalse(result.ledger().getFirst().rated());
        assertEquals(1, result.counts().get("a"));
        assertEquals(new BigDecimal("1984"), result.scores().get("a"));
        assertEquals(0, result.ledger().get(2).bonus().signum());
    }

    @Test void invalidHistoricalWinnerAndMissingACCannotMintPoints() {
        var invalid = new LadderReplay.Match(1, "a", "b", 2, "b", null, time, time.plusMinutes(1), true);
        var missing = new LadderReplay.Match(2, "a", "b", 2, "a", null, time, time.plusMinutes(2), false);
        var result = LadderReplay.replay(List.of(invalid, missing));
        assertTrue(result.scores().isEmpty());
        assertEquals("invalid_result", result.ledger().getFirst().reason());
        assertEquals("no_accepted_submission", result.ledger().get(2).reason());
    }
}
