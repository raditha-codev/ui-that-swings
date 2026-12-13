package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class PolicyHolder implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010103L;

    private Long id;
    private String policyNumber;
    private String fullName;
    private String email;
    private LocalDate policyStartDate;
    private LocalDate policyEndDate;
    private BigDecimal annualLimit;
    private BigDecimal annualDeductible;
    private BigDecimal coinsuranceRate;
    private boolean active;
    private String legacyTierCode;

    private List<Claim> claims = new ArrayList<>();

    public PolicyHolder() {}

    public PolicyHolder(Long id, String policyNumber, String fullName, String email,
                        LocalDate policyStartDate, LocalDate policyEndDate,
                        BigDecimal annualLimit, BigDecimal annualDeductible,
                        BigDecimal coinsuranceRate, boolean active) {
        this.id = id;
        this.policyNumber = policyNumber;
        this.fullName = fullName;
        this.email = email;
        this.policyStartDate = policyStartDate;
        this.policyEndDate = policyEndDate;
        this.annualLimit = annualLimit;
        this.annualDeductible = annualDeductible;
        this.coinsuranceRate = coinsuranceRate;
        this.active = active;
    }

    public BigDecimal computeApprovedAndPaidTotal() {
        BigDecimal total = BigDecimal.ZERO;
        if (claims != null) {
            for (Claim c : claims) {
                if (c.getStatus() == ClaimStatus.APPROVED || c.getStatus() == ClaimStatus.PAID) {
                    total = total.add(c.getCachedNetPayout());
                }
            }
        }
        return total;
    }

    public BigDecimal computeRemainingAnnualLimit() {
        if (annualLimit == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal rem = annualLimit.subtract(computeApprovedAndPaidTotal());
        return rem.compareTo(BigDecimal.ZERO) > 0 ? rem : BigDecimal.ZERO;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPolicyNumber() { return policyNumber; }
    public void setPolicyNumber(String policyNumber) { this.policyNumber = policyNumber; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public LocalDate getPolicyStartDate() { return policyStartDate; }
    public void setPolicyStartDate(LocalDate policyStartDate) { this.policyStartDate = policyStartDate; }
    public LocalDate getPolicyEndDate() { return policyEndDate; }
    public void setPolicyEndDate(LocalDate policyEndDate) { this.policyEndDate = policyEndDate; }
    public BigDecimal getAnnualLimit() { return annualLimit; }
    public void setAnnualLimit(BigDecimal annualLimit) { this.annualLimit = annualLimit; }
    public BigDecimal getAnnualDeductible() { return annualDeductible; }
    public void setAnnualDeductible(BigDecimal annualDeductible) { this.annualDeductible = annualDeductible; }
    public BigDecimal getCoinsuranceRate() { return coinsuranceRate; }
    public void setCoinsuranceRate(BigDecimal coinsuranceRate) { this.coinsuranceRate = coinsuranceRate; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public String getLegacyTierCode() { return legacyTierCode; }
    public void setLegacyTierCode(String legacyTierCode) { this.legacyTierCode = legacyTierCode; }
    public List<Claim> getClaims() { return claims; }
    public void setClaims(List<Claim> claims) { this.claims = claims != null ? claims : new ArrayList<>(); }

    @Override
    public String toString() {
        return policyNumber + " - " + fullName;
    }
}
