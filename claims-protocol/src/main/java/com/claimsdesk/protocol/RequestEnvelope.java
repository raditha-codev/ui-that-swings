package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class RequestEnvelope implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010107L;

    private final String correlationId;
    private final String sessionToken;
    private final CommandType command;
    private final Object payload;
    private final Map<String, Object> params;

    public RequestEnvelope(String sessionToken, CommandType command, Object payload, Map<String, Object> params) {
        this.correlationId = UUID.randomUUID().toString();
        this.sessionToken = sessionToken;
        this.command = command;
        this.payload = payload;
        this.params = params != null ? new HashMap<>(params) : new HashMap<>();
    }

    public static RequestEnvelope of(String sessionToken, CommandType command) {
        return new RequestEnvelope(sessionToken, command, null, null);
    }

    public static RequestEnvelope of(String sessionToken, CommandType command, Object payload) {
        return new RequestEnvelope(sessionToken, command, payload, null);
    }

    public String getCorrelationId() { return correlationId; }
    public String getSessionToken() { return sessionToken; }
    public CommandType getCommand() { return command; }
    public Object getPayload() { return payload; }
    public Map<String, Object> getParams() { return params; }
}
