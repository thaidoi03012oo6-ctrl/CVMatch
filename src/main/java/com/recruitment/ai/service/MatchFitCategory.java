package com.recruitment.ai.service;

import java.math.BigDecimal;

/** Classification is based on the unrounded score; a missing score is never treated as zero. */
public enum MatchFitCategory {
    NOT_ASSESSED,
    BELOW_THRESHOLD,
    REVIEW,
    SUITABLE;

    public static MatchFitCategory from(BigDecimal score) {
        if (score == null) return NOT_ASSESSED;
        if (score.compareTo(BigDecimal.valueOf(30)) < 0) return BELOW_THRESHOLD;
        if (score.compareTo(BigDecimal.valueOf(70)) < 0) return REVIEW;
        return SUITABLE;
    }
}
