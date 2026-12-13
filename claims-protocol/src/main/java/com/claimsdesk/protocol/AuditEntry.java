package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

public class AuditEntry implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010105L;

    private final Long id;
    private final Long claimId;
    private final Instant occurredAt;
    private final String actor;
    private final String action;
    private final ClaimStatus fromStatus;
    private final ClaimStatus toStatus;
    private final String note;

    public AuditEntry(Long id, Long claimId, Instant occurredAt, String actor,
                      String action, ClaimStatus fromStatus, ClaimStatus toStatus, String note) {
        this.id = id;
        this.claimId = claimId;
        this.occurredAt = occurredAt;
        this.actor = actor;
        this.action = action;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.note = note;
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActor() { return actor; }
    public String getAction() { return action; }
    public ClaimStatus getFromStatus() { return fromStatus; }
    public ClaimStatus getToStatus() { return toStatus; }
    public String getNote() { return note; }
}
