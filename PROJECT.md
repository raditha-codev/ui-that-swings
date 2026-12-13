# ClaimsDesk — Project Overview

ClaimsDesk is an internal insurance claims processing workbench written in Java 17 and built with Maven. It consists of a Java Swing desktop application communicating with a multi-threaded TCP backend over Java's `ObjectInputStream` / `ObjectOutputStream` serialization protocol, backed by an embedded H2 database.

For the modernization assignment and goals, see [README.md](README.md).

## Modules

- **`claims-protocol`** — Shared domain model, request/response envelopes, command definitions, and error codes used by both client and server.
- **`claims-server`** — Multi-threaded TCP socket server (default port `9090`) that manages user sessions, enforces business rules, and persists claims, policyholders, line items, and audit history in H2.
- **`claims-swing-client`** — Java Swing desktop client providing login, claims queue filtering and search, claim and line-item editing, workflow status transitions, policyholder overview, and a summary dashboard.

## Prerequisites

- Java 17+
- Maven 3.8+
- A graphical display (X11/macOS/Windows) if launching the Swing desktop client

## Build & Test

```bash
# Compile all modules and run integration tests
mvn test
```

## Running the Application

Start the backend server (listens on port `9090` by default):

```bash
mvn -pl claims-server exec:java
```

In a second terminal, launch the Swing desktop client:

```bash
mvn -pl claims-swing-client exec:java
```

## Seeded Accounts

The server seeds sample policyholders, claims, line items, and audit records on startup, along with the following test accounts:

| Username | Password | Role |
|---|---|---|
| `adjuster1` | `pass123` | `ADJUSTER` |
| `adjuster2` | `pass123` | `ADJUSTER` |
| `supervisor1` | `pass123` | `SUPERVISOR` |
