package com.claimsdesk.protocol;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

public class SessionInfo implements Serializable {
    @Serial
    private static final long serialVersionUID = 2024010101L;

    private final String token;
    private final String username;
    private final String displayName;
    private final UserRole role;
    private final Instant loggedInAt;

    public SessionInfo(String token, String username, String displayName, UserRole role, Instant loggedInAt) {
        this.token = token;
        this.username = username;
        this.displayName = displayName;
        this.role = role;
        this.loggedInAt = loggedInAt;
    }

    public String getToken() { return token; }
    public String getUsername() { return username; }
    public String getDisplayName() { return displayName; }
    public UserRole getRole() { return role; }
    public Instant getLoggedInAt() { return loggedInAt; }
}
