package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

public class ClaimNote implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010107L;

    private Long id;
    private Long claimId;
    private String author;
    private Instant createdAt;
    private String body;
    private boolean internalOnly;

    public ClaimNote() {}

    public ClaimNote(Long id, Long claimId, String author, Instant createdAt, String body, boolean internalOnly) {
        this.id = id;
        this.claimId = claimId;
        this.author = author;
        this.createdAt = createdAt;
        this.body = body;
        this.internalOnly = internalOnly;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getClaimId() { return claimId; }
    public void setClaimId(Long claimId) { this.claimId = claimId; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public boolean isInternalOnly() { return internalOnly; }
    public void setInternalOnly(boolean internalOnly) { this.internalOnly = internalOnly; }
}
