package it.unito.prog.lib.enums;

/**
 * MailFolder
 *
 * Enum che rappresenta le cartelle di posta gestite dal server.
 * Al momento il progetto supporta solo la INBOX, ma usare un enum
 * rende più semplice estendere in futuro (es. SENT, TRASH).
 */
public enum MailFolder {

    // Cartella principale delle email ricevute
    INBOX;

    /**
     * Converte una stringa nel MailFolder corrispondente.
     * Se la stringa non è valida, ritorna INBOX come valore di default
     * per evitare errori nel parsing del protocollo.
     */
    public static MailFolder fromString(String s) {
        try {
            return MailFolder.valueOf(s.toUpperCase());
        } catch (Exception e) {
            return INBOX;
        }
    }
}
