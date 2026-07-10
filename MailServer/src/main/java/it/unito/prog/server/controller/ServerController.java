package it.unito.prog.server.controller;

import it.unito.prog.server.model.ServerModel;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.control.TextArea;

/**
 * ServerController
 *
 * Controller della GUI del Mail Server.
 * Si occupa solo della parte grafica: visualizza i log e reagisce
 * alle azioni dell'utente (es. pulizia log).
 *
 * Non gestisce direttamente socket o protocollo: quella logica
 * sta nel core del server (ServerImpl).
 */
public class ServerController {

    // === Componenti FXML ===
    @FXML
    private TextArea logArea;

    // === Riferimenti al core ===
    // Model del server: contiene stato e lista dei log
    private final ServerModel model;

    // Core del server (usato solo per coordinamento, non direttamente qui)
    private final ServerImpl server;

    public ServerController(ServerModel model, ServerImpl server) {
        this.model = model;
        this.server = server;
    }

    /**
     * Inizializzazione del controller dopo il caricamento dell'FXML.
     * Mi metto in ascolto della lista di log del model, così ogni volta
     * che cambia aggiorno automaticamente la TextArea.
     */
    @FXML
    private void initialize() {
        model.getLogs().addListener(
                (ListChangeListener<String>) change ->
                        Platform.runLater(this::refreshLog)
        );

        // Primo refresh per mostrare eventuali log già presenti
        refreshLog();
    }

    // ===================== AZIONI UI =====================

    /**
     * Pulsante "Clear log".
     * Svuota i log nel model; la GUI si aggiorna tramite il listener.
     */
    @FXML
    private void onClearLog() {
        model.clearLogs();
    }

    // ===================== AGGIORNAMENTO UI =====================

    /**
     * Ricostruisce il contenuto della TextArea a partire dai log del model.
     * Uso uno StringBuilder per semplicità.
     */
    private void refreshLog() {
        if (logArea == null) return;

        StringBuilder sb = new StringBuilder();
        for (String line : model.getLogs()) {
            sb.append(line).append('\n');
        }

        logArea.setText(sb.toString());

        // Porta il cursore in fondo così vedo sempre l'ultimo messaggio
        logArea.positionCaret(logArea.getText().length());
    }
}
