package it.unito.prog.client.controller;

import it.unito.prog.client.app.ClientApp;
import it.unito.prog.client.model.ClientModel;
import it.unito.prog.client.service.ClientMail;
import it.unito.prog.lib.enums.Command;
import it.unito.prog.lib.enums.ServerResponse;
import it.unito.prog.lib.objects.Email;
import it.unito.prog.lib.utils.EmailJsonCodec;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

/**
 * MainController
 *
 * Controller della schermata principale (inbox).
 * Qui gestisco:
 * - lista inbox e rendering (email lette/non lette)
 * - polling periodico verso il server (ogni 5s)
 * - azioni principali: compose / reply / forward / delete / open dettaglio / logout
 *
 * Nota: le chiamate al server sono async, quindi la UI va aggiornata con Platform.runLater().
 */
public class MainController {

    // === Componenti UI (FXML) ===
    @FXML private ListView<Email> inboxList;

    @FXML private Button replyBtn;
    @FXML private Button replyAllBtn;
    @FXML private Button forwardBtn;
    @FXML private Button deleteBtn;

    @FXML private Label serverStatusLabel;
    @FXML private Circle serverStatusDot;

    @FXML private Label newMailLabel;
    @FXML private Label loggedUserLabel;

    // Piccola label "toast" per notifiche non invasive (es. arrivo nuove mail)
    @FXML private Label toastLabel;

    // Model e servizio condivisi dall'app (presi da ClientApp)
    private ClientModel model;
    private ClientMail mail;

    // Timeline JavaFX che richiama refreshInbox() in modo periodico
    private Timeline refreshTimeline;

    // Checkpoint usato per fare sync incrementale (LIST_NEW_EMAILS)
    private long lastSyncEpochMs = 0L;

