package it.unito.prog.client.controller;

import it.unito.prog.client.app.ClientApp;
import it.unito.prog.lib.enums.Command;
import it.unito.prog.lib.enums.ServerResponse;
import it.unito.prog.lib.objects.Email;
import it.unito.prog.lib.utils.EmailJsonCodec;
import it.unito.prog.lib.utils.MailUtil;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.util.Duration;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;
import java.util.stream.Collectors;

/**
 * ComposeController
 *
 * Controller della finestra "Nuova mail".
 * Qui gestisco:
 * - prefill di Reply / Reply-All / Forward (per non riscrivere a mano)
 * - validazioni lato client (destinatari, body, ecc.)
 * - invio al server con comando SEND_EMAIL
 *
 * Nota: l'invio è async, quindi gli aggiornamenti UI li faccio con Platform.runLater().
 */
public class ComposeController {

    // === Campi collegati al file FXML ===
    @FXML private TextField toField;
    @FXML private TextField subjectField;
    @FXML private TextArea bodyArea;

    // Label in alto/basso per mostrare errori o conferme all'utente
    @FXML private Label statusLabel;

    @FXML
    private void initialize() {
        // Appena apro la finestra, la label deve partire pulita
        clearStatus();
    }

    // =====================================================
    // PREFILL (chiamati dal MainController quando apro la finestra)
    // =====================================================

    /**
     * Prefill per Reply o Reply-All.
     * - Reply: mando al mittente originale
     * - Reply-All: includo anche gli altri destinatari (ma non me stesso)
     */
    public void prefillReply(Email original, boolean replyAll) {
        if (original == null) return;

        String me = ClientApp.model().getUserEmail();

        // LinkedHashSet: niente duplicati ma mantengo un ordine "umano"
        Set<String> to = new LinkedHashSet<>();

        // Reply va sempre al mittente originale (se presente)
        if (original.getSender() != null && !original.getSender().isBlank()) {
            to.add(original.getSender().trim());
        }

        // Reply-All: aggiungo anche i destinatari originali
        if (replyAll && original.getRecipients() != null) {
            for (String r : original.getRecipients()) {
                if (r != null && !r.isBlank()) to.add(r.trim());
            }
        }

        // Non ha senso includere l'utente stesso nei destinatari
        if (me != null && !me.isBlank()) {
            to.remove(me.trim());
        }

        // Subject: aggiungo "Re:" solo se non è già presente
        String subj = safeTrim(original.getSubject());
        if (!subj.toLowerCase().startsWith("re:")) {
            subj = "Re: " + subj;
        }

        toField.setText(String.join(" ", to));
        subjectField.setText(subj);

        // Metto il messaggio originale quotato nel body così si capisce il contesto
        bodyArea.setText(buildQuotedBlock(original));

        clearStatus();
    }

    /**
     * Prefill per Forward.
     * L'inoltro parte senza destinatari, perché li decide l'utente.
     */
    public void prefillForward(Email original) {
        if (original == null) return;

        // Subject: aggiungo "Fwd:" (o "Fw:") se non è già presente
        String subj = safeTrim(original.getSubject());
        String lower = subj.toLowerCase();
        if (!lower.startsWith("fwd:") && !lower.startsWith("fw:")) {
            subj = "Fwd: " + subj;
        }

        toField.setText("");
        subjectField.setText(subj);

        // Nel body preparo un blocco "inoltrato" con info base
        bodyArea.setText(buildForwardBlock(original));

        clearStatus();
    }

    // Costruisce un blocco quotato (stile "messaggio originale") per le reply
    private String buildQuotedBlock(Email original) {
        String sender = safeTrim(original.getSender());
        String subject = safeTrim(original.getSubject());
        String body = original.getBody() == null ? "" : original.getBody();

        return "\n\n"
                + "---- Messaggio originale ----\n"
                + "Da: " + sender + "\n"
                + "Oggetto: " + subject + "\n\n"
                + body + "\n";
    }

    // Costruisce un blocco per forward con info utili (Da/A/Oggetto)
    private String buildForwardBlock(Email original) {
        String sender = safeTrim(original.getSender());
        String recipients = (original.getRecipients() == null)
                ? ""
                : original.getRecipients().stream()
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
        String subject = safeTrim(original.getSubject());
        String body = original.getBody() == null ? "" : original.getBody();

        return "\n\n"
                + "---- Inoltrato ----\n"
                + "Da: " + sender + "\n"
                + "A: " + recipients + "\n"
                + "Oggetto: " + subject + "\n\n"
                + body + "\n";
    }

    // =====================================================
    // ACTIONS (bottoni della GUI)
    // =====================================================

