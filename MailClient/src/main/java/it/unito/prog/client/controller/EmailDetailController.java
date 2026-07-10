package it.unito.prog.client.controller;

import it.unito.prog.client.app.ClientApp;
import it.unito.prog.client.model.ClientModel;
import it.unito.prog.lib.enums.Command;
import it.unito.prog.lib.objects.Email;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;

import java.io.IOException;

/**
 * EmailDetailController
 *
 * Controller della schermata di dettaglio di una mail.
 * Qui mostro i campi (Da / A / Oggetto / Corpo) e gestisco le azioni:
 * Reply, ReplyAll, Forward e Delete.
 *
 * L'idea è: il dettaglio è solo "lettura + azioni", la composizione vera
 * la fa sempre la finestra Compose.
 */
public class EmailDetailController {

    // === Campi della view (FXML) ===
    @FXML private Label fromLabel;
    @FXML private Label toLabel;
    @FXML private Label subjectLabel;
    @FXML private TextArea bodyArea;

    // Model condiviso dell'app (inbox, utente loggato, ecc.)
    private final ClientModel model = ClientApp.model();

    // Mail attualmente visualizzata nella finestra
    private Email email;

    /**
     * Imposta la mail da visualizzare e aggiorna subito la UI.
     * Questo metodo viene chiamato dal controller che apre la finestra di dettaglio.
     */
    public void setEmail(Email email) {
        this.email = email;

        // Metto una label "umana" (Da:, A:, Oggetto:) come in un client reale
        fromLabel.setText("Da: " + safe(email.getSender()));
        toLabel.setText("A: " + String.join(", ", email.getRecipients()));
        subjectLabel.setText("Oggetto: " + safe(email.getSubject()));

        // Body: se null metto stringa vuota così non esplode la TextArea
        bodyArea.setText(email.getBody() == null ? "" : email.getBody());
    }

    // ===================== ACTIONS (bottoni) =====================

    @FXML
    private void onReply() {
        // Reply semplice: rispondo solo al mittente
        if (email == null) return;
        openComposeAndPrefillReply(false);
    }

    @FXML
    private void onReplyAll() {
        // Reply all: includo anche gli altri destinatari originali
        if (email == null) return;
        openComposeAndPrefillReply(true);
    }

    @FXML
    private void onForward() {
        // Forward: apro compose con blocco inoltrato e destinatari vuoti
        if (email == null) return;
        openComposeAndPrefillForward();
    }

    /**
     * Delete:
     * invio la richiesta al server e, se va a buon fine, tolgo la mail anche dalla inbox locale.
     * La UI va aggiornata nel thread JavaFX (Platform.runLater).
     */
    @FXML
    private void onDelete() {
        if (email == null) return;

        String me = model.getUserEmail();
        if (me == null || me.isBlank()) return;

        ClientApp.mail()
                .send(Command.DELETE_EMAIL, me, email.getUuid())
                .thenAccept(res -> Platform.runLater(() -> {
                    // Aggiorno il model locale: rimuovo la mail eliminata
                    model.getInbox().removeIf(x -> x != null && x.getUuid().equals(email.getUuid()));
                    // Chiudo la finestra di dettaglio perché l'email non esiste più
                    closeWindow();
                }))
                // Qui non mostro errori in UI: se serve, si può aggiungere una label come nel Compose
                .exceptionally(ex -> null);
    }

    @FXML
    private void onClose() {
        closeWindow();
    }

    // ===================== HELPERS =====================

    /**
     * Apre la finestra Compose e la precompila in modalità Reply / ReplyAll.
     * La logica del prefill sta nel ComposeController (così non duplico codice qui).
     */
    private void openComposeAndPrefillReply(boolean replyAll) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/it/unito/prog/client/view/compose.fxml")
            );
            Scene scene = new Scene(loader.load());

            ComposeController composeController = loader.getController();
            composeController.prefillReply(email, replyAll);

            Stage stage = new Stage();
            stage.setTitle(replyAll ? "Reply All" : "Reply");
            stage.setScene(scene);
            stage.show();
        } catch (IOException e) {
            // In caso di errore di caricamento FXML, stampo stacktrace per debug
            e.printStackTrace();
        }
    }

    /**
     * Apre la finestra Compose e la precompila in modalità Forward.
     */
    private void openComposeAndPrefillForward() {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/it/unito/prog/client/view/compose.fxml")
            );
            Scene scene = new Scene(loader.load());

            ComposeController composeController = loader.getController();
            composeController.prefillForward(email);

            Stage stage = new Stage();
            stage.setTitle("Forward");
            stage.setScene(scene);
            stage.show();
        } catch (IOException e) {
            // Errore di caricamento view: stampo stacktrace (debug veloce)
            e.printStackTrace();
        }
    }

    // Chiude la finestra corrente (dettaglio)
    private void closeWindow() {
        Stage stage = (Stage) bodyArea.getScene().getWindow();
        stage.close();
    }

    // Helper per evitare null nelle label
    private String safe(String s) {
        return s == null ? "" : s;
    }
}
