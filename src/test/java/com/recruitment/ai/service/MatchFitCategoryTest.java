package com.recruitment.ai.service;

import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import static org.assertj.core.api.Assertions.assertThat;

class MatchFitCategoryTest {
    @Test
    void classifiesExactThresholdBoundariesWithoutRounding() {
        assertThat(MatchFitCategory.from(new BigDecimal("0"))).isEqualTo(MatchFitCategory.BELOW_THRESHOLD);
        assertThat(MatchFitCategory.from(new BigDecimal("29.99"))).isEqualTo(MatchFitCategory.BELOW_THRESHOLD);
        assertThat(MatchFitCategory.from(new BigDecimal("30"))).isEqualTo(MatchFitCategory.REVIEW);
        assertThat(MatchFitCategory.from(new BigDecimal("69.99"))).isEqualTo(MatchFitCategory.REVIEW);
        assertThat(MatchFitCategory.from(new BigDecimal("70"))).isEqualTo(MatchFitCategory.SUITABLE);
        assertThat(MatchFitCategory.from(new BigDecimal("100"))).isEqualTo(MatchFitCategory.SUITABLE);
    }

    @Test
    void missingScoreIsNotClassifiedAsARejection() {
        assertThat(MatchFitCategory.from(null)).isEqualTo(MatchFitCategory.NOT_ASSESSED);
    }
}
