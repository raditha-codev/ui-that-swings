package com.claimsdesk.server;

import com.claimsdesk.protocol.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.Socket;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ClaimsProtocolIntegrationTest {
    private ClaimsSocketServer server;
    private int port;

    @BeforeEach
    void setUp() throws Exception {
        String dbName = "claims_test_" + UUID.randomUUID().toString().replace("-", "");
        ClaimsRepository repo = new ClaimsRepository("jdbc:h2:mem:" + dbName + ";DB_CLOSE_DELAY=-1");
        ClaimsService service = new ClaimsService(repo);
        server = new ClaimsSocketServer(0, service);
        port = server.start();
    }

    @AfterEach
    void tearDown() throws Exception {
        server.close();
    }

    private ResponseEnvelope rpc(ObjectOutputStream oos, ObjectInputStream ois, RequestEnvelope req) throws Exception {
        oos.reset();
        oos.writeObject(req);
        oos.flush();
        return (ResponseEnvelope) ois.readObject();
    }

    @Test
    @SuppressWarnings("unchecked")
    void loginAndListSeededClaimsSmokeTest() throws Exception {
        try (Socket s = new Socket("localhost", port);
             ObjectOutputStream oos = new ObjectOutputStream(s.getOutputStream());
             ObjectInputStream ois = new ObjectInputStream(s.getInputStream())) {
            oos.flush();

            ResponseEnvelope badLogin = rpc(oos, ois, new RequestEnvelope(null, CommandType.LOGIN, null,
                    Map.of("username", "adjuster1", "password", "wrong")));
            assertFalse(badLogin.isSuccess());

            ResponseEnvelope loginResp = rpc(oos, ois, new RequestEnvelope(null, CommandType.LOGIN, null,
                    Map.of("username", "adjuster1", "password", "pass123")));
            assertTrue(loginResp.isSuccess());
            SessionInfo session = (SessionInfo) loginResp.getPayload();
            assertNotNull(session.getToken());

            ResponseEnvelope listResp = rpc(oos, ois, RequestEnvelope.of(session.getToken(), CommandType.LIST_CLAIMS));
            assertTrue(listResp.isSuccess());
            List<Claim> claims = (List<Claim>) listResp.getPayload();
            assertFalse(claims.isEmpty());
        }
    }
}
