package it.unito.prog.lib.objects;

import java.io.Serializable;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Email
 *
 * Oggetto di dominio che rappresenta una singola email del sistema.
 * È condiviso tra client e server, quindi sta nel modulo "lib".
 *
 * La classe è Serializable perché l'oggetto può essere scambiato
 * tramite socket usando stream Java.
 */
public class Email implements Serializable {

    private static final long serialVersionUID = 1L;

    // Identificatore univoco della mail: una volta assegnato non deve cambiare
    private final String uuid;

    // Email del mittente
    private String sender;

    // Lista dei destinatari della mail
    private List<String> recipients;

    // Oggetto della mail
    private String subject;

    // Corpo testuale della mail
    private String body;

    // Data di invio salvata come epoch millis (più semplice da gestire su file/rete)
    private long sentEpoch;

    // Indica se la mail è stata letta dal client
    private boolean read;

    /**
     * Costruttore usato quando il client crea una nuova email da inviare.
     * UUID e timestamp vengono generati subito per avere una mail completa.
     */
    public Email(String sender, List<String> recipients, String subject, String body) {
        this.uuid = UUID.randomUUID().toString();
        this.sender = sender;
        this.recipients = recipients;
        this.subject = subject;
        this.body = body;

        // Uso epoch millis per evitare problemi di formati di data
        this.sentEpoch = Instant.now().toEpochMilli();
        this.read = false;
    }

    /**
     * Costruttore completo usato quando l'email esiste già
     * (es. letta da file .txt o ricevuta dal server).
     */
    public Email(
            String uuid,
            String sender,
            List<String> recipients,
            String subject,
            String body,
            long sentEpoch,
            boolean read
    ) {
        this.uuid = uuid;
        this.sender = sender;
        this.recipients = recipients;
        this.subject = subject;
        this.body = body;
        this.sentEpoch = sentEpoch;
        this.read = read;
    }

    // Getter: uuid non ha setter perché rappresenta l'identità della mail

    public String getUuid() {
        return uuid;
    }

    public String getSender() {
        return sender;
    }

    public List<String> getRecipients() {
        return recipients;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public long getSentEpoch() {
        return sentEpoch;
    }

    public boolean isRead() {
        return read;
    }

    /**
     * Imposta lo stato di lettura della mail.
     * Ritorna this per permettere uno stile fluent se serve.
     */
    public Email setRead(boolean read) {
        this.read = read;
        return this;
    }

    /**
     * Permette di impostare manualmente il timestamp di invio.
     * Utile se si vuole che il server sia l'autorità sulla data.
     */
    public Email setSentEpoch(long sentEpoch) {
        this.sentEpoch = sentEpoch;
        return this;
    }

    /**
     * Due email sono considerate uguali se hanno lo stesso UUID.
     * Gli altri campi possono cambiare (es. read) senza cambiare identità.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Email)) return false;
        Email e = (Email) o;
        return Objects.equals(uuid, e.uuid);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uuid);
    }

    /**
     * Rappresentazione breve dell'email,
     * utile per liste (inbox) e per debug.
     */
    @Override
    public String toString() {
        return subject + " — " + sender;
    }
}
