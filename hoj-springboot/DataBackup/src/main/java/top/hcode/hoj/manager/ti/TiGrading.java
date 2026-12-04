package top.hcode.hoj.manager.ti;

import java.math.BigDecimal;
import java.util.*;

/** Objective questions use exact sets; subjective answers always require a teacher. */
public final class TiGrading {
    private TiGrading() {}
    public static boolean manual(String type) { return Set.of("BLANK", "SHORT_ANSWER").contains(type); }
    public static BigDecimal grade(String type, List<String> expected, List<String> submitted, BigDecimal maximum) {
        if (manual(type)) throw new IllegalArgumentException("此题需要人工批改");
        if (!Set.of("SINGLE", "MULTIPLE", "JUDGE").contains(type)) throw new IllegalArgumentException("未知题型");
        if (submitted == null || submitted.size() != new HashSet<>(submitted).size()) return BigDecimal.ZERO;
        return new HashSet<>(expected).equals(new HashSet<>(submitted)) ? maximum : BigDecimal.ZERO;
    }
    public static void checkScore(BigDecimal score, BigDecimal maximum) {
        if (score == null || score.signum() < 0 || score.compareTo(maximum) > 0 || score.scale() > 2)
            throw new TiException(400, "评分应在 0 和本题满分之间，最多两位小数");
    }
}
