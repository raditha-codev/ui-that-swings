package com.claimsdesk.client;

import com.claimsdesk.protocol.*;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.math.BigDecimal;
import java.net.Socket;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ObjectStreamClient implements AutoCloseable {
    private final Socket socket;
    private final ObjectOutputStream oos;
    private final ObjectInputStream ois;
    private SessionInfo session;

    public ObjectStreamClient(String host, int port) throws IOException {
        this.socket = new Socket(host, port);
        this.oos = new ObjectOutputStream(socket.getOutputStream());
        this.oos.flush();
        this.ois = new ObjectInputStream(socket.getInputStream());
    }

    public synchronized ResponseEnvelope send(RequestEnvelope req) throws IOException, ClassNotFoundException {
        oos.reset();
        oos.writeObject(req);
        oos.flush();
        return (ResponseEnvelope) ois.readObject();
    }

    public SessionInfo login(String username, String password) throws IOException, ClassNotFoundException {
        Map<String, Object> params = new HashMap<>();
        params.put("username", username);
        params.put("password", password);
        ResponseEnvelope resp = send(new RequestEnvelope(null, CommandType.LOGIN, null, params));
        if (!resp.isSuccess()) {
            throw new ClientProtocolException(resp.getErrorCode(), resp.getErrorMessage());
        }
        this.session = (SessionInfo) resp.getPayload();
        return this.session;
    }

    public void logout() throws IOException, ClassNotFoundException {
        if (session != null) {
            send(RequestEnvelope.of(session.getToken(), CommandType.LOGOUT));
            session = null;
        }
    }

    public SessionInfo getSession() {
        return session;
    }

    @SuppressWarnings("unchecked")
    public List<Claim> listClaims(ClaimStatus status, String query, boolean highValueOnly)
            throws IOException, ClassNotFoundException {
        return listClaims(status, query, highValueOnly, null);
    }

    @SuppressWarnings("unchecked")
    public List<Claim> listClaims(ClaimStatus status, String query, boolean highValueOnly, String assignedTo)
            throws IOException, ClassNotFoundException {
        Map<String, Object> params = new HashMap<>();
        if (status != null) params.put("status", status);
        if (query != null) params.put("query", query);
        params.put("highValueOnly", highValueOnly);
        if (assignedTo != null && !assignedTo.isBlank()) params.put("assignedTo", assignedTo);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.LIST_CLAIMS, null, params));
        return (List<Claim>) unwrap(resp);
    }

    public Claim getClaim(long claimId) throws IOException, ClassNotFoundException {
        Map<String, Object> params = Map.of("claimId", claimId);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.GET_CLAIM, null, params));
        return (Claim) unwrap(resp);
    }

    public Claim saveClaim(Claim claim) throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(RequestEnvelope.of(token(), CommandType.SAVE_CLAIM, claim));
        return (Claim) unwrap(resp);
    }

    public Claim transitionClaim(long claimId, int expectedVersion, ClaimStatus targetStatus, String note)
            throws IOException, ClassNotFoundException {
        Map<String, Object> params = new HashMap<>();
        params.put("claimId", claimId);
        params.put("version", expectedVersion);
        params.put("targetStatus", targetStatus);
        if (note != null) params.put("note", note);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.TRANSITION_CLAIM, null, params));
        return (Claim) unwrap(resp);
    }

    @SuppressWarnings("unchecked")
    public List<PolicyHolder> listPolicyHolders() throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(RequestEnvelope.of(token(), CommandType.LIST_POLICYHOLDERS));
        return (List<PolicyHolder>) unwrap(resp);
    }

    @SuppressWarnings("unchecked")
    public List<AuditEntry> getAuditLog(long claimId) throws IOException, ClassNotFoundException {
        Map<String, Object> params = Map.of("claimId", claimId);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.GET_AUDIT_LOG, null, params));
        return (List<AuditEntry>) unwrap(resp);
    }

    public Claim assignClaim(long claimId, int expectedVersion, String assignedAdjuster)
            throws IOException, ClassNotFoundException {
        Map<String, Object> params = new HashMap<>();
        params.put("claimId", claimId);
        params.put("version", expectedVersion);
        if (assignedAdjuster != null) params.put("assignedAdjuster", assignedAdjuster);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.ASSIGN_CLAIM, null, params));
        return (Claim) unwrap(resp);
    }

    @SuppressWarnings("unchecked")
    public List<ClaimNote> listNotes(long claimId) throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.LIST_NOTES, null, Map.of("claimId", claimId)));
        return (List<ClaimNote>) unwrap(resp);
    }

    public ClaimNote addNote(long claimId, String body, boolean internalOnly) throws IOException, ClassNotFoundException {
        Map<String, Object> params = new HashMap<>();
        params.put("claimId", claimId);
        params.put("body", body);
        params.put("internalOnly", internalOnly);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.ADD_NOTE, null, params));
        return (ClaimNote) unwrap(resp);
    }

    @SuppressWarnings("unchecked")
    public List<ClaimDocument> listDocuments(long claimId) throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.LIST_DOCUMENTS, null, Map.of("claimId", claimId)));
        return (List<ClaimDocument>) unwrap(resp);
    }

    public ClaimDocument addDocument(ClaimDocument doc) throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(RequestEnvelope.of(token(), CommandType.ADD_DOCUMENT, doc));
        return (ClaimDocument) unwrap(resp);
    }

    public void deleteDocument(long documentId) throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.DELETE_DOCUMENT, null, Map.of("documentId", documentId)));
        unwrap(resp);
    }

    public PolicyHolder updatePolicyHolder(long policyHolderId, BigDecimal annualLimit, boolean active)
            throws IOException, ClassNotFoundException {
        Map<String, Object> params = new HashMap<>();
        params.put("policyHolderId", policyHolderId);
        params.put("annualLimit", annualLimit);
        params.put("active", active);
        ResponseEnvelope resp = send(new RequestEnvelope(token(), CommandType.UPDATE_POLICYHOLDER, null, params));
        return (PolicyHolder) unwrap(resp);
    }

    public DashboardSummary getDashboardSummary() throws IOException, ClassNotFoundException {
        ResponseEnvelope resp = send(RequestEnvelope.of(token(), CommandType.GET_DASHBOARD_SUMMARY));
        return (DashboardSummary) unwrap(resp);
    }

    private String token() {
        return session != null ? session.getToken() : null;
    }

    private Object unwrap(ResponseEnvelope resp) {
        if (!resp.isSuccess()) {
            throw new ClientProtocolException(resp.getErrorCode(), resp.getErrorMessage());
        }
        return resp.getPayload();
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }

    public static class ClientProtocolException extends RuntimeException {
        private final ErrorCode errorCode;

        public ClientProtocolException(ErrorCode errorCode, String message) {
            super(message);
            this.errorCode = errorCode;
        }

        public ErrorCode getErrorCode() {
            return errorCode;
        }
    }
}
