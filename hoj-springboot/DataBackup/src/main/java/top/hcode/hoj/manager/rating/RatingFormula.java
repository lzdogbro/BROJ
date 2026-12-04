package top.hcode.hoj.manager.rating;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Versioned, deterministic rules. Historical submissions and legacy PK scores are never rewritten. */
public final class RatingFormula {
    public static final String VERSION = "problem-v2-pk-elo-v2-integer";
    public static final BigDecimal INITIAL = new BigDecimal("2000");
    private RatingFormula() {}

    public static int problemScore(int attempted, int accepted) {
        if (attempted < 0 || accepted < 0 || accepted > attempted) throw new IllegalArgumentException("Invalid sample");
        if (attempted < 20) return 100;
        double rate = (accepted + 10.0) / (attempted + 20.0);
        return (int) Math.max(50, Math.min(500, Math.round(50 + 450 * Math.pow(1 - rate, 2))));
    }

    public record Change(BigDecimal expected, BigDecimal competitive, BigDecimal bonus, BigDecimal after) {}

    public static Change change(BigDecimal own, BigDecimal opponent, double result, boolean reward) {
        double expected = 1 / (1 + Math.pow(10, (opponent.doubleValue() - own.doubleValue()) / 400));
        BigDecimal competitiveRaw = BigDecimal.valueOf(32 * (result - expected));
        BigDecimal bonusRaw = BigDecimal.valueOf(reward ? 8 * expected * (1 - expected) : 0);
        BigDecimal change = competitiveRaw.add(bonusRaw).setScale(0, RoundingMode.HALF_UP);
        return new Change(precise(expected), competitiveRaw.setScale(6, RoundingMode.HALF_UP),
                bonusRaw.setScale(6, RoundingMode.HALF_UP), own.add(change).setScale(0, RoundingMode.HALF_UP));
    }

    private static BigDecimal precise(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP);
    }
}
