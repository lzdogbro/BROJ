package top.hcode.hoj.manager.rating;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/** Replaying the same source always produces the same ledger; no incremental double-credit is possible. */
public final class LadderReplay {
    public record Match(long id, String initiator, String opponent, int status, String winner,
                        String surrender, LocalDateTime start, LocalDateTime end, boolean accepted) {}
    public record Entry(long matchId, String uid, String opponentUid, LocalDateTime endTime,
                        BigDecimal before, BigDecimal expected, BigDecimal competitive,
                        BigDecimal bonus, BigDecimal change, BigDecimal after,
                        boolean rated, String reason, String formulaVersion) {}
    public record Result(Map<String, BigDecimal> scores, Map<String, Integer> counts, List<Entry> ledger) {}

    public static Result replay(List<Match> source) {
        Map<String, BigDecimal> scores = new HashMap<>();
        Map<String, Integer> counts = new HashMap<>();
        Map<String, Map<LocalDate, Integer>> daily = new HashMap<>();
        Map<List<String>, List<LocalDateTime>> pairs = new HashMap<>();
        List<Entry> ledger = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        List<Match> matches = source.stream().filter(m -> m.end != null && m.start != null)
                .sorted(Comparator.comparing(Match::end).thenComparingLong(Match::id)).toList();
        for (Match m : matches) {
            if (!seen.add(m.id) || m.status < 2 || m.status > 4 || m.initiator == null ||
                    m.opponent == null || m.initiator.equals(m.opponent)) continue;
            BigDecimal a = scores.getOrDefault(m.initiator, RatingFormula.INITIAL);
            BigDecimal b = scores.getOrDefault(m.opponent, RatingFormula.INITIAL);
            LocalDate day = m.start.toLocalDate();
            List<String> pair = m.initiator.compareTo(m.opponent) < 0 ?
                    List.of(m.initiator, m.opponent) : List.of(m.opponent, m.initiator);
            List<LocalDateTime> prior = pairs.computeIfAbsent(pair, k -> new ArrayList<>());
            String reason = "rated";
            if (m.end.isBefore(m.start) ||
                    (m.status == 2 && !m.initiator.equals(m.winner)) ||
                    (m.status == 3 && !m.opponent.equals(m.winner))) reason = "invalid_result";
            else if (m.status == 4) reason = "draw_without_win";
            else if (!m.accepted && (m.surrender == null || m.surrender.isBlank())) reason = "no_accepted_submission";
            else if (daily.getOrDefault(m.initiator, Map.of()).getOrDefault(day, 0) >= 5 ||
                    daily.getOrDefault(m.opponent, Map.of()).getOrDefault(day, 0) >= 5) reason = "daily_limit";
            else if (prior.stream().anyMatch(t -> t.toLocalDate().equals(day))) reason = "pair_daily_limit";
            else if (prior.stream().filter(t -> t.isAfter(m.start.minusDays(7))).count() >= 3) reason = "pair_weekly_limit";
            boolean rated = reason.equals("rated");
            boolean reward = rated && m.accepted && (m.surrender == null || m.surrender.isBlank());
            double result = m.status == 2 ? 1 : m.status == 3 ? 0 : .5;
            Entry ea = entry(m, m.initiator, m.opponent, a, b, result, rated, reward, reason);
            Entry eb = entry(m, m.opponent, m.initiator, b, a, 1 - result, rated, reward, reason);
            ledger.add(ea); ledger.add(eb);
            if (rated) {
                scores.put(m.initiator, ea.after); scores.put(m.opponent, eb.after);
                for (String uid : pair) {
                    counts.merge(uid, 1, Integer::sum);
                    daily.computeIfAbsent(uid, k -> new HashMap<>()).merge(day, 1, Integer::sum);
                }
                prior.add(m.start);
            }
        }
        return new Result(Map.copyOf(scores), Map.copyOf(counts), List.copyOf(ledger));
    }

    private static Entry entry(Match m, String uid, String opponent, BigDecimal own, BigDecimal other,
                               double result, boolean rated, boolean reward, String reason) {
        RatingFormula.Change c = RatingFormula.change(own, other, result, reward);
        BigDecimal after = rated ? c.after() : own.setScale(0);
        BigDecimal change = after.subtract(own).setScale(0);
        return new Entry(m.id, uid, opponent, m.end, own, c.expected(),
                rated ? c.competitive() : BigDecimal.ZERO, rated ? c.bonus() : BigDecimal.ZERO,
                change, after, rated, reason, RatingFormula.VERSION);
    }
}
