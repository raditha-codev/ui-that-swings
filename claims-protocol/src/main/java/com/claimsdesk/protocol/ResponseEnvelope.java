package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;

public class ResponseEnvelope implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010108L;

    private final String correlationId;
    private final boolean success;
    private final ErrorCode errorCode;
    private final String errorMessage;
    private final Object payload;

    public ResponseEnvelope(String correlationId, boolean success, ErrorCode errorCode,
                            String errorMessage, Object payload) {
        this.correlationId = correlationId;
        this.success = success;
        this.errorCode = errorCode;
        this.errorMessage = errorMessage;
        this.payload = payload;
    }

    public static ResponseEnvelope ok(String correlationId, Object payload) {
        return new ResponseEnvelope(correlationId, true, ErrorCode.NONE, null, payload);
    }

    public static ResponseEnvelope error(String correlationId, ErrorCode code, String message) {
        return new ResponseEnvelope(correlationId, false, code, message, null);
    }

    public String getCorrelationId() { return correlationId; }
    public boolean isSuccess() { return success; }
    public ErrorCode getErrorCode() { return errorCode; }
    public String getErrorMessage() { return errorMessage; }
    public Object getPayload() { return payload; }
}
