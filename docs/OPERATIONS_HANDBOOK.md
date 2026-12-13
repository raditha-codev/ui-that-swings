# ClaimsDesk Operations Handbook

*Last reviewed: October 2022 (Ops & Actuarial Team)*

## Day-to-Day Processing

1. **Intake & Assignment:** New claims enter as `DRAFT` or `SUBMITTED`. Adjusters pick up claims from the queue and may reassign claims among themselves when balancing workload.
2. **Line-Item Adjudication:** Each procedure line carries billed and allowed amounts. Net payout is calculated from approved lines after applying the policyholder's `annual_deductible` and `coinsurance_rate`.
3. **Approval Thresholds:** Any claim with an estimated net payout above **$5,000** requires `SUPERVISOR` sign-off.
4. **Supporting Documents & Notes:** Adjusters attach provider invoices, pre-authorizations, or medical reports and record review notes on the claim before approval.
5. **Queue Reporting:** Operations leads export the filtered claims queue to CSV at the end of each shift for reconciliation.

## Policy Tiers & Actuarial Reserves

- Policyholders are tagged with a `legacy_tier_code` (`GOLD`, `SILVER`, `STANDARD`).
- End-of-day reserve projections use `LegacyReserveEstimator` (combining billed amount, `annual_deductible`, and tier factor) and are triggered from **Tools -> Recalculate Actuarial Reserves** followed by **Tools -> Sync Legacy Mainframe Ledger**.
- Claims migrated from the legacy AS/400 ledger retain their `external_ref` identifier for finance reconciliation.
