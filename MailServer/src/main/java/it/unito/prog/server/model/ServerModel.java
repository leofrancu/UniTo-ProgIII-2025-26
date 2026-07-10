package it.unito.prog.server.model;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * ServerModel
 *
 * Model del MailServer.
 * Mantiene lo stato osservabile dalla GUI, in particolare il log degli eventi
 * generati dal server (connessioni, comandi, errori).
 *
 * Il model è separato dal core del server (ServerImpl) per rispettare MVC
 * anche lato server.
 */
public class ServerModel {

    // Numero massimo di righe di log mantenute in memoria
    // Serve per evitare che la GUI cresca all'infinito durante esecuzioni lunghe
    private static final int MAX_LOG_LINES = 2000;

    // Formato del timestamp aggiunto a ogni riga di log
    private static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // Lista osservabile dalla GUI (TextArea del server)
    private final ObservableList<String> logs = FXCollections.observableArrayList();

    public ObservableList<String> getLogs() {
        return logs;
    }

    /**
     * Aggiunge una riga di log con timestamp.
     *
     * Questo metodo può essere chiamato da thread non-JavaFX
     * (es. thread del server), quindi garantisco l'aggiornamento
     * sicuro della GUI usando Platform.runLater.
     */
    public void addLog(String line) {
        final String entry = LocalDateTime.now().format(TS_FMT) + " | " + line;

        Runnable r = () -> {
            logs.add(entry);

            // Se supero il limite, elimino le righe più vecchie
            int overflow = logs.size() - MAX_LOG_LINES;
            if (overflow > 0) {
                logs.remove(0, overflow);
            }
        };

        if (Platform.isFxApplicationThread()) {
            r.run();
        } else {
            Platform.runLater(r);
        }
    }

    /**
     * Pulisce completamente il log.
     * Usato dal pulsante "Clear log" nella GUI del server.
     */
    public void clearLog() {
        Runnable r = logs::clear;

        if (Platform.isFxApplicationThread()) {
            r.run();
        } else {
            Platform.runLater(r);
        }
    }

    /**
     * Alias di clearLog().
     * Mantiene compatibilità con il controller che usa questo nome.
     */
    public void clearLogs() {
        clearLog();
    }
}
