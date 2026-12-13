package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;

public class ClaimLineItem implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010102L;

    private Long id;
    private String procedureCode;
    private String description;
    private BigDecimal billedAmount;
    private BigDecimal allowedAmount;
    private BigDecimal deductibleApplied;
    private boolean approved;
    private String rejectionReason;

    public ClaimLineItem() {
        this.billedAmount = BigDecimal.ZERO;
        this.allowedAmount = BigDecimal.ZERO;
        this.deductibleApplied = BigDecimal.ZERO;
        this.approved = true;
    }

    public ClaimLineItem(Long id, String procedureCode, String description,
                         BigDecimal billedAmount, BigDecimal allowedAmount,
                         BigDecimal deductibleApplied, boolean approved, String rejectionReason) {
        this.id = id;
        this.procedureCode = procedureCode;
        this.description = description;
        this.billedAmount = billedAmount != null ? billedAmount : BigDecimal.ZERO;
        this.allowedAmount = allowedAmount != null ? allowedAmount : BigDecimal.ZERO;
        this.deductibleApplied = deductibleApplied != null ? deductibleApplied : BigDecimal.ZERO;
        this.approved = approved;
        this.rejectionReason = rejectionReason;
    }

    public BigDecimal computeLineNetPayout() {
        if (!approved) {
            return BigDecimal.ZERO;
        }
        BigDecimal net = allowedAmount.subtract(deductibleApplied);
        return net.compareTo(BigDecimal.ZERO) > 0 ? net : BigDecimal.ZERO;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getProcedureCode() { return procedureCode; }
    public void setProcedureCode(String procedureCode) { this.procedureCode = procedureCode; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public BigDecimal getBilledAmount() { return billedAmount; }
    public void setBilledAmount(BigDecimal billedAmount) { this.billedAmount = billedAmount; }
    public BigDecimal getAllowedAmount() { return allowedAmount; }
    public void setAllowedAmount(BigDecimal allowedAmount) { this.allowedAmount = allowedAmount; }
    public BigDecimal getDeductibleApplied() { return deductibleApplied; }
    public void setDeductibleApplied(BigDecimal deductibleApplied) { this.deductibleApplied = deductibleApplied; }
    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }
    public String getRejectionReason() { return rejectionReason; }
    public void setRejectionReason(String rejectionReason) { this.rejectionReason = rejectionReason; }
}
