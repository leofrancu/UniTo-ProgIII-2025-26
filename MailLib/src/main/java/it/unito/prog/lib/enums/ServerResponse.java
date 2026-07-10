package it.unito.prog.lib.enums;

/**
 * ServerResponse
 *
 * Enum che rappresenta le risposte standard che il server può inviare al client.
 * Serve per uniformare la comunicazione ed evitare stringhe “magiche” sparse
 * nel codice.
 *
 * Ogni risposta può avere un messaggio leggibile associato, pensato
 * principalmente per essere mostrato nella GUI del client.
 */
public enum ServerResponse {

    // Operazione andata a buon fine (nessun messaggio da mostrare)
    OK(null),

    // Errore generico non meglio specificato
    UNKNOWN("Unknown error"),

    // L'utente richiesto non esiste sul server
    USER_NOT_FOUND("User not found"),

    // Il server non è raggiungibile o non risponde
    SERVER_OFFLINE("Server offline"),

    // Formato dell'indirizzo email non valido
    WRONG_ADDRESS_FORMAT("Invalid email address format"),

    // Parametri mancanti nella richiesta del client
    MISSING_PARAMS("Missing params"),

    // Risorsa richiesta non trovata (es. email inesistente)
    RESOURCE_NOT_FOUND("Resource not found"),

    // Errore di I/O lato server
    IO_ERROR("Server I/O error");

    // Messaggio testuale opzionale da mostrare all'utente
    public final String readable;

    ServerResponse(String readable) {
        this.readable = readable;
    }

    /**
     * Converte una stringa nella risposta corrispondente.
     * Se la stringa non è valida, ritorna UNKNOWN come fallback.
     */
    public static ServerResponse fromString(String s) {
        try {
            return ServerResponse.valueOf(s);
        } catch (Exception e) {
            return UNKNOWN;
        }
    }

    /**
     * Rappresentazione testuale della risposta.
     * Usata direttamente nel protocollo client-server.
     */
    @Override
    public String toString() {
        return name();
    }
}
