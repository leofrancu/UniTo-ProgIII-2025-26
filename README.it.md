<div align="center">

# 📧 Mail Client & Server in Java
### Sistema di posta TCP multi-modulo con client JavaFX e server a socket concorrenti

![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![JavaFX](https://img.shields.io/badge/JavaFX-UI-orange?style=for-the-badge&logo=java&logoColor=white)
![Gradle](https://img.shields.io/badge/Gradle-Multi--Project-02303A?style=for-the-badge&logo=gradle&logoColor=white)
![University](https://img.shields.io/badge/UniTO-A.A.%202025%2F2026-8B0000?style=for-the-badge)

[🇬🇧 Read in English](README.md)

</div>

---

## Panoramica

Il progetto realizza un sistema completo di posta elettronica costituito da **due applicazioni Java distinte** che comunicano in rete:

- **Mail Server** — gestisce utenti, messaggi e connessioni concorrenti dei client.
- **Mail Client** — applicazione desktop JavaFX per autenticarsi, consultare la posta, leggere, inviare e rispondere alle email.

Le due applicazioni comunicano tramite **socket TCP** utilizzando un **protocollo testuale basato su JSON**. L'intero sistema segue il pattern **MVC** e condivide la logica di dominio comune attraverso un modulo libreria dedicato.

## Architettura

Il progetto è organizzato come **multi-modulo Gradle**:

```
prog3-mail
 ├── MailLib      → oggetti di dominio, enum e utility condivise
 ├── MailServer   → server a socket + GUI JavaFX per log e controllo
 └── MailClient   → client JavaFX (login, inbox, dettaglio mail, compose)
```

**Pattern architetturali:**
- **MVC** (Model–View–Controller) sia lato client che lato server
- **Observer–Observable** per sincronizzare le view JavaFX con i model

## Tecnologie utilizzate

- Java SE 21
- JavaFX
- Socket TCP
- JSON (`org.json`)
- Gradle (build multi-project)
- `ExecutorService` e thread pool
- Lock espliciti per la sincronizzazione

## Autenticazione

L'autenticazione si basa esclusivamente sull'**indirizzo email**:

- validazione sintattica lato client
- verifica dell'esistenza lato server
- nessuna gestione di password (scelta progettuale)

## Protocollo di comunicazione

- Socket TCP
- Connessioni non persistenti, una per richiesta
- Messaggi JSON con comando, parametri e risposta del server

## Concorrenza e mutua esclusione

Il server gestisce più client concorrenti tramite:

- un thread pool per le connessioni in ingresso
- lock sulle strutture dati condivise in memoria

Questo garantisce la coerenza dello stato delle caselle postali e previene race condition tra richieste simultanee.

## Funzionalità

**Mail Client**
- Login
- Visualizzazione inbox
- Dettaglio messaggi
- Invio email
- Reply / Reply-All
- Stato server online/offline
- Notifica email non lette

**Mail Server**
- Gestione utenti
- Smistamento dei messaggi tra caselle
- Persistenza in memoria
- Log degli eventi
- Shutdown sicuro

## Libreria condivisa (MailLib)

Contiene il codice condiviso tra client e server:
- Oggetti di dominio serializzabili (`Email`, `User`)
- Enum condivisi (`Command`, `MailFolder`, `ServerResponse`)
- Utility comuni (validazione, serializzazione, codifica/decodifica JSON)

## Compilazione ed esecuzione

**Requisiti**
- JDK 21
- Gradle

**Build**
```bash
./gradlew build
```

**Avvio**
1. Avviare `MailServer`
2. Avviare una o più istanze di `MailClient`

## Autore

**Leonardo Cosmin Francu**
Informatica, Università degli Studi di Torino — A.A. 2025/2026

## Licenza

Progetto sviluppato a scopo accademico nell'ambito del corso di Programmazione III presso l'Università degli Studi di Torino.
