package com.claimsdesk.protocol;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class Claim implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010104L;

    public static final BigDecimal SUPERVISOR_APPROVAL_THRESHOLD = new BigDecimal("10000.00");

    private Long id;
    private String claimNumber;
    private PolicyHolder policyHolder;
    private LocalDate incidentDate;
    private LocalDate submittedDate;
    private String diagnosisCode;
    private String providerName;
    private String summary;
    private ClaimStatus status;
    private String assignedAdjuster;
    private String decisionNote;
    private String externalRef;
    private int version;
    private Instant updatedAt;
    private List<ClaimLineItem> lineItems = new ArrayList<>();

    private transient BigDecimal cachedTotalBilled;
    private transient BigDecimal cachedTotalAllowed;
    private transient BigDecimal cachedNetPayout;

    public Claim() {
        this.status = ClaimStatus.DRAFT;
        recomputeDerivedTotals();
    }

    public void recomputeDerivedTotals() {
        BigDecimal billed = BigDecimal.ZERO;
        BigDecimal allowed = BigDecimal.ZERO;
        BigDecimal rawNet = BigDecimal.ZERO;
        if (lineItems != null) {
            for (ClaimLineItem item : lineItems) {
                if (item.getBilledAmount() != null) {
                    billed = billed.add(item.getBilledAmount());
                }
                if (item.isApproved() && item.getAllowedAmount() != null) {
                    allowed = allowed.add(item.getAllowedAmount());
                }
                rawNet = rawNet.add(item.computeLineNetPayout());
            }
        }
        BigDecimal coinsurance = (policyHolder != null && policyHolder.getCoinsuranceRate() != null)
                ? policyHolder.getCoinsuranceRate()
                : BigDecimal.ONE;
        this.cachedTotalBilled = billed.setScale(2, RoundingMode.HALF_UP);
        this.cachedTotalAllowed = allowed.setScale(2, RoundingMode.HALF_UP);
        this.cachedNetPayout = rawNet.multiply(coinsurance).setScale(2, RoundingMode.HALF_UP);
    }

    @Serial
    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        in.defaultReadObject();
        in.registerValidation(this::recomputeDerivedTotals, 0);
    }

    public boolean requiresSupervisorApproval() {
        return getCachedNetPayout().compareTo(SUPERVISOR_APPROVAL_THRESHOLD) > 0;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getClaimNumber() { return claimNumber; }
    public void setClaimNumber(String claimNumber) { this.claimNumber = claimNumber; }
    public PolicyHolder getPolicyHolder() { return policyHolder; }
    public void setPolicyHolder(PolicyHolder policyHolder) {
        this.policyHolder = policyHolder;
        recomputeDerivedTotals();
    }
    public LocalDate getIncidentDate() { return incidentDate; }
    public void setIncidentDate(LocalDate incidentDate) { this.incidentDate = incidentDate; }
    public LocalDate getSubmittedDate() { return submittedDate; }
    public void setSubmittedDate(LocalDate submittedDate) { this.submittedDate = submittedDate; }
    public String getDiagnosisCode() { return diagnosisCode; }
    public void setDiagnosisCode(String diagnosisCode) { this.diagnosisCode = diagnosisCode; }
    public String getProviderName() { return providerName; }
    public void setProviderName(String providerName) { this.providerName = providerName; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public ClaimStatus getStatus() { return status; }
    public void setStatus(ClaimStatus status) { this.status = status; }
    public String getAssignedAdjuster() { return assignedAdjuster; }
    public void setAssignedAdjuster(String assignedAdjuster) { this.assignedAdjuster = assignedAdjuster; }
    public String getDecisionNote() { return decisionNote; }
    public void setDecisionNote(String decisionNote) { this.decisionNote = decisionNote; }
    public String getExternalRef() { return externalRef; }
    public void setExternalRef(String externalRef) { this.externalRef = externalRef; }
    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    public List<ClaimLineItem> getLineItems() { return lineItems; }
    public void setLineItems(List<ClaimLineItem> lineItems) {
        this.lineItems = lineItems != null ? lineItems : new ArrayList<>();
        recomputeDerivedTotals();
    }

    public BigDecimal getCachedTotalBilled() {
        if (cachedTotalBilled == null) recomputeDerivedTotals();
        return cachedTotalBilled;
    }

    public BigDecimal getCachedTotalAllowed() {
        if (cachedTotalAllowed == null) recomputeDerivedTotals();
        return cachedTotalAllowed;
    }

    public BigDecimal getCachedNetPayout() {
        if (cachedNetPayout == null) recomputeDerivedTotals();
        return cachedNetPayout;
    }
}