    @FXML
    private void initialize() {
        model = ClientApp.model();
        mail = ClientApp.mail();

        // La ListView mostra direttamente la lista del model
        inboxList.setItems(model.getInbox());

        // CellFactory: testo semplice + pallino per distinguere le non lette
        inboxList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Email m, boolean empty) {
                super.updateItem(m, empty);
                if (empty || m == null) {
                    setText(null);
                } else {
                    // Pallino "●" quando non letta (veloce da vedere)
                    String prefix = m.isRead() ? "   " : "● ";
                    setText(prefix + m.getSender() + " | " + m.getSubject());
                }
            }
        });

        // Bottoni disabilitati finché non seleziono una mail
        inboxList.getSelectionModel().selectedItemProperty()
                .addListener((obs, o, n) -> updateButtons(n != null));

        // Doppio click su una mail: apro la finestra di dettaglio
        inboxList.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) openSelectedEmail();
        });

        // Badge con numero di mail non lette (si aggiorna quando cambia l'inbox)
        model.getInbox().addListener((ListChangeListener<Email>) c -> updateNewMailLabel());
        updateNewMailLabel();

        // Stato server: lo mostro con label + pallino colorato
        updateServerStatus(model.isServerOnline());
        model.serverOnlineProperty().addListener((obs, o, n) -> updateServerStatus(n));

        // Mostro l'utente loggato (utile se apro più client)
        updateLoggedUserLabel(model.getUserEmail());
        model.userEmailProperty().addListener((obs, o, n) -> updateLoggedUserLabel(n));

        // Primo caricamento inbox + avvio polling
        refreshInbox();
        startAutoRefresh();
    }

    // =====================================================
    // POLLING (ogni 5 secondi)
    // =====================================================

    /**
     * Avvia il refresh automatico dell'inbox.
     * Uso Timeline perché è integrata con JavaFX e non devo gestire thread manuali.
     */
    private void startAutoRefresh() {
        refreshTimeline = new Timeline(
                new KeyFrame(Duration.ZERO, e -> refreshInbox()),
                new KeyFrame(Duration.seconds(5))
        );
        refreshTimeline.setCycleCount(Timeline.INDEFINITE);
        refreshTimeline.play();
    }

    /**
     * Aggiorna l'inbox.
     * - Primo giro: chiedo tutto (LIST_EMAILS)
     * - Giri successivi: chiedo solo le nuove (LIST_NEW_EMAILS) usando lastSyncEpochMs
     *
     * lastSyncEpochMs serve per non riscaricare sempre tutta l'inbox.
     */
    private void refreshInbox() {
        String user = model.getUserEmail();
        if (user == null || user.isBlank()) {
            model.setServerOnline(false);
            return;
        }

        if (lastSyncEpochMs == 0L) {
            mail.send(Command.LIST_EMAILS, user)
                    .thenAccept(this::handleListAllResponse)
                    .exceptionally(ex -> {
                        Platform.runLater(() -> model.setServerOnline(false));
                        return null;
                    });
        } else {
            mail.send(Command.LIST_NEW_EMAILS, user, String.valueOf(lastSyncEpochMs))
                    .thenAccept(this::handleListNewResponse)
                    .exceptionally(ex -> {
                        Platform.runLater(() -> model.setServerOnline(false));
                        return null;
                    });
        }
    }

    /**
     * Gestisce la risposta di LIST_EMAILS (full refresh).
     * args[0] contiene un array di email serializzato come stringa JSON.
     */
    private void handleListAllResponse(JSONObject res) {
        Platform.runLater(() -> {
            ServerResponse sr = ServerResponse.fromString(res.optString("status", "UNKNOWN"));
            if (sr != ServerResponse.OK) {
                model.setServerOnline(false);
                return;
            }

            model.setServerOnline(true);

            JSONArray args = res.optJSONArray("args");
            if (args == null || args.isEmpty() || args.optString(0, "").isBlank()) {
                // Nessuna email: inbox vuota + checkpoint aggiornato comunque
                model.getInbox().clear();
                lastSyncEpochMs = Instant.now().toEpochMilli();
                return;
            }

            // args[0] è una stringa che contiene un JSONArray "vero"
            List<Email> emails;
            try {
                emails = EmailJsonCodec.fromJsonArray(new JSONArray(args.getString(0)));
            } catch (Exception e) {
                // Se il parsing fallisce, evito crash e mostro inbox vuota
                emails = List.of();
            }

            model.getInbox().setAll(emails);

            // Aggiorno checkpoint con la mail più recente ricevuta
            lastSyncEpochMs = computeMaxEpochMs(emails);
        });
    }

    /**
     * Gestisce la risposta di LIST_NEW_EMAILS (sync incrementale).
     * Se arrivano nuove mail le aggiungo evitando duplicati (uuid).
     */
    private void handleListNewResponse(JSONObject res) {
        Platform.runLater(() -> {
            ServerResponse sr = ServerResponse.fromString(res.optString("status", "UNKNOWN"));
            if (sr != ServerResponse.OK) {
                model.setServerOnline(false);
                return;
            }

            model.setServerOnline(true);

            JSONArray args = res.optJSONArray("args");
            if (args == null || args.isEmpty() || args.optString(0, "").isBlank()) {
                // Anche se non ci sono nuove mail, aggiorno il checkpoint
                // (così non continuo a chiedere sempre dallo stesso istante)
                lastSyncEpochMs = Math.max(lastSyncEpochMs, Instant.now().toEpochMilli());
                return;
            }

            List<Email> newOnes;
            try {
                newOnes = EmailJsonCodec.fromJsonArray(new JSONArray(args.getString(0)));
            } catch (Exception e) {
                newOnes = List.of();
            }

            if (newOnes != null) {
                int addedCount = 0;

                // Merge locale: evito di aggiungere email già presenti
                for (Email e : newOnes) {
                    boolean exists = model.getInbox().stream()
                            .anyMatch(x -> x != null && x.getUuid().equals(e.getUuid()));
                    if (!exists) {
                        model.getInbox().add(e);
                        addedCount++;
                    }
                }

                // Avanzo il checkpoint in base alle mail nuove arrivate
                lastSyncEpochMs = Math.max(lastSyncEpochMs, computeMaxEpochMs(newOnes));

                // Notifica leggera (toast) se sono arrivate nuove mail
                if (addedCount > 0 && toastLabel != null) {
                    showToast("Nuova mail ricevuta (+" + addedCount + ")");
                }
            }
        });
    }

    /**
     * Calcola il sentEpoch massimo in una lista di email.
     * Serve per aggiornare lastSyncEpochMs e non perdere nuove mail.
     */
    private long computeMaxEpochMs(List<Email> list) {
        if (list == null || list.isEmpty()) return Instant.now().toEpochMilli();
        return list.stream()
                .mapToLong(Email::getSentEpoch)
                .max()
                .orElse(Instant.now().toEpochMilli());
    }

    // =====================================================
    // UI HELPERS (piccoli metodi per tenere pulito l'initialize)
    // =====================================================

    // Abilita/disabilita i bottoni in base alla selezione nella inbox
    private void updateButtons(boolean enabled) {
        if (replyBtn != null) replyBtn.setDisable(!enabled);
        if (replyAllBtn != null) replyAllBtn.setDisable(!enabled);
        if (forwardBtn != null) forwardBtn.setDisable(!enabled);
        if (deleteBtn != null) deleteBtn.setDisable(!enabled);
    }

    // Aggiorna label + pallino in base allo stato del server
    private void updateServerStatus(boolean online) {
        if (serverStatusLabel != null) {
            serverStatusLabel.setText(online ? "Server ONLINE" : "Server OFFLINE");
        }
        if (serverStatusDot != null) {
            serverStatusDot.setFill(online ? Color.web("#2ecc71") : Color.web("#e74c3c"));
        }
    }

    // Calcola quante mail non lette ci sono e aggiorna la label
    private void updateNewMailLabel() {
        long unread = model.getInbox().stream()
                .filter(m -> m != null && !m.isRead())
                .count();

        if (newMailLabel != null) {
            newMailLabel.setText("New Mail: " + unread);
        }
    }

    // Mostra con quale account l'utente è loggato
    private void updateLoggedUserLabel(String userEmail) {
        if (loggedUserLabel == null) return;

        String safe = (userEmail == null || userEmail.isBlank()) ? "-" : userEmail.trim();
        loggedUserLabel.setText("Logged as: " + safe);
    }

    // Piccola notifica temporanea (usata quando arrivano nuove mail)
    private void showToast(String message) {
        if (toastLabel == null) return;

        toastLabel.setText(message);
        toastLabel.setManaged(true);
        toastLabel.setVisible(true);

        PauseTransition delay = new PauseTransition(Duration.seconds(3));
        delay.setOnFinished(e -> {
            toastLabel.setVisible(false);
            toastLabel.setManaged(false);
        });
        delay.playFromStart();
    }

    // =====================================================
    // ACTIONS (bottoni main.fxml)
    // =====================================================

    @FXML
    private void handleCompose() {
        // Nuova mail senza prefill
        openCompose(null, null);
    }

    @FXML
    private void handleReplySelected() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        openCompose("REPLY", selected);
    }

    @FXML
    private void handleReplyAllSelected() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        openCompose("REPLY_ALL", selected);
    }

    @FXML
    private void handleForwardSelected() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) return;
        openCompose("FORWARD", selected);
    }

    @FXML
    private void handleDeleteSelected() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        String me = model.getUserEmail();
        if (me == null || me.isBlank()) return;

        mail.send(Command.DELETE_EMAIL, me, selected.getUuid())
                .thenAccept(r -> Platform.runLater(() -> {
                    // Rimuovo dal model locale (così la listview si aggiorna)
                    model.getInbox().removeIf(x -> x != null && x.getUuid().equals(selected.getUuid()));
                    updateNewMailLabel();
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> model.setServerOnline(false));
                    return null;
                });
    }

    /**
     * Apre compose.fxml.
     * Se mode è valorizzato, precompilo in Reply / ReplyAll / Forward.
     * (la logica del prefill sta in ComposeController)
     */
    private void openCompose(String mode, Email selected) {
        try {
            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/it/unito/prog/client/view/compose.fxml")
            );
            Scene scene = new Scene(loader.load());

            if (mode != null && selected != null) {
                ComposeController c = loader.getController();
                if ("REPLY".equals(mode)) c.prefillReply(selected, false);
                else if ("REPLY_ALL".equals(mode)) c.prefillReply(selected, true);
                else if ("FORWARD".equals(mode)) c.prefillForward(selected);
            }

            Stage stage = new Stage();
            stage.setTitle("Compose");
            stage.setScene(scene);
            stage.show();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    /**
     * Apre la finestra di dettaglio della mail selezionata.
     * Prima la marco localmente come letta (così l'UI cambia subito),
     * poi mando READ_EMAIL al server per persistere la lettura.
     */
    private void openSelectedEmail() {
        Email selected = inboxList.getSelectionModel().getSelectedItem();
        if (selected == null) return;

        String me = model.getUserEmail();
        if (me == null || me.isBlank()) return;

        // Aggiornamento UI immediato
        selected.setRead(true);
        inboxList.refresh();
        updateNewMailLabel();

        // Notifico il server in parallelo
        mail.send(Command.READ_EMAIL, me, selected.getUuid())
                .thenAccept(r -> Platform.runLater(() -> {
                    try {
                        FXMLLoader loader = new FXMLLoader(
                                getClass().getResource("/it/unito/prog/client/view/email_detail.fxml")
                        );
                        Scene scene = new Scene(loader.load());

                        EmailDetailController c = loader.getController();
                        c.setEmail(selected);

                        Stage stage = new Stage();
                        stage.setTitle("Dettaglio email");
                        stage.setScene(scene);
                        stage.show();
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }))
                .exceptionally(ex -> {
                    Platform.runLater(() -> model.setServerOnline(false));
                    return null;
                });
    }

    /**
     * Logout:
     * - fermo il polling
     * - pulisco il model locale
     * - torno alla schermata di login
     */
    @FXML
    private void handleLogout() {
        try {
            if (refreshTimeline != null) refreshTimeline.stop();

            model.getInbox().clear();
            model.setUserEmail(null);
            model.setServerOnline(false);
            lastSyncEpochMs = 0L;

            FXMLLoader loader = new FXMLLoader(
                    getClass().getResource("/it/unito/prog/client/view/login.fxml")
            );
            Scene scene = new Scene(loader.load());

            Stage stage = (Stage) inboxList.getScene().getWindow();
            stage.setScene(scene);
            stage.setTitle("Mail Client - Login");
            stage.show();

        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
