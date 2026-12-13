package com.claimsdesk.server;

import com.claimsdesk.protocol.*;

import java.math.BigDecimal;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

public class ClaimsRepository {
    private final String jdbcUrl;

    public ClaimsRepository(String jdbcUrl) {
        this.jdbcUrl = jdbcUrl;
        initSchema();
        seedIfEmpty();
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, "sa", "");
    }

    private void initSchema() {
        try (Connection c = connect(); Statement s = c.createStatement()) {
            s.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    username VARCHAR(64) PRIMARY KEY,
                    password VARCHAR(128) NOT NULL,
                    display_name VARCHAR(128) NOT NULL,
                    role VARCHAR(32) NOT NULL
                )
            """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS policyholders (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    policy_number VARCHAR(32) UNIQUE NOT NULL,
                    full_name VARCHAR(128) NOT NULL,
                    email VARCHAR(128) NOT NULL,
                    policy_start_date DATE NOT NULL,
                    policy_end_date DATE NOT NULL,
                    annual_limit DECIMAL(12,2) NOT NULL,
                    annual_deductible DECIMAL(12,2) NOT NULL,
                    coinsurance_rate DECIMAL(5,4) NOT NULL,
                    active BOOLEAN NOT NULL,
                    legacy_tier_code VARCHAR(16)
                )
            """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS claims (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    claim_number VARCHAR(32) UNIQUE NOT NULL,
                    policyholder_id BIGINT NOT NULL,
                    incident_date DATE NOT NULL,
                    submitted_date DATE,
                    diagnosis_code VARCHAR(32) NOT NULL,
                    provider_name VARCHAR(128) NOT NULL,
                    summary VARCHAR(512) NOT NULL,
                    status VARCHAR(32) NOT NULL,
                    assigned_adjuster VARCHAR(64),
                    decision_note VARCHAR(512),
                    external_ref VARCHAR(64),
                    version INT NOT NULL DEFAULT 1,
                    updated_at TIMESTAMP NOT NULL,
                    FOREIGN KEY (policyholder_id) REFERENCES policyholders(id)
                )
            """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS claim_line_items (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    claim_id BIGINT NOT NULL,
                    procedure_code VARCHAR(32) NOT NULL,
                    description VARCHAR(256) NOT NULL,
                    billed_amount DECIMAL(12,2) NOT NULL,
                    allowed_amount DECIMAL(12,2) NOT NULL,
                    deductible_applied DECIMAL(12,2) NOT NULL,
                    approved BOOLEAN NOT NULL,
                    rejection_reason VARCHAR(256),
                    FOREIGN KEY (claim_id) REFERENCES claims(id) ON DELETE CASCADE
                )
            """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS audit_log (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    claim_id BIGINT NOT NULL,
                    occurred_at TIMESTAMP NOT NULL,
                    actor VARCHAR(64) NOT NULL,
                    action VARCHAR(64) NOT NULL,
                    from_status VARCHAR(32),
                    to_status VARCHAR(32),
                    note VARCHAR(512),
                    FOREIGN KEY (claim_id) REFERENCES claims(id) ON DELETE CASCADE
                )
            """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS claim_notes (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    claim_id BIGINT NOT NULL,
                    author VARCHAR(64) NOT NULL,
                    created_at TIMESTAMP NOT NULL,
                    body VARCHAR(1024) NOT NULL,
                    internal_only BOOLEAN NOT NULL DEFAULT TRUE,
                    FOREIGN KEY (claim_id) REFERENCES claims(id) ON DELETE CASCADE
                )
            """);
            s.execute("""
                CREATE TABLE IF NOT EXISTS claim_documents (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    claim_id BIGINT NOT NULL,
                    file_name VARCHAR(256) NOT NULL,
                    document_type VARCHAR(32) NOT NULL,
                    uploaded_by VARCHAR(64) NOT NULL,
                    uploaded_at TIMESTAMP NOT NULL,
                    size_bytes BIGINT NOT NULL,
                    checksum VARCHAR(64),
                    FOREIGN KEY (claim_id) REFERENCES claims(id) ON DELETE CASCADE
                )
            """);
            s.execute("ALTER TABLE policyholders ADD COLUMN IF NOT EXISTS legacy_tier_code VARCHAR(16)");
            s.execute("ALTER TABLE claims ADD COLUMN IF NOT EXISTS external_ref VARCHAR(64)");
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize schema", e);
        }
    }

    private void seedIfEmpty() {
        try (Connection c = connect();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM users")) {
            rs.next();
            if (rs.getInt(1) > 0) return;

            c.setAutoCommit(false);
            try {
                insertUser(c, "adjuster1", "pass123", "Nimal Perera", UserRole.ADJUSTER);
                insertUser(c, "adjuster2", "pass123", "Kavindi Silva", UserRole.ADJUSTER);
                insertUser(c, "supervisor1", "pass123", "Rohan Fernando", UserRole.SUPERVISOR);

                long p1 = insertPolicyHolder(c, "POL-2026-1001", "Anura Jayasinghe", "anura.j@example.com",
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                        new BigDecimal("50000.00"), new BigDecimal("500.00"), new BigDecimal("0.80"), true, "GOLD");
                long p2 = insertPolicyHolder(c, "POL-2026-1002", "Dilani Wickramasinghe", "dilani.w@example.com",
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                        new BigDecimal("25000.00"), new BigDecimal("1000.00"), new BigDecimal("0.85"), true, "SILVER");
                long p3 = insertPolicyHolder(c, "POL-2026-1003", "Suresh Kumar", "suresh.k@example.com",
                        LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
                        new BigDecimal("15000.00"), new BigDecimal("250.00"), new BigDecimal("0.90"), true, "STANDARD");
                long p4 = insertPolicyHolder(c, "POL-2025-0999", "Farah Nazir", "farah.n@example.com",
                        LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31),
                        new BigDecimal("20000.00"), new BigDecimal("500.00"), new BigDecimal("0.80"), false, "STANDARD");

                long c1 = insertSeedClaim(c, "CLM-2026-0001", p1, LocalDate.of(2026, 2, 10), LocalDate.of(2026, 2, 12),
                        "ICD-M54.5", "Lanka Hospitals", "Lumbar spine MRI and physiotherapy",
                        ClaimStatus.IN_REVIEW, "adjuster1", null,
                        List.of(
                                new ClaimLineItem(null, "CPT-72148", "Lumbar spine MRI", new BigDecimal("1800.00"), new BigDecimal("1500.00"), new BigDecimal("250.00"), true, null),
                                new ClaimLineItem(null, "CPT-97110", "Therapeutic exercises (6 sessions)", new BigDecimal("900.00"), new BigDecimal("750.00"), BigDecimal.ZERO, true, null)
                        ));
                insertAudit(c, c1, "adjuster1", "CREATED", null, ClaimStatus.DRAFT, "Initial claim intake");
                insertAudit(c, c1, "adjuster1", "SUBMITTED", ClaimStatus.DRAFT, ClaimStatus.SUBMITTED, "Submitted with invoices");
                insertAudit(c, c1, "adjuster1", "STARTED_REVIEW", ClaimStatus.SUBMITTED, ClaimStatus.IN_REVIEW, "Assigned to Nimal Perera");

                long c2 = insertSeedClaim(c, "CLM-2026-0002", p1, LocalDate.of(2026, 3, 4), LocalDate.of(2026, 3, 6),
                        "ICD-I25.10", "Asiri Surgical Hospital", "Cardiac catheterization & stent placement (High Value)",
                        ClaimStatus.IN_REVIEW, "adjuster1", null,
                        List.of(
                                new ClaimLineItem(null, "CPT-92928", "Coronary stent placement", new BigDecimal("18500.00"), new BigDecimal("16000.00"), new BigDecimal("250.00"), true, null),
                                new ClaimLineItem(null, "CPT-99223", "Inpatient ICU care (2 days)", new BigDecimal("4200.00"), new BigDecimal("3600.00"), BigDecimal.ZERO, true, null),
                                new ClaimLineItem(null, "CPT-99999", "Private suite upgrade (non-covered)", new BigDecimal("1200.00"), BigDecimal.ZERO, BigDecimal.ZERO, false, "Excluded by policy terms")
                        ));
                insertAudit(c, c2, "adjuster1", "STARTED_REVIEW", ClaimStatus.SUBMITTED, ClaimStatus.IN_REVIEW, "Flagged for supervisor approval (> $10,000)");

                long c3 = insertSeedClaim(c, "CLM-2026-0003", p2, LocalDate.of(2026, 1, 18), LocalDate.of(2026, 1, 20),
                        "ICD-S83.51", "Nawaloka Hospital", "ACL reconstruction surgery",
                        ClaimStatus.PAID, "adjuster2", "Verified operative report and paid via EFT",
                        List.of(
                                new ClaimLineItem(null, "CPT-29888", "Arthroscopic ACL repair", new BigDecimal("11000.00"), new BigDecimal("9500.00"), new BigDecimal("1000.00"), true, null)
                        ));
                insertAudit(c, c3, "supervisor1", "APPROVED", ClaimStatus.IN_REVIEW, ClaimStatus.APPROVED, "Approved within annual limit");
                insertAudit(c, c3, "supervisor1", "MARKED_PAID", ClaimStatus.APPROVED, ClaimStatus.PAID, "Disbursed via EFT #88412");

                long c4 = insertSeedClaim(c, "CLM-2026-0004", p3, LocalDate.of(2026, 4, 2), LocalDate.of(2026, 4, 3),
                        "ICD-K80.20", "Durdans Hospital", "Laparoscopic cholecystectomy",
                        ClaimStatus.APPROVED, "adjuster2", "Approved by supervisor",
                        List.of(
                                new ClaimLineItem(null, "CPT-47562", "Laparoscopic cholecystectomy", new BigDecimal("13500.00"), new BigDecimal("12500.00"), new BigDecimal("250.00"), true, null)
                        ));
                insertAudit(c, c4, "supervisor1", "APPROVED", ClaimStatus.IN_REVIEW, ClaimStatus.APPROVED, "High-value surgical claim approved");

                long c5 = insertSeedClaim(c, "CLM-2026-0005", p3, LocalDate.of(2026, 5, 11), LocalDate.of(2026, 5, 12),
                        "ICD-J18.9", "Durdans Hospital", "Inpatient pneumonia treatment (near policy annual cap)",
                        ClaimStatus.IN_REVIEW, "adjuster1", null,
                        List.of(
                                new ClaimLineItem(null, "CPT-99222", "Inpatient stay (4 days)", new BigDecimal("6500.00"), new BigDecimal("6000.00"), BigDecimal.ZERO, true, null)
                        ));
                insertAudit(c, c5, "adjuster1", "STARTED_REVIEW", ClaimStatus.SUBMITTED, ClaimStatus.IN_REVIEW, "Checking remaining annual limit ($15,000 cap)");

                long c6 = insertSeedClaim(c, "CLM-2026-0006", p2, LocalDate.of(2026, 5, 18), null,
                        "ICD-H25.9", "Eye Care Centre", "Cataract consultation & lens quote",
                        ClaimStatus.DRAFT, "adjuster2", null,
                        List.of(
                                new ClaimLineItem(null, "CPT-92004", "Comprehensive eye exam", new BigDecimal("350.00"), new BigDecimal("300.00"), BigDecimal.ZERO, true, null)
                        ));
                insertAudit(c, c6, "adjuster2", "CREATED", null, ClaimStatus.DRAFT, "Awaiting supporting diagnostic report");

                long c7 = insertSeedClaim(c, "CLM-2026-0007", p4, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 2),
                        "ICD-J06.9", "City Medical Clinic", "Outpatient respiratory consult (expired policy)",
                        ClaimStatus.DENIED, "adjuster1", "Incident date outside active policy coverage period",
                        List.of(
                                new ClaimLineItem(null, "CPT-99213", "Office visit", new BigDecimal("220.00"), new BigDecimal("180.00"), BigDecimal.ZERO, false, "Policy inactive on incident date")
                        ));
                insertAudit(c, c7, "adjuster1", "DENIED", ClaimStatus.IN_REVIEW, ClaimStatus.DENIED, "Incident date outside active policy coverage period");

                long c8 = insertSeedClaim(c, "CLM-2026-0008", p2, LocalDate.of(2026, 5, 22), LocalDate.of(2026, 5, 23),
                        "ICD-S52.50", "Lanka Hospitals", "Distal radius fracture casting & X-ray",
                        ClaimStatus.SUBMITTED, null, null,
                        List.of(
                                new ClaimLineItem(null, "CPT-73110", "Wrist X-ray complete", new BigDecimal("420.00"), new BigDecimal("380.00"), BigDecimal.ZERO, true, null),
                                new ClaimLineItem(null, "CPT-25600", "Closed fracture treatment", new BigDecimal("1600.00"), new BigDecimal("1400.00"), BigDecimal.ZERO, true, null)
                        ));
                insertAudit(c, c8, "adjuster2", "SUBMITTED", ClaimStatus.DRAFT, ClaimStatus.SUBMITTED, "New intake awaiting assignment");

                insertSeedNote(c, c1, "adjuster1", "Radiology invoice verified against Lanka Hospitals tariff sheet.", true);
                insertSeedNote(c, c2, "adjuster1", "Escalating to supervisor1 — stent + ICU net payout exceeds $10k.", true);
                insertSeedNote(c, c2, "supervisor1", "Checked pre-authorization letter; waiting on final itemized bill.", false);
                insertSeedNote(c, c5, "adjuster1", "Policyholder already used $11,025 of $15,000 cap on CLM-2026-0004.", true);

                insertSeedDocument(c, c1, "lanka_hospitals_mri_inv_4410.pdf", "INVOICE", "adjuster1", 248320L, "sha256:9f2a10c4");
                insertSeedDocument(c, c2, "asiri_cath_lab_report.pdf", "MEDICAL_REPORT", "adjuster1", 512040L, "sha256:4b81de77");
                insertSeedDocument(c, c2, "preauth_2026_0301.pdf", "PRE_AUTH", "adjuster1", 104800L, "sha256:1c77ab02");
                insertSeedDocument(c, c3, "nawaloka_eft_88412.pdf", "INVOICE", "supervisor1", 91200L, "sha256:7d99ef11");
                insertSeedDocument(c, c5, "durdans_inpatient_summary.pdf", "MEDICAL_REPORT", "adjuster1", 331900L, "sha256:5e44bc29");

                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw e;
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to seed database", e);
        }
    }

    private void insertUser(Connection c, String u, String p, String dn, UserRole r) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO users VALUES (?, ?, ?, ?)")) {
            ps.setString(1, u);
            ps.setString(2, p);
            ps.setString(3, dn);
            ps.setString(4, r.name());
            ps.executeUpdate();
        }
    }

    private long insertPolicyHolder(Connection c, String policyNo, String name, String email,
                                    LocalDate start, LocalDate end, BigDecimal limit,
                                    BigDecimal deductible, BigDecimal coinsurance, boolean active, String legacyTierCode) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO policyholders (policy_number, full_name, email, policy_start_date, policy_end_date, annual_limit, annual_deductible, coinsurance_rate, active, legacy_tier_code) VALUES (?,?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, policyNo);
            ps.setString(2, name);
            ps.setString(3, email);
            ps.setDate(4, java.sql.Date.valueOf(start));
            ps.setDate(5, java.sql.Date.valueOf(end));
            ps.setBigDecimal(6, limit);
            ps.setBigDecimal(7, deductible);
            ps.setBigDecimal(8, coinsurance);
            ps.setBoolean(9, active);
            ps.setString(10, legacyTierCode);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private void insertSeedNote(Connection c, long claimId, String author, String body, boolean internalOnly) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO claim_notes (claim_id, author, created_at, body, internal_only) VALUES (?,?,?,?,?)")) {
            ps.setLong(1, claimId);
            ps.setString(2, author);
            ps.setTimestamp(3, Timestamp.from(Instant.now()));
            ps.setString(4, body);
            ps.setBoolean(5, internalOnly);
            ps.executeUpdate();
        }
    }

    private void insertSeedDocument(Connection c, long claimId, String fileName, String docType,
                                    String uploadedBy, long sizeBytes, String checksum) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO claim_documents (claim_id, file_name, document_type, uploaded_by, uploaded_at, size_bytes, checksum) VALUES (?,?,?,?,?,?,?)")) {
            ps.setLong(1, claimId);
            ps.setString(2, fileName);
            ps.setString(3, docType);
            ps.setString(4, uploadedBy);
            ps.setTimestamp(5, Timestamp.from(Instant.now()));
            ps.setLong(6, sizeBytes);
            ps.setString(7, checksum);
            ps.executeUpdate();
        }
    }

    private long insertSeedClaim(Connection c, String claimNo, long phId, LocalDate incident, LocalDate submitted,
                                 String diag, String provider, String summary, ClaimStatus status,
                                 String adjuster, String note, List<ClaimLineItem> items) throws SQLException {
        long claimId;
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO claims (claim_number, policyholder_id, incident_date, submitted_date, diagnosis_code, provider_name, summary, status, assigned_adjuster, decision_note, version, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,1,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, claimNo);
            ps.setLong(2, phId);
            ps.setDate(3, java.sql.Date.valueOf(incident));
            if (submitted != null) ps.setDate(4, java.sql.Date.valueOf(submitted)); else ps.setNull(4, Types.DATE);
            ps.setString(5, diag);
            ps.setString(6, provider);
            ps.setString(7, summary);
            ps.setString(8, status.name());
            ps.setString(9, adjuster);
            ps.setString(10, note);
            ps.setTimestamp(11, Timestamp.from(Instant.now()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                claimId = keys.getLong(1);
            }
        }
        insertLineItems(c, claimId, items);
        return claimId;
    }

    private void insertLineItems(Connection c, long claimId, List<ClaimLineItem> items) throws SQLException {
        if (items == null) return;
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO claim_line_items (claim_id, procedure_code, description, billed_amount, allowed_amount, deductible_applied, approved, rejection_reason) VALUES (?,?,?,?,?,?,?,?)")) {
            for (ClaimLineItem li : items) {
                ps.setLong(1, claimId);
                ps.setString(2, li.getProcedureCode());
                ps.setString(3, li.getDescription());
                ps.setBigDecimal(4, li.getBilledAmount());
                ps.setBigDecimal(5, li.getAllowedAmount());
                ps.setBigDecimal(6, li.getDeductibleApplied());
                ps.setBoolean(7, li.isApproved());
                ps.setString(8, li.getRejectionReason());
                ps.executeUpdate();
            }
        }
    }

    public void insertAudit(Connection c, long claimId, String actor, String action,
                            ClaimStatus from, ClaimStatus to, String note) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO audit_log (claim_id, occurred_at, actor, action, from_status, to_status, note) VALUES (?,?,?,?,?,?,?)")) {
            ps.setLong(1, claimId);
            ps.setTimestamp(2, Timestamp.from(Instant.now()));
            ps.setString(3, actor);
            ps.setString(4, action);
            ps.setString(5, from != null ? from.name() : null);
            ps.setString(6, to != null ? to.name() : null);
            ps.setString(7, note);
            ps.executeUpdate();
        }
    }

    public Optional<SessionInfo> authenticate(String username, String password) {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("SELECT display_name, role FROM users WHERE username = ? AND password = ?")) {
            ps.setString(1, username);
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new SessionInfo(
                            UUID.randomUUID().toString(),
                            username,
                            rs.getString("display_name"),
                            UserRole.valueOf(rs.getString("role")),
                            Instant.now()));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return Optional.empty();
    }

    public List<PolicyHolder> listPolicyHoldersWithClaims() {
        try (Connection c = connect()) {
            Map<Long, PolicyHolder> phMap = loadAllPolicyHolders(c);
            loadAllClaimsLinked(c, phMap);
            return new ArrayList<>(phMap.values());
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<PolicyHolder> findPolicyHolder(long id) {
        return listPolicyHoldersWithClaims().stream().filter(p -> p.getId().equals(id)).findFirst();
    }

    public List<Claim> listClaims(ClaimStatus statusFilter, String query, boolean highValueOnly) {
        return listClaims(statusFilter, query, highValueOnly, null);
    }

    public List<Claim> listClaims(ClaimStatus statusFilter, String query, boolean highValueOnly, String assignedTo) {
        try (Connection c = connect()) {
            Map<Long, PolicyHolder> phMap = loadAllPolicyHolders(c);
            List<Claim> all = loadAllClaimsLinked(c, phMap);
            List<Claim> filtered = new ArrayList<>();
            String q = query != null ? query.trim().toLowerCase() : "";
            String assignee = assignedTo != null ? assignedTo.trim() : "";
            for (Claim cl : all) {
                if (statusFilter != null && cl.getStatus() != statusFilter) continue;
                if (highValueOnly && !cl.requiresSupervisorApproval()) continue;
                if (!assignee.isEmpty() && !assignee.equals(cl.getAssignedAdjuster())) continue;
                if (!q.isEmpty()) {
                    boolean match = (cl.getClaimNumber() != null && cl.getClaimNumber().toLowerCase().contains(q))
                            || (cl.getSummary() != null && cl.getSummary().toLowerCase().contains(q))
                            || (cl.getProviderName() != null && cl.getProviderName().toLowerCase().contains(q))
                            || (cl.getPolicyHolder() != null && (
                                    cl.getPolicyHolder().getFullName().toLowerCase().contains(q)
                                    || cl.getPolicyHolder().getPolicyNumber().toLowerCase().contains(q)));
                    if (!match) continue;
                }
                filtered.add(cl);
            }
            return filtered;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Optional<Claim> findClaimById(long claimId) {
        try (Connection c = connect()) {
            Map<Long, PolicyHolder> phMap = loadAllPolicyHolders(c);
            List<Claim> all = loadAllClaimsLinked(c, phMap);
            return all.stream().filter(cl -> cl.getId().equals(claimId)).findFirst();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Claim saveClaim(Claim claim, String actor) throws OptimisticLockConflictException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                long claimId;
                if (claim.getId() == null) {
                    String claimNo = (claim.getClaimNumber() != null && !claim.getClaimNumber().isBlank())
                            ? claim.getClaimNumber()
                            : generateNextClaimNumber(c);
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO claims (claim_number, policyholder_id, incident_date, submitted_date, diagnosis_code, provider_name, summary, status, assigned_adjuster, decision_note, version, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,1,?)",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ps.setString(1, claimNo);
                        ps.setLong(2, claim.getPolicyHolder().getId());
                        ps.setDate(3, java.sql.Date.valueOf(claim.getIncidentDate()));
                        if (claim.getSubmittedDate() != null) ps.setDate(4, java.sql.Date.valueOf(claim.getSubmittedDate()));
                        else ps.setNull(4, Types.DATE);
                        ps.setString(5, claim.getDiagnosisCode());
                        ps.setString(6, claim.getProviderName());
                        ps.setString(7, claim.getSummary());
                        ps.setString(8, ClaimStatus.DRAFT.name());
                        ps.setString(9, claim.getAssignedAdjuster() != null ? claim.getAssignedAdjuster() : actor);
                        ps.setString(10, claim.getDecisionNote());
                        ps.setTimestamp(11, Timestamp.from(Instant.now()));
                        ps.executeUpdate();
                        try (ResultSet keys = ps.getGeneratedKeys()) {
                            keys.next();
                            claimId = keys.getLong(1);
                        }
                    }
                    insertLineItems(c, claimId, claim.getLineItems());
                    insertAudit(c, claimId, actor, "CREATED", null, ClaimStatus.DRAFT, "Created claim " + claimNo);
                } else {
                    claimId = claim.getId();
                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE claims SET policyholder_id=?, incident_date=?, diagnosis_code=?, provider_name=?, summary=?, assigned_adjuster=?, version=version+1, updated_at=? WHERE id=? AND version=?")) {
                        ps.setLong(1, claim.getPolicyHolder().getId());
                        ps.setDate(2, java.sql.Date.valueOf(claim.getIncidentDate()));
                        ps.setString(3, claim.getDiagnosisCode());
                        ps.setString(4, claim.getProviderName());
                        ps.setString(5, claim.getSummary());
                        ps.setString(6, claim.getAssignedAdjuster());
                        ps.setTimestamp(7, Timestamp.from(Instant.now()));
                        ps.setLong(8, claimId);
                        ps.setInt(9, claim.getVersion());
                        int updated = ps.executeUpdate();
                        if (updated == 0) {
                            c.rollback();
                            throw new OptimisticLockConflictException("Claim " + claimId + " was modified by another user (expected version " + claim.getVersion() + ")");
                        }
                    }
                    try (PreparedStatement del = c.prepareStatement("DELETE FROM claim_line_items WHERE claim_id=?")) {
                        del.setLong(1, claimId);
                        del.executeUpdate();
                    }
                    insertLineItems(c, claimId, claim.getLineItems());
                    insertAudit(c, claimId, actor, "UPDATED", claim.getStatus(), claim.getStatus(), "Updated claim details / line items");
                }
                c.commit();
                return findClaimById(claimId).orElseThrow();
            } catch (OptimisticLockConflictException e) {
                throw e;
            } catch (Exception e) {
                c.rollback();
                throw new RuntimeException(e);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Claim updateClaimStatus(long claimId, int expectedVersion, ClaimStatus fromStatus,
                                   ClaimStatus targetStatus, String note, String actor)
            throws OptimisticLockConflictException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                String sql = targetStatus == ClaimStatus.SUBMITTED
                        ? "UPDATE claims SET status=?, submitted_date=COALESCE(submitted_date, CURRENT_DATE), decision_note=?, version=version+1, updated_at=? WHERE id=? AND version=?"
                        : "UPDATE claims SET status=?, decision_note=?, version=version+1, updated_at=? WHERE id=? AND version=?";
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setString(1, targetStatus.name());
                    ps.setString(2, note);
                    ps.setTimestamp(3, Timestamp.from(Instant.now()));
                    ps.setLong(4, claimId);
                    ps.setInt(5, expectedVersion);
                    if (ps.executeUpdate() == 0) {
                        c.rollback();
                        throw new OptimisticLockConflictException("Claim " + claimId + " version conflict (expected " + expectedVersion + ")");
                    }
                }
                insertAudit(c, claimId, actor, "TRANSITION_" + targetStatus.name(), fromStatus, targetStatus, note);
                c.commit();
                return findClaimById(claimId).orElseThrow();
            } catch (OptimisticLockConflictException e) {
                throw e;
            } catch (Exception e) {
                c.rollback();
                throw new RuntimeException(e);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public boolean userExists(String username) {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("SELECT 1 FROM users WHERE username = ?")) {
            ps.setString(1, username);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public Claim assignClaim(long claimId, int expectedVersion, String targetAdjuster, String actor)
            throws OptimisticLockConflictException {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement(
                        "UPDATE claims SET assigned_adjuster=?, version=version+1, updated_at=? WHERE id=? AND version=?")) {
                    if (targetAdjuster == null || targetAdjuster.isBlank()) {
                        ps.setNull(1, Types.VARCHAR);
                    } else {
                        ps.setString(1, targetAdjuster);
                    }
                    ps.setTimestamp(2, Timestamp.from(Instant.now()));
                    ps.setLong(3, claimId);
                    ps.setInt(4, expectedVersion);
                    if (ps.executeUpdate() == 0) {
                        c.rollback();
                        throw new OptimisticLockConflictException("Claim " + claimId + " version conflict (expected " + expectedVersion + ")");
                    }
                }
                String note = (targetAdjuster == null || targetAdjuster.isBlank())
                        ? "Unassigned claim"
                        : "Assigned to " + targetAdjuster;
                insertAudit(c, claimId, actor, "ASSIGNED", null, null, note);
                c.commit();
                return findClaimById(claimId).orElseThrow();
            } catch (OptimisticLockConflictException e) {
                throw e;
            } catch (Exception e) {
                c.rollback();
                throw new RuntimeException(e);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<ClaimNote> listNotes(long claimId) {
        List<ClaimNote> notes = new ArrayList<>();
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM claim_notes WHERE claim_id=? ORDER BY id ASC")) {
            ps.setLong(1, claimId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    notes.add(new ClaimNote(
                            rs.getLong("id"),
                            rs.getLong("claim_id"),
                            rs.getString("author"),
                            rs.getTimestamp("created_at").toInstant(),
                            rs.getString("body"),
                            rs.getBoolean("internal_only")
                    ));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return notes;
    }

    public ClaimNote addNote(long claimId, String author, String body, boolean internalOnly) {
        Instant now = Instant.now();
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement(
                     "INSERT INTO claim_notes (claim_id, author, created_at, body, internal_only) VALUES (?,?,?,?,?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, claimId);
            ps.setString(2, author);
            ps.setTimestamp(3, Timestamp.from(now));
            ps.setString(4, body);
            ps.setBoolean(5, internalOnly);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return new ClaimNote(keys.getLong(1), claimId, author, now, body, internalOnly);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public List<ClaimDocument> listDocuments(long claimId) {
        List<ClaimDocument> docs = new ArrayList<>();
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM claim_documents WHERE claim_id=? ORDER BY id ASC")) {
            ps.setLong(1, claimId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    docs.add(new ClaimDocument(
                            rs.getLong("id"),
                            rs.getLong("claim_id"),
                            rs.getString("file_name"),
                            rs.getString("document_type"),
                            rs.getString("uploaded_by"),
                            rs.getTimestamp("uploaded_at").toInstant(),
                            rs.getLong("size_bytes"),
                            rs.getString("checksum")
                    ));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return docs;
    }

    public Optional<ClaimDocument> findDocumentById(long docId) {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM claim_documents WHERE id=?")) {
            ps.setLong(1, docId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(new ClaimDocument(
                            rs.getLong("id"),
                            rs.getLong("claim_id"),
                            rs.getString("file_name"),
                            rs.getString("document_type"),
                            rs.getString("uploaded_by"),
                            rs.getTimestamp("uploaded_at").toInstant(),
                            rs.getLong("size_bytes"),
                            rs.getString("checksum")
                    ));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return Optional.empty();
    }

    public ClaimDocument addDocument(ClaimDocument doc, String actor) {
        Instant now = Instant.now();
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                long docId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO claim_documents (claim_id, file_name, document_type, uploaded_by, uploaded_at, size_bytes, checksum) VALUES (?,?,?,?,?,?,?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setLong(1, doc.getClaimId());
                    ps.setString(2, doc.getFileName());
                    ps.setString(3, doc.getDocumentType());
                    ps.setString(4, actor);
                    ps.setTimestamp(5, Timestamp.from(now));
                    ps.setLong(6, doc.getSizeBytes());
                    ps.setString(7, doc.getChecksum());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        keys.next();
                        docId = keys.getLong(1);
                    }
                }
                insertAudit(c, doc.getClaimId(), actor, "DOCUMENT_ADDED", null, null,
                        "Attached " + doc.getDocumentType() + ": " + doc.getFileName());
                c.commit();
                return new ClaimDocument(docId, doc.getClaimId(), doc.getFileName(), doc.getDocumentType(),
                        actor, now, doc.getSizeBytes(), doc.getChecksum());
            } catch (Exception e) {
                c.rollback();
                throw new RuntimeException(e);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void deleteDocument(long docId, long claimId, String fileName, String actor) {
        try (Connection c = connect()) {
            c.setAutoCommit(false);
            try {
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM claim_documents WHERE id=?")) {
                    ps.setLong(1, docId);
                    ps.executeUpdate();
                }
                insertAudit(c, claimId, actor, "DOCUMENT_REMOVED", null, null, "Removed document: " + fileName);
                c.commit();
            } catch (Exception e) {
                c.rollback();
                throw new RuntimeException(e);
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public PolicyHolder updatePolicyHolder(long policyHolderId, BigDecimal annualLimit, boolean active) {
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE policyholders SET annual_limit=?, active=? WHERE id=?")) {
            ps.setBigDecimal(1, annualLimit);
            ps.setBoolean(2, active);
            ps.setLong(3, policyHolderId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return findPolicyHolder(policyHolderId).orElseThrow();
    }

    public List<AuditEntry> getAuditLog(long claimId) {
        List<AuditEntry> entries = new ArrayList<>();
        try (Connection c = connect();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM audit_log WHERE claim_id=? ORDER BY id ASC")) {
            ps.setLong(1, claimId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String fromStr = rs.getString("from_status");
                    String toStr = rs.getString("to_status");
                    entries.add(new AuditEntry(
                            rs.getLong("id"),
                            rs.getLong("claim_id"),
                            rs.getTimestamp("occurred_at").toInstant(),
                            rs.getString("actor"),
                            rs.getString("action"),
                            fromStr != null ? ClaimStatus.valueOf(fromStr) : null,
                            toStr != null ? ClaimStatus.valueOf(toStr) : null,
                            rs.getString("note")
                    ));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return entries;
    }

    private String generateNextClaimNumber(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT COUNT(*) + 1 FROM claims")) {
            rs.next();
            return String.format("CLM-2026-%04d", rs.getInt(1));
        }
    }

    private Map<Long, PolicyHolder> loadAllPolicyHolders(Connection c) throws SQLException {
        Map<Long, PolicyHolder> map = new LinkedHashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM policyholders ORDER BY id ASC")) {
            while (rs.next()) {
                PolicyHolder ph = new PolicyHolder(
                        rs.getLong("id"),
                        rs.getString("policy_number"),
                        rs.getString("full_name"),
                        rs.getString("email"),
                        rs.getDate("policy_start_date").toLocalDate(),
                        rs.getDate("policy_end_date").toLocalDate(),
                        rs.getBigDecimal("annual_limit"),
                        rs.getBigDecimal("annual_deductible"),
                        rs.getBigDecimal("coinsurance_rate"),
                        rs.getBoolean("active")
                );
                ph.setLegacyTierCode(rs.getString("legacy_tier_code"));
                map.put(ph.getId(), ph);
            }
        }
        return map;
    }

    private List<Claim> loadAllClaimsLinked(Connection c, Map<Long, PolicyHolder> phMap) throws SQLException {
        Map<Long, List<ClaimLineItem>> itemsByClaim = new HashMap<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM claim_line_items ORDER BY id ASC")) {
            while (rs.next()) {
                long claimId = rs.getLong("claim_id");
                itemsByClaim.computeIfAbsent(claimId, k -> new ArrayList<>()).add(new ClaimLineItem(
                        rs.getLong("id"),
                        rs.getString("procedure_code"),
                        rs.getString("description"),
                        rs.getBigDecimal("billed_amount"),
                        rs.getBigDecimal("allowed_amount"),
                        rs.getBigDecimal("deductible_applied"),
                        rs.getBoolean("approved"),
                        rs.getString("rejection_reason")
                ));
            }
        }

        List<Claim> claims = new ArrayList<>();
        try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT * FROM claims ORDER BY id ASC")) {
            while (rs.next()) {
                Claim cl = new Claim();
                cl.setId(rs.getLong("id"));
                cl.setClaimNumber(rs.getString("claim_number"));
                PolicyHolder ph = phMap.get(rs.getLong("policyholder_id"));
                cl.setPolicyHolder(ph);
                cl.setIncidentDate(rs.getDate("incident_date").toLocalDate());
                java.sql.Date sub = rs.getDate("submitted_date");
                if (sub != null) cl.setSubmittedDate(sub.toLocalDate());
                cl.setDiagnosisCode(rs.getString("diagnosis_code"));
                cl.setProviderName(rs.getString("provider_name"));
                cl.setSummary(rs.getString("summary"));
                cl.setStatus(ClaimStatus.valueOf(rs.getString("status")));
                cl.setAssignedAdjuster(rs.getString("assigned_adjuster"));
                cl.setDecisionNote(rs.getString("decision_note"));
                cl.setExternalRef(rs.getString("external_ref"));
                cl.setVersion(rs.getInt("version"));
                cl.setUpdatedAt(rs.getTimestamp("updated_at").toInstant());
                cl.setLineItems(itemsByClaim.getOrDefault(cl.getId(), new ArrayList<>()));
                cl.recomputeDerivedTotals();
                if (ph != null) {
                    ph.getClaims().add(cl);
                }
                claims.add(cl);
            }
        }
        return claims;
    }

    public static class OptimisticLockConflictException extends Exception {
        public OptimisticLockConflictException(String message) { super(message); }
    }
}
