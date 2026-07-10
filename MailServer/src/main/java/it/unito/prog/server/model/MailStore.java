package it.unito.prog.server.model;

import it.unito.prog.lib.enums.MailFolder;
import it.unito.prog.lib.objects.Email;
import it.unito.prog.lib.utils.EmailTxtCodec;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * MailStore
 *
 * Persistenza delle mailbox lato server su filesystem.
 * Struttura delle cartelle (rootDir = "data" di default):
 *   data/<userEmail>/INBOX/<uuid>.txt
 *
 * Concorrenza:
 * - lock per utente (inbox): richieste su utenti diversi possono procedere in parallelo,
 *   mentre sulla stessa inbox restano serializzate (niente corruzione file).
 * - per invii multi-destinatario: lock globale "sendLock" per evitare deadlock in modo semplice.
 */
public class MailStore {

    // Directory root che contiene tutte le mailbox degli utenti (es. data/)
    private final Path rootDir;

    // Mappa utente -> lock della sua inbox (creato on-demand)
    private final ConcurrentHashMap<String, ReentrantLock> userLocks = new ConcurrentHashMap<>();

    // Lock globale solo per serializzare gli invii (multi-inbox) ed evitare deadlock
    private final ReentrantLock sendLock = new ReentrantLock();

    public MailStore(Path rootDir) {
        this.rootDir = rootDir;
        try {
            Files.createDirectories(rootDir);
        } catch (IOException e) {
            throw new RuntimeException("Impossibile creare la directory root del MailStore", e);
        }
    }

    // =====================================================
    // Locking
    // =====================================================

    /**
     * Ritorna il lock associato all'utente.
     * (fair=false: più semplice e più performante; per il progetto non serve fairness)
     */
    private ReentrantLock lockForUser(String userEmail) {
        return userLocks.computeIfAbsent(userEmail, u -> new ReentrantLock());
    }

    // =====================================================
    // Utility private (costruzione path + I/O)
    // =====================================================

    // Path della inbox di un utente: data/<user>/INBOX
    private Path userInboxPath(String userEmail) {
        return rootDir.resolve(userEmail).resolve(MailFolder.INBOX.name());
    }

    // Path del file email: data/<user>/INBOX/<uuid>.txt
    private Path emailPath(String userEmail, String uuid) {
        return userInboxPath(userEmail).resolve(uuid + ".txt");
    }

    /**
     * Crea (se manca) la cartella della inbox dell'utente.
     */
    private void ensureUser(String userEmail) {
        try {
            Files.createDirectories(userInboxPath(userEmail));
        } catch (IOException e) {
            throw new RuntimeException("Errore creazione mailbox per " + userEmail, e);
        }
    }

    /**
     * Legge una mail da file.
     * Se il file non esiste o non si riesce a leggere, ritorna null.
     */
    private Email readEmail(Path path) {
        try {
            if (!Files.exists(path)) return null;

            List<String> lines = Files.readAllLines(path);
            return EmailTxtCodec.deserialize(lines).orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * Scrive una mail su file usando il formato testuale definito da EmailTxtCodec.
     */
    private void writeEmail(Path path, Email email) {
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, EmailTxtCodec.serialize(email));
        } catch (IOException e) {
            throw new RuntimeException("Errore scrittura email (.txt)", e);
        }
    }

    // =====================================================
    // API pubbliche
    // =====================================================

    /**
     * Crea la mailbox dell'utente se non esiste.
     * Lock per evitare race tra più thread che creano la stessa cartella.
     */
    public void ensureUserExists(String userEmail) {
        ReentrantLock lock = lockForUser(userEmail);
        lock.lock();
        try {
            ensureUser(userEmail);
        } finally {
            lock.unlock();
        }
    }

    /**
     * Ritorna tutte le mail della inbox dell'utente (ordinate per lastModified desc).
     */
    public List<Email> getEmailDataForUser(String userEmail) {
        ReentrantLock lock = lockForUser(userEmail);
        lock.lock();
        try {
            ensureUser(userEmail);

            File[] files = userInboxPath(userEmail)
                    .toFile()
                    .listFiles((dir, name) -> name.endsWith(".txt"));

            List<Email> emails = new ArrayList<>();
            if (files == null) return emails;

            Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());

            for (File f : files) {
                Email e = readEmail(f.toPath());
                if (e != null) emails.add(e);
            }
            return emails;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Ritorna solo le mail con sentEpoch > sinceEpoch (usato dal polling).
     * Nota: getEmailDataForUser() è già thread-safe (lock per utente), quindi qui non relocko.
     */
    public List<Email> getNewEmailsForUser(String userEmail, long sinceEpoch) {
        List<Email> all = getEmailDataForUser(userEmail);
        List<Email> result = new ArrayList<>();
        for (Email e : all) {
            if (e.getSentEpoch() > sinceEpoch) result.add(e);
        }
        return result;
    }

    /**
     * Salva una mail nella inbox di tutti i destinatari.
     *
     * Concorrenza:
     * - questa è l'unica operazione "multi-inbox" (multi destinatari).
     * - per semplicità ed evitare deadlock: serializzo gli invii con un lock globale (sendLock).
     * - dentro, per coerenza con le altre operazioni, locko la singola inbox mentre scrivo.
     */
    public void inviaMail(Email email) {
        List<String> recipients = email.getRecipients() == null ? List.of() : email.getRecipients();

        sendLock.lock();
        try {
            for (String recipient : recipients) {
                if (recipient == null || recipient.isBlank()) continue;

                ReentrantLock l = lockForUser(recipient);
                l.lock();
                try {
                    ensureUser(recipient);
                    writeEmail(emailPath(recipient, email.getUuid()), email);
                } finally {
                    l.unlock();
                }
            }
        } finally {
            sendLock.unlock();
        }
    }

    /**
     * Marca una mail come letta aggiornando il file.
     * Se la mail non esiste ritorna null (così il server può rispondere NOT_FOUND).
     */
    public Email setReadMail(String userEmail, String uuid) {
        ReentrantLock lock = lockForUser(userEmail);
        lock.lock();
        try {
            ensureUser(userEmail);
            Path path = emailPath(userEmail, uuid);

            Email email = readEmail(path);
            if (email == null) return null;

            email.setRead(true);
            writeEmail(path, email);
            return email;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Elimina fisicamente il file della mail.
     * Ritorna true se il file esisteva ed è stato eliminato.
     */
    public boolean deleteEmail(String userEmail, String uuid) {
        ReentrantLock lock = lockForUser(userEmail);
        lock.lock();
        try {
            ensureUser(userEmail);
            Path path = emailPath(userEmail, uuid);

            try {
                return Files.deleteIfExists(path);
            } catch (IOException e) {
                return false;
            }
        } finally {
            lock.unlock();
        }
    }

    /**
     * Conta quante mail non lette ci sono (scansionando la inbox).
     */
    public int countUnread(String userEmail) {
        ReentrantLock lock = lockForUser(userEmail);
        lock.lock();
        try {
            int count = 0;
            for (Email e : getEmailDataForUser(userEmail)) {
                if (!e.isRead()) count++;
            }
            return count;
        } finally {
            lock.unlock();
        }
    }
}
