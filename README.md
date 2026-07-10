<div align="center">

# 📧 Java Mail Client & Server
### A multi-module TCP mail system with a JavaFX client and a concurrent socket server

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-UI-orange?style=for-the-badge&logo=java&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-Multi--Project-02303A?style=for-the-badge&logo=gradle&logoColor=white)
![University](https://img.shields.io/badge/UniTO-A.A.%202025%2F2026-8B0000?style=for-the-badge)

[🇮🇹 Leggi in italiano](README.it.md)

</div>

---

## Overview

This project implements a complete email system made of **two separate Java applications** that communicate over the network:

- **Mail Server** — handles users, message storage and concurrent client connections.
- **Mail Client** — a JavaFX desktop application for logging in, browsing the inbox, reading messages, composing and replying to emails.

The two applications talk to each other over **TCP sockets** using a **JSON-based text protocol**. The whole system follows the **MVC** pattern and shares common domain logic through a dedicated library module.

## Architecture

The project is organized as a **multi-module Gradle** build:

```
prog3-mail
 ├── MailLib      → shared domain objects, enums and utilities
 ├── MailServer   → socket server + JavaFX GUI for logs and control
 └── MailClient   → JavaFX client (login, inbox, mail detail, compose)
```

**Design patterns:**
- **MVC** (Model–View–Controller) across both client and server
- **Observer–Observable** to keep the JavaFX views in sync with the models

## Tech Stack

- Java SE 21
- JavaFX
- TCP sockets
- JSON (`org.json`)
- Gradle (multi-project build)
- `ExecutorService` and thread pools
- Explicit locks for synchronization

## Authentication

Authentication is based solely on the **email address**:

- syntactic validation on the client side
- existence check on the server side
- no password handling (a deliberate design choice)

## Communication Protocol

- TCP sockets
- Non-persistent connections, one per request
- JSON messages carrying a command, its parameters and the server response

## Concurrency

The server handles multiple concurrent clients through:

- a thread pool for incoming connections
- locks on the shared in-memory data structures

This keeps the mailbox state consistent and avoids race conditions between simultaneous requests.

## Features

**Mail Client**
- Login
- Inbox view
- Message detail view
- Sending emails
- Reply / Reply-All
- Server online/offline status
- Unread mail notifications

**Mail Server**
- User management
- Message dispatching between mailboxes
- In-memory persistence
- Event logging
- Graceful shutdown

## Shared Library (MailLib)

Contains the code shared between client and server:
- Serializable domain objects (`Email`, `User`)
- Shared enums (`Command`, `MailFolder`, `ServerResponse`)
- Common utilities (validation, serialization, JSON encoding/decoding)

## Build & Run

**Requirements**
- JDK 21
- Gradle

**Build**
```bash
./gradlew build
```

**Run**
1. Start `MailServer`
2. Start one or more instances of `MailClient`

## Author

**Leonardo Cosmin Francu**
Computer Science, Università degli Studi di Torino — A.A. 2025/2026

## License

This project was developed for academic purposes as part of the Programmazione III course at the Università degli Studi di Torino.
