package it.unito.prog.lib.enums;

/**
 * Command
 *
 * Enum che rappresenta i comandi supportati dal protocollo client-server.
 * Ogni comando corrisponde a un'operazione che il client può richiedere
 * al server tramite socket.
 *
 * Per ogni comando è indicato il numero di parametri attesi, così
 * il parsing dei messaggi è più semplice e controllabile.
 */
public enum Command {

    // Comando di test per verificare che la connessione sia attiva
    PING(0),

    // Login dell'utente (email come unico parametro)
    LOGIN(1),

    // Richiesta di tutte le email dell'utente
    LIST_EMAILS(0),

    // Richiesta delle email nuove a partire da un certo timestamp
    // Parametro: sinceEpoch (long)
    LIST_NEW_EMAILS(1),

    // Controllo rapido per verificare se ci sono nuove email
    CHECK_EMAILS(0),

    // Invio di una nuova email (oggetto Email serializzato)
    SEND_EMAIL(1),

    // Lettura di una singola email tramite UUID
    READ_EMAIL(1),

    // Eliminazione di una email tramite UUID
    DELETE_EMAIL(1);

    // Numero di parametri che il comando si aspetta
    public final int params;

    Command(int params) {
        this.params = params;
    }

    /**
     * Converte una stringa nel comando corrispondente.
     * Uso toUpperCase per rendere il parsing case-insensitive.
     * Ritorna null se il comando non è riconosciuto.
     */
    public static Command fromString(String s) {
        try {
            return Command.valueOf(s.toUpperCase());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Rappresentazione testuale del comando.
     * Viene usata direttamente nel protocollo.
     */
    @Override
    public String toString() {
        return name().toUpperCase();
    }
}