    /**
     * Gestisce il click su "Invia".
     * Faccio prima controlli lato client, così evito chiamate inutili al server.
     * Se tutto è ok, preparo Email -> JSON e mando la richiesta SEND_EMAIL.
     */
    @FXML
    private void handleSend() {
        clearStatus();

        // Senza utente loggato non ha senso mandare email
        String me = ClientApp.model().getUserEmail();
        if (me == null || me.isBlank()) {
            setError("Utente non autenticato.");
            return;
        }

        // 1) Parsing destinatari: permetto più separatori perché è più comodo da usare
        List<String> recipients = parseRecipients(toField.getText());
        if (recipients.isEmpty()) {
            setError("Inserire almeno un destinatario.");
            return;
        }

        // 2) Validazione sintattica email: controllo formato prima di mandare al server
        for (String r : recipients) {
            if (!MailUtil.validate(r)) {
                setError("Destinatario non valido: " + r);
                return;
            }
        }

        // 3) Subject opzionale (se è vuoto va bene)
        String subject = safeTrim(subjectField.getText());

        // 4) Body obbligatorio: evitare email vuote
        String body = bodyArea.getText();
        if (body == null || body.trim().isEmpty()) {
            setError("Inserire il testo della mail (corpo del messaggio) prima di inviare.");
            return;
        }

        // 5) Creo l'oggetto Email e lo converto in JSON "puro" (stringa)
        Email email = new Email(me, recipients, subject, body);
        String payload = EmailJsonCodec.toJson(email).toString();

        // 6) Chiamata al server: è async, quindi la UI non si blocca
        ClientApp.mail()
                .send(Command.SEND_EMAIL, me, payload)
                .thenAccept(this::handleSendResponse)
                .exceptionally(ex -> {
                    // Se fallisce la richiesta (es. server giù), aggiorno la UI nel thread JavaFX
                    Platform.runLater(() -> setError("Server non raggiungibile. Riprova più tardi."));
                    return null;
                });
    }

    /**
     * Interpreta la risposta del server dopo SEND_EMAIL e mostra un messaggio nella GUI.
     * La risposta è un JSON con "status" + eventuali args.
     */
    private void handleSendResponse(JSONObject res) {
        Platform.runLater(() -> {
            ServerResponse sr = ServerResponse.fromString(res.optString("status", "UNKNOWN"));

            if (sr == ServerResponse.OK) {
                setSuccess("Mail inviata correttamente!");
                // Chiudo dopo un attimo così l'utente vede la conferma
                closeAfterDelay(1.6);
                return;
            }

            // Caso tipico: alcuni destinatari non esistono sul server
            if (sr == ServerResponse.USER_NOT_FOUND) {
                String invalid = "";
                try {
                    JSONArray args = res.optJSONArray("args");
                    invalid = (args == null) ? "" : args.optString(0, "");
                } catch (Exception ignored) { }

                if (invalid == null || invalid.isBlank()) {
                    setError("Uno o più destinatari non esistono sul server.");
                } else {
                    setError("Destinatari inesistenti: " + invalid);
                }
                return;
            }

            if (sr == ServerResponse.WRONG_ADDRESS_FORMAT) {
                setError("Formato indirizzo non valido.");
                return;
            }

            if (sr == ServerResponse.MISSING_PARAMS) {
                setError("Richiesta non valida: parametri mancanti.");
                return;
            }

            // Fallback: messaggio generico (comunque utile per capire cosa è successo)
            setError("Errore invio: " + sr);
        });
    }

    /**
     * Click su "Annulla": chiudo la finestra senza fare nulla.
     */
    @FXML
    private void handleCancel() {
        closeWindow();
    }

    // =====================================================
    // HELPERS (metodi piccoli per tenere pulito il controller)
    // =====================================================

    /**
     * Parsing destinatari con separatori multipli:
     * virgola, punto e virgola, spazi e newline.
     * In più tolgo duplicati per evitare invii ripetuti.
     */
    private List<String> parseRecipients(String raw) {
        if (raw == null) return List.of();
        String cleaned = raw.trim();
        if (cleaned.isEmpty()) return List.of();

        return Arrays.stream(cleaned.split("[,;\\s]+"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
    }

    // Trim "safe" per evitare NPE
    private String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }

    // Pulisce la label (di default metto rosso perché la uso spesso per errori)
    private void clearStatus() {
        if (statusLabel != null) {
            statusLabel.setText("");
            statusLabel.setStyle("-fx-text-fill: red;");
        }
    }

    private void setError(String msg) {
        if (statusLabel != null) {
            statusLabel.setStyle("-fx-text-fill: red;");
            statusLabel.setText(msg);
        }
    }

    private void setSuccess(String msg) {
        if (statusLabel != null) {
            statusLabel.setStyle("-fx-text-fill: #1b7f2a; -fx-font-weight: bold;");
            statusLabel.setText(msg);
        }
    }

    // Chiude la finestra dopo un delay (così la conferma resta visibile un attimo)
    private void closeAfterDelay(double seconds) {
        PauseTransition delay = new PauseTransition(Duration.seconds(seconds));
        delay.setOnFinished(e -> closeWindow());
        delay.playFromStart();
    }

    // Recupero lo Stage dalla scena e chiudo la finestra
    private void closeWindow() {
        if (statusLabel != null && statusLabel.getScene() != null) {
            Stage stage = (Stage) statusLabel.getScene().getWindow();
            if (stage != null) stage.close();
        }
    }
}
