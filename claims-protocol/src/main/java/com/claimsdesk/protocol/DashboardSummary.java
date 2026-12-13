package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.EnumMap;
import java.util.Map;

public class DashboardSummary implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010106L;

    private final Map<ClaimStatus, Integer> countByStatus;
    private final Map<ClaimStatus, BigDecimal> payoutByStatus;
    private final int highValuePendingCount;
    private final BigDecimal totalNetPayout;

    public DashboardSummary(Map<ClaimStatus, Integer> countByStatus,
                            Map<ClaimStatus, BigDecimal> payoutByStatus,
                            int highValuePendingCount,
                            BigDecimal totalNetPayout) {
        this.countByStatus = new EnumMap<>(countByStatus);
        this.payoutByStatus = new EnumMap<>(payoutByStatus);
        this.highValuePendingCount = highValuePendingCount;
        this.totalNetPayout = totalNetPayout;
    }

    public Map<ClaimStatus, Integer> getCountByStatus() { return countByStatus; }
    public Map<ClaimStatus, BigDecimal> getPayoutByStatus() { return payoutByStatus; }
    public int getHighValuePendingCount() { return highValuePendingCount; }
    public BigDecimal getTotalNetPayout() { return totalNetPayout; }
}
