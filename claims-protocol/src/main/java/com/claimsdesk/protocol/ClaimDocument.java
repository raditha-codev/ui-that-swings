package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

public class ClaimDocument implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010108L;

    private Long id;
    private Long claimId;
    private String fileName;
    private String documentType;
    private String uploadedBy;
    private Instant uploadedAt;
    private long sizeBytes;
    private String checksum;

    public ClaimDocument() {}

    public ClaimDocument(Long id, Long claimId, String fileName, String documentType,
                         String uploadedBy, Instant uploadedAt, long sizeBytes, String checksum) {
        this.id = id;
        this.claimId = claimId;
        this.fileName = fileName;
        this.documentType = documentType;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = uploadedAt;
        this.sizeBytes = sizeBytes;
        this.checksum = checksum;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getClaimId() { return claimId; }
    public void setClaimId(Long claimId) { this.claimId = claimId; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }
    public String getUploadedBy() { return uploadedBy; }
    public void setUploadedBy(String uploadedBy) { this.uploadedBy = uploadedBy; }
    public Instant getUploadedAt() { return uploadedAt; }
    public void setUploadedAt(Instant uploadedAt) { this.uploadedAt = uploadedAt; }
    public long getSizeBytes() { return sizeBytes; }
    public void setSizeBytes(long sizeBytes) { this.sizeBytes = sizeBytes; }
    public String getChecksum() { return checksum; }
    public void setChecksum(String checksum) { this.checksum = checksum; }
}
