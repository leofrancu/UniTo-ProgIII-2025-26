package it.unito.prog.client.controller;

import it.unito.prog.client.app.ClientApp;
import it.unito.prog.lib.enums.Command;
import it.unito.prog.lib.enums.ServerResponse;
import it.unito.prog.lib.utils.MailUtil;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.json.JSONObject;

import java.io.IOException;

/**
 * LoginController
 *
 * Controller della schermata di login.
 * L'autenticazione nel progetto è semplificata: inserisco solo l'email (niente password).
 *
 * Flusso:
 * 1) validazione formato email lato client (per evitare richieste inutili)
 * 2) invio comando LOGIN al server (che verifica se l'utente esiste)
 * 3) se OK, carico la schermata principale (main.fxml)
 */
public class LoginController {

    // Campo di input dove l'utente inserisce l'email
    @FXML private TextField emailField;

    // Label per mostrare errori / stato (es. "connessione in corso...")
    @FXML private Label statusLabel;

    /**
     * Click su "Login".
     * Faccio controlli minimi sull'input e poi mando la richiesta al server.
     */
    @FXML
    private void handleLogin() {
        String email = (emailField.getText() == null) ? "" : emailField.getText().trim();

        if (email.isEmpty()) {
            statusLabel.setText("Inserisci un indirizzo email.");
            return;
        }

        // Controllo sintattico: qui verifichiamo solo il formato, non l'esistenza reale
        if (!MailUtil.validate(email)) {
            statusLabel.setText("Indirizzo email non valido. Ricontrolla il formato (es. nome@dominio.it).");
            return;
        }

        // Salvo l'email nel model così il resto dell'app sa chi è l'utente corrente
        ClientApp.model().setUserEmail(email);
        statusLabel.setText("Connessione in corso...");

        // Chiamata al server: è async, quindi la UI resta reattiva
        ClientApp.mail()
                .send(Command.LOGIN, email)
                .thenAccept(this::handleLoginResponse);
    }

    /**
     * Gestisce la risposta del server al LOGIN.
     * Essendo chiamata da un thread non-JavaFX, aggiorno la UI con Platform.runLater().
     * Se il login va a buon fine, sostituisco la scena con la schermata principale.
     */
    private void handleLoginResponse(JSONObject res) {
        Platform.runLater(() -> {
            String raw = res.optString("status", "UNKNOWN");
            ServerResponse sr = ServerResponse.fromString(raw);

            if (sr == ServerResponse.OK) {
                statusLabel.setText("Accesso effettuato.");

                try {
                    // Carico la view principale e la imposto sullo stage corrente
                    FXMLLoader loader = new FXMLLoader(
                            getClass().getResource("/it/unito/prog/client/view/main.fxml")
                    );
                    Scene scene = new Scene(loader.load());

                    Stage stage = (Stage) emailField.getScene().getWindow();
                    stage.setScene(scene);
                    stage.setTitle("Mail Client");
                    stage.show();

                } catch (IOException e) {
                    // Se non riesco a caricare l'FXML, almeno lo segnalo in UI
                    statusLabel.setText("Errore apertura schermata principale: " + e.getMessage());
                }

            } else if (sr == ServerResponse.USER_NOT_FOUND) {
                // Il server ha risposto ma l'utente non esiste
                statusLabel.setText("Account inesistente sul server.");

            } else if (sr == ServerResponse.SERVER_OFFLINE) {
                // Caso tipico se il server non è avviato o porta errata
                statusLabel.setText("Server non raggiungibile. Riprova tra poco.");

            } else if (sr == ServerResponse.WRONG_ADDRESS_FORMAT) {
                // Difensivo: anche se validiamo lato client, può arrivare comunque
                statusLabel.setText("Formato email non valido.");

            } else {
                // Fallback: se c'è un readable lo uso, altrimenti stampo lo status grezzo
                statusLabel.setText(sr.readable != null ? sr.readable : ("Errore login: " + raw));
            }
        });
    }
}
