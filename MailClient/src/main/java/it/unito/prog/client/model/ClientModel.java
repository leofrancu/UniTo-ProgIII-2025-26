package it.unito.prog.client.model;

import it.unito.prog.lib.objects.Email;
import javafx.beans.property.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.util.List;

/**
 * ClientModel
 *
 * Model del MailClient.
 * Mantiene lo stato dell'applicazione lato client:
 * - utente loggato
 * - stato del server (online/offline)
 * - inbox delle email
 *
 * Uso le Property di JavaFX così la GUI può osservare i cambiamenti
 * senza dover aggiornare manualmente le view.
 */
public class ClientModel {

    // Email dell'utente autenticato (osservabile dalla GUI)
    private final StringProperty userEmail = new SimpleStringProperty();

    // Indica se il server è raggiungibile o meno
    // Viene aggiornato in base alle risposte alle chiamate di polling
    private final BooleanProperty serverOnline = new SimpleBooleanProperty(true);

    // Lista delle email in inbox
    // È ObservableList per permettere il binding diretto con la ListView
    private final ObservableList<Email> inbox = FXCollections.observableArrayList();

    // ===================== USER =====================

    public String getUserEmail() {
        return userEmail.get();
    }

    public void setUserEmail(String email) {
        this.userEmail.set(email);
    }

    public StringProperty userEmailProperty() {
        return userEmail;
    }

    // ===================== SERVER STATUS =====================

    public boolean isServerOnline() {
        return serverOnline.get();
    }

    public void setServerOnline(boolean online) {
        this.serverOnline.set(online);
    }

    public BooleanProperty serverOnlineProperty() {
        return serverOnline;
    }

    // ===================== INBOX =====================

    public ObservableList<Email> getInbox() {
        return inbox;
    }

    /**
     * Sostituisce completamente il contenuto della inbox.
     * Usato tipicamente dopo una LIST_EMAILS (full refresh).
     */
    public void setInbox(List<Email> emails) {
        inbox.setAll(emails);
    }

    /**
     * Svuota la inbox locale.
     * Usato su logout o quando resetto lo stato del client.
     */
    public void clearInbox() {
        inbox.clear();
    }
}
