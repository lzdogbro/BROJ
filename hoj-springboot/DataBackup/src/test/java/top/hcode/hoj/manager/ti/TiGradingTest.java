package top.hcode.hoj.manager.ti;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class TiGradingTest {
    @Test void objectiveAnswersAreExactAndCannotBeInflatedByDuplicates() {
        var five=new BigDecimal("5");
        assertEquals(five,TiGrading.grade("MULTIPLE",List.of("0","2"),List.of("2","0"),five));
        assertEquals(BigDecimal.ZERO,TiGrading.grade("MULTIPLE",List.of("0","2"),List.of("0"),five));
        assertEquals(BigDecimal.ZERO,TiGrading.grade("SINGLE",List.of("0"),List.of("0","0"),five));
        assertEquals(BigDecimal.ZERO,TiGrading.grade("JUDGE",List.of("true"),List.of("false"),five));
        assertEquals(BigDecimal.ZERO,TiGrading.grade("SINGLE",List.of("0"),List.of(),five));
    }
    @Test void bothSubjectiveTypesRequireHumanReviewAndScoresAreBounded() {
        for(String type:List.of("BLANK","SHORT_ANSWER")) assertThrows(IllegalArgumentException.class,()->TiGrading.grade(type,List.of("a"),List.of("a"),BigDecimal.TEN));
        for(String invalid:List.of("-1","10.01","1.123")) assertThrows(TiException.class,()->TiGrading.checkScore(new BigDecimal(invalid),BigDecimal.TEN));
        assertDoesNotThrow(()->TiGrading.checkScore(new BigDecimal("0"),BigDecimal.TEN));
    }
}
