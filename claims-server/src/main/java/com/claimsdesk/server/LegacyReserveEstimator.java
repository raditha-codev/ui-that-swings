package com.claimsdesk.server;

import com.claimsdesk.protocol.Claim;
import com.claimsdesk.protocol.PolicyHolder;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Actuarial reserve estimator for ClaimsDesk batch reporting.
 */
public final class LegacyReserveEstimator {
    private static final BigDecimal GOLD_FACTOR = new BigDecimal("0.92");
    private static final BigDecimal SILVER_FACTOR = new BigDecimal("0.85");
    private static final BigDecimal DEFAULT_FACTOR = new BigDecimal("0.78");

    private LegacyReserveEstimator() {}

    public static BigDecimal estimateReserve(Claim claim) {
        if (claim == null || claim.getPolicyHolder() == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        PolicyHolder ph = claim.getPolicyHolder();
        BigDecimal base = claim.getCachedTotalBilled();
        if (ph.getAnnualDeductible() != null) {
            base = base.subtract(ph.getAnnualDeductible());
        }
        if (base.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal factor = switch (ph.getLegacyTierCode() != null ? ph.getLegacyTierCode() : "") {
            case "GOLD" -> GOLD_FACTOR;
            case "SILVER" -> SILVER_FACTOR;
            default -> DEFAULT_FACTOR;
        };
        return base.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }
}
