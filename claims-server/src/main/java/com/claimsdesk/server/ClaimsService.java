package com.claimsdesk.server;

import com.claimsdesk.protocol.*;

import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ClaimsService {
    private final ClaimsRepository repo;
    private final Map<String, SessionInfo> sessions = new ConcurrentHashMap<>();

    public ClaimsService(ClaimsRepository repo) {
        this.repo = repo;
    }

    public ResponseEnvelope handle(RequestEnvelope req) {
        String cid = req.getCorrelationId();
        try {
            if (req.getCommand() == CommandType.LOGIN) {
                String username = (String) req.getParams().get("username");
                String password = (String) req.getParams().get("password");
                Optional<SessionInfo> auth = repo.authenticate(username, password);
                if (auth.isEmpty()) {
                    return ResponseEnvelope.error(cid, ErrorCode.UNAUTHORIZED, "Invalid username or password");
                }
                sessions.put(auth.get().getToken(), auth.get());
                return ResponseEnvelope.ok(cid, auth.get());
            }

            SessionInfo session = req.getSessionToken() != null ? sessions.get(req.getSessionToken()) : null;
            if (session == null) {
                return ResponseEnvelope.error(cid, ErrorCode.UNAUTHORIZED, "Invalid or expired session token");
            }

            return switch (req.getCommand()) {
                case LOGOUT -> {
                    sessions.remove(session.getToken());
                    yield ResponseEnvelope.ok(cid, Boolean.TRUE);
                }
                case LIST_CLAIMS -> handleListClaims(cid, req);
                case GET_CLAIM -> handleGetClaim(cid, req);
                case SAVE_CLAIM -> handleSaveClaim(cid, req, session);
                case TRANSITION_CLAIM -> handleTransitionClaim(cid, req, session);
                case ASSIGN_CLAIM -> handleAssignClaim(cid, req, session);
                case LIST_POLICYHOLDERS -> ResponseEnvelope.ok(cid, repo.listPolicyHoldersWithClaims());
                case GET_POLICYHOLDER -> handleGetPolicyHolder(cid, req);
                case UPDATE_POLICYHOLDER -> handleUpdatePolicyHolder(cid, req, session);
                case GET_AUDIT_LOG -> handleGetAuditLog(cid, req);
                case LIST_NOTES -> handleListNotes(cid, req);
                case ADD_NOTE -> handleAddNote(cid, req, session);
                case LIST_DOCUMENTS -> handleListDocuments(cid, req);
                case ADD_DOCUMENT -> handleAddDocument(cid, req, session);
                case DELETE_DOCUMENT -> handleDeleteDocument(cid, req, session);
                case GET_DASHBOARD_SUMMARY -> handleDashboardSummary(cid);
                case SYNC_LEGACY_LEDGER, RECALCULATE_RESERVES -> ResponseEnvelope.error(
                        cid, ErrorCode.INTERNAL_ERROR,
                        "Command disabled: legacy mainframe bridge decommissioned in 2023");
                case LOGIN -> ResponseEnvelope.error(cid, ErrorCode.INTERNAL_ERROR, "Unexpected state");
            };
        } catch (Exception e) {
            return ResponseEnvelope.error(cid, ErrorCode.INTERNAL_ERROR, "Server error: " + e.getMessage());
        }
    }

    private ResponseEnvelope handleListClaims(String cid, RequestEnvelope req) {
        ClaimStatus status = (ClaimStatus) req.getParams().get("status");
        String query = (String) req.getParams().get("query");
        boolean highValueOnly = Boolean.TRUE.equals(req.getParams().get("highValueOnly"));
        String assignedTo = (String) req.getParams().get("assignedTo");
        return ResponseEnvelope.ok(cid, repo.listClaims(status, query, highValueOnly, assignedTo));
    }

    private ResponseEnvelope handleGetClaim(String cid, RequestEnvelope req) {
        Long id = (Long) req.getParams().get("claimId");
        if (id == null) return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId is required");
        return repo.findClaimById(id)
                .map(c -> ResponseEnvelope.ok(cid, c))
                .orElseGet(() -> ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Claim not found: " + id));
    }

    private ResponseEnvelope handleSaveClaim(String cid, RequestEnvelope req, SessionInfo session) {
        if (!(req.getPayload() instanceof Claim claim)) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "Claim payload is required");
        }
        if (claim.getPolicyHolder() == null || claim.getPolicyHolder().getId() == null) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "PolicyHolder is required");
        }
        if (claim.getIncidentDate() == null || claim.getDiagnosisCode() == null || claim.getDiagnosisCode().isBlank()) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "Incident date and diagnosis code are required");
        }
        if (claim.getLineItems() == null || claim.getLineItems().isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "At least one line item is required");
        }
        if (claim.getId() != null) {
            Optional<Claim> existing = repo.findClaimById(claim.getId());
            if (existing.isEmpty()) {
                return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Claim not found: " + claim.getId());
            }
            if (existing.get().getStatus() == ClaimStatus.PAID || existing.get().getStatus() == ClaimStatus.APPROVED) {
                return ResponseEnvelope.error(cid, ErrorCode.INVALID_TRANSITION, "Cannot edit an APPROVED or PAID claim");
            }
        }
        try {
            Claim saved = repo.saveClaim(claim, session.getUsername());
            return ResponseEnvelope.ok(cid, saved);
        } catch (ClaimsRepository.OptimisticLockConflictException e) {
            return ResponseEnvelope.error(cid, ErrorCode.OPTIMISTIC_LOCK_CONFLICT, e.getMessage());
        }
    }

    private ResponseEnvelope handleTransitionClaim(String cid, RequestEnvelope req, SessionInfo session) {
        Long claimId = (Long) req.getParams().get("claimId");
        Integer expectedVersion = (Integer) req.getParams().get("version");
        ClaimStatus target = (ClaimStatus) req.getParams().get("targetStatus");
        String note = (String) req.getParams().get("note");

        if (claimId == null || expectedVersion == null || target == null) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId, version, and targetStatus are required");
        }

        Optional<Claim> opt = repo.findClaimById(claimId);
        if (opt.isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Claim not found: " + claimId);
        }
        Claim existing = opt.get();

        if (!existing.getStatus().canTransitionTo(target)) {
            return ResponseEnvelope.error(cid, ErrorCode.INVALID_TRANSITION,
                    "Cannot transition claim from " + existing.getStatus() + " to " + target);
        }

        if (target == ClaimStatus.DENIED && (note == null || note.isBlank())) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "A denial reason note is required when denying a claim");
        }

        if (target == ClaimStatus.APPROVED) {
            if (existing.requiresSupervisorApproval() && session.getRole() != UserRole.SUPERVISOR) {
                return ResponseEnvelope.error(cid, ErrorCode.SUPERVISOR_REQUIRED,
                        "Claims with net payout > $" + Claim.SUPERVISOR_APPROVAL_THRESHOLD + " require SUPERVISOR approval");
            }
            PolicyHolder ph = existing.getPolicyHolder();
            if (ph != null) {
                if (!ph.isActive()
                        || existing.getIncidentDate().isBefore(ph.getPolicyStartDate())
                        || existing.getIncidentDate().isAfter(ph.getPolicyEndDate())) {
                    return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR,
                            "Policy " + ph.getPolicyNumber() + " was not active on incident date " + existing.getIncidentDate());
                }
                BigDecimal remaining = ph.computeRemainingAnnualLimit();
                if (existing.getCachedNetPayout().compareTo(remaining) > 0) {
                    return ResponseEnvelope.error(cid, ErrorCode.POLICY_LIMIT_EXCEEDED,
                            "Net payout $" + existing.getCachedNetPayout() + " exceeds remaining annual policy limit $" + remaining);
                }
            }
        }

        try {
            Claim updated = repo.updateClaimStatus(claimId, expectedVersion, existing.getStatus(), target, note, session.getUsername());
            return ResponseEnvelope.ok(cid, updated);
        } catch (ClaimsRepository.OptimisticLockConflictException e) {
            return ResponseEnvelope.error(cid, ErrorCode.OPTIMISTIC_LOCK_CONFLICT, e.getMessage());
        }
    }

    private ResponseEnvelope handleAssignClaim(String cid, RequestEnvelope req, SessionInfo session) {
        Long claimId = (Long) req.getParams().get("claimId");
        Integer expectedVersion = (Integer) req.getParams().get("version");
        String targetAdjuster = (String) req.getParams().get("assignedAdjuster");

        if (claimId == null || expectedVersion == null) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId and version are required");
        }
        Optional<Claim> opt = repo.findClaimById(claimId);
        if (opt.isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Claim not found: " + claimId);
        }
        Claim existing = opt.get();
        if (existing.getStatus() == ClaimStatus.PAID) {
            return ResponseEnvelope.error(cid, ErrorCode.INVALID_TRANSITION, "Cannot reassign a PAID claim");
        }

        String normalizedTarget = (targetAdjuster != null && !targetAdjuster.isBlank()) ? targetAdjuster.trim() : null;
        if (normalizedTarget != null && !repo.userExists(normalizedTarget)) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "Unknown adjuster username: " + normalizedTarget);
        }

        if (session.getRole() != UserRole.SUPERVISOR) {
            boolean selfAssign = session.getUsername().equals(normalizedTarget);
            boolean unassigned = existing.getAssignedAdjuster() == null || existing.getAssignedAdjuster().isBlank();
            boolean claimableStatus = existing.getStatus() == ClaimStatus.SUBMITTED || existing.getStatus() == ClaimStatus.IN_REVIEW;
            if (!selfAssign || !unassigned || !claimableStatus) {
                return ResponseEnvelope.error(cid, ErrorCode.FORBIDDEN,
                        "Adjusters may only self-assign unassigned SUBMITTED or IN_REVIEW claims");
            }
        }

        try {
            Claim updated = repo.assignClaim(claimId, expectedVersion, normalizedTarget, session.getUsername());
            return ResponseEnvelope.ok(cid, updated);
        } catch (ClaimsRepository.OptimisticLockConflictException e) {
            return ResponseEnvelope.error(cid, ErrorCode.OPTIMISTIC_LOCK_CONFLICT, e.getMessage());
        }
    }

    private ResponseEnvelope handleUpdatePolicyHolder(String cid, RequestEnvelope req, SessionInfo session) {
        if (session.getRole() != UserRole.SUPERVISOR) {
            return ResponseEnvelope.error(cid, ErrorCode.FORBIDDEN, "Only SUPERVISOR users may update policyholder limits or status");
        }
        Long id = (Long) req.getParams().get("policyHolderId");
        BigDecimal annualLimit = (BigDecimal) req.getParams().get("annualLimit");
        Boolean active = (Boolean) req.getParams().get("active");
        if (id == null || annualLimit == null || active == null) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "policyHolderId, annualLimit, and active are required");
        }
        if (annualLimit.compareTo(BigDecimal.ZERO) <= 0) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "annualLimit must be positive");
        }
        Optional<PolicyHolder> opt = repo.findPolicyHolder(id);
        if (opt.isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "PolicyHolder not found: " + id);
        }
        BigDecimal alreadyUsed = opt.get().computeApprovedAndPaidTotal();
        if (annualLimit.compareTo(alreadyUsed) < 0) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR,
                    "annualLimit $" + annualLimit + " cannot be below already approved/paid total $" + alreadyUsed);
        }
        return ResponseEnvelope.ok(cid, repo.updatePolicyHolder(id, annualLimit, active));
    }

    private ResponseEnvelope handleListNotes(String cid, RequestEnvelope req) {
        Long claimId = (Long) req.getParams().get("claimId");
        if (claimId == null) return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId is required");
        return ResponseEnvelope.ok(cid, repo.listNotes(claimId));
    }

    private ResponseEnvelope handleAddNote(String cid, RequestEnvelope req, SessionInfo session) {
        Long claimId = (Long) req.getParams().get("claimId");
        String body = (String) req.getParams().get("body");
        boolean internalOnly = !Boolean.FALSE.equals(req.getParams().get("internalOnly"));
        if (claimId == null || body == null || body.isBlank()) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId and non-blank body are required");
        }
        if (body.trim().length() > 1000) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "Note body exceeds 1000 characters");
        }
        if (repo.findClaimById(claimId).isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Claim not found: " + claimId);
        }
        return ResponseEnvelope.ok(cid, repo.addNote(claimId, session.getUsername(), body.trim(), internalOnly));
    }

    private ResponseEnvelope handleListDocuments(String cid, RequestEnvelope req) {
        Long claimId = (Long) req.getParams().get("claimId");
        if (claimId == null) return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId is required");
        return ResponseEnvelope.ok(cid, repo.listDocuments(claimId));
    }

    private static final Set<String> ALLOWED_DOC_TYPES = Set.of("INVOICE", "MEDICAL_REPORT", "PRE_AUTH", "OTHER");

    private ResponseEnvelope handleAddDocument(String cid, RequestEnvelope req, SessionInfo session) {
        if (!(req.getPayload() instanceof ClaimDocument doc)) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "ClaimDocument payload is required");
        }
        if (doc.getClaimId() == null || doc.getFileName() == null || doc.getFileName().isBlank()) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId and fileName are required");
        }
        String docType = doc.getDocumentType() != null ? doc.getDocumentType().trim().toUpperCase() : "OTHER";
        if (!ALLOWED_DOC_TYPES.contains(docType)) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "Unsupported documentType: " + docType);
        }
        if (doc.getSizeBytes() <= 0) {
            return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "sizeBytes must be positive");
        }
        Optional<Claim> opt = repo.findClaimById(doc.getClaimId());
        if (opt.isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Claim not found: " + doc.getClaimId());
        }
        if (opt.get().getStatus() == ClaimStatus.PAID) {
            return ResponseEnvelope.error(cid, ErrorCode.INVALID_TRANSITION, "Cannot attach documents to a PAID claim");
        }
        doc.setDocumentType(docType);
        doc.setFileName(doc.getFileName().trim());
        return ResponseEnvelope.ok(cid, repo.addDocument(doc, session.getUsername()));
    }

    private ResponseEnvelope handleDeleteDocument(String cid, RequestEnvelope req, SessionInfo session) {
        Long docId = (Long) req.getParams().get("documentId");
        if (docId == null) return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "documentId is required");
        Optional<ClaimDocument> optDoc = repo.findDocumentById(docId);
        if (optDoc.isEmpty()) {
            return ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "Document not found: " + docId);
        }
        ClaimDocument doc = optDoc.get();
        Optional<Claim> optClaim = repo.findClaimById(doc.getClaimId());
        if (optClaim.isPresent() && optClaim.get().getStatus() == ClaimStatus.PAID) {
            return ResponseEnvelope.error(cid, ErrorCode.INVALID_TRANSITION, "Cannot delete documents on a PAID claim");
        }
        if (session.getRole() != UserRole.SUPERVISOR && !session.getUsername().equals(doc.getUploadedBy())) {
            return ResponseEnvelope.error(cid, ErrorCode.FORBIDDEN, "Only the uploader or a SUPERVISOR may remove a document");
        }
        repo.deleteDocument(docId, doc.getClaimId(), doc.getFileName(), session.getUsername());
        return ResponseEnvelope.ok(cid, Boolean.TRUE);
    }

    private ResponseEnvelope handleGetPolicyHolder(String cid, RequestEnvelope req) {
        Long id = (Long) req.getParams().get("policyHolderId");
        if (id == null) return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "policyHolderId is required");
        return repo.findPolicyHolder(id)
                .map(p -> ResponseEnvelope.ok(cid, p))
                .orElseGet(() -> ResponseEnvelope.error(cid, ErrorCode.NOT_FOUND, "PolicyHolder not found: " + id));
    }

    private ResponseEnvelope handleGetAuditLog(String cid, RequestEnvelope req) {
        Long id = (Long) req.getParams().get("claimId");
        if (id == null) return ResponseEnvelope.error(cid, ErrorCode.VALIDATION_ERROR, "claimId is required");
        return ResponseEnvelope.ok(cid, repo.getAuditLog(id));
    }

    private ResponseEnvelope handleDashboardSummary(String cid) {
        List<Claim> all = repo.listClaims(null, null, false);
        Map<ClaimStatus, Integer> counts = new EnumMap<>(ClaimStatus.class);
        Map<ClaimStatus, BigDecimal> payouts = new EnumMap<>(ClaimStatus.class);
        for (ClaimStatus st : ClaimStatus.values()) {
            counts.put(st, 0);
            payouts.put(st, BigDecimal.ZERO);
        }
        int highValuePending = 0;
        BigDecimal totalNet = BigDecimal.ZERO;
        for (Claim c : all) {
            counts.merge(c.getStatus(), 1, Integer::sum);
            payouts.merge(c.getStatus(), c.getCachedNetPayout(), BigDecimal::add);
            totalNet = totalNet.add(c.getCachedNetPayout());
            if ((c.getStatus() == ClaimStatus.SUBMITTED || c.getStatus() == ClaimStatus.IN_REVIEW)
                    && c.requiresSupervisorApproval()) {
                highValuePending++;
            }
        }
        return ResponseEnvelope.ok(cid, new DashboardSummary(counts, payouts, highValuePending, totalNet));
    }
}
