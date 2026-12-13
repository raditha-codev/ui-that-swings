package com.claimsdesk.protocol;

import java.util.EnumSet;
import java.util.Set;

public enum ClaimStatus {
    DRAFT,
    SUBMITTED,
    IN_REVIEW,
    APPROVED,
    DENIED,
    PAID;

    public Set<ClaimStatus> allowedTransitions() {
        return switch (this) {
            case DRAFT -> EnumSet.of(SUBMITTED);
            case SUBMITTED -> EnumSet.of(IN_REVIEW, DENIED);
            case IN_REVIEW -> EnumSet.of(APPROVED, DENIED);
            case APPROVED -> EnumSet.of(PAID, IN_REVIEW);
            case DENIED -> EnumSet.of(IN_REVIEW);
            case PAID -> EnumSet.noneOf(ClaimStatus.class);
        };
    }

    public boolean canTransitionTo(ClaimStatus target) {
        return target != null && allowedTransitions().contains(target);
    }
}
