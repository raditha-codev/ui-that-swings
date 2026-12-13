package com.claimsdesk.server;

import com.claimsdesk.protocol.RequestEnvelope;
import com.claimsdesk.protocol.ResponseEnvelope;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * TCP ObjectStream server for ClaimsDesk desktop clients.
 */
public class ClaimsSocketServer implements AutoCloseable {
    public static final int DEFAULT_PORT = 9090;

    private final int requestedPort;
    private final ClaimsService service;
    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ServerSocket serverSocket;

    public ClaimsSocketServer(int port, ClaimsService service) {
        this.requestedPort = port;
        this.service = service;
    }

    public int start() throws IOException {
        this.serverSocket = new ServerSocket(requestedPort);
        this.running.set(true);
        pool.submit(this::acceptLoop);
        return serverSocket.getLocalPort();
    }

    private void acceptLoop() {
        while (running.get() && !serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                pool.submit(() -> handleClient(client));
            } catch (IOException e) {
                if (running.get()) {
                    System.err.println("Accept error: " + e.getMessage());
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        try (Socket s = socket;
             ObjectOutputStream oos = new ObjectOutputStream(s.getOutputStream());
             ObjectInputStream ois = new ObjectInputStream(s.getInputStream())) {
            oos.flush();
            while (running.get()) {
                Object obj;
                try {
                    obj = ois.readObject();
                } catch (EOFException eof) {
                    break;
                }
                if (!(obj instanceof RequestEnvelope req)) {
                    continue;
                }
                ResponseEnvelope resp = service.handle(req);
                oos.reset(); // avoid stale back-reference caching across requests
                oos.writeObject(resp);
                oos.flush();
            }
        } catch (Exception e) {
            if (running.get()) {
                System.err.println("Client connection closed: " + e.getMessage());
            }
        }
    }

    @Override
    public void close() throws IOException {
        running.set(false);
        if (serverSocket != null && !serverSocket.isClosed()) {
            serverSocket.close();
        }
        pool.shutdownNow();
    }

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0]) : DEFAULT_PORT;
        String jdbc = args.length > 1 ? args[1] : "jdbc:h2:./claimsdesk-db;AUTO_SERVER=TRUE";
        ClaimsRepository repo = new ClaimsRepository(jdbc);
        ClaimsService service = new ClaimsService(repo);
        ClaimsSocketServer server = new ClaimsSocketServer(port, service);
        int actualPort = server.start();
        System.out.println("ClaimsDesk Legacy ObjectStream Server listening on port " + actualPort);
        Thread.currentThread().join();
    }
}
