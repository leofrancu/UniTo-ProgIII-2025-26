package it.unito.prog.lib.utils;

import java.util.regex.Pattern;

/**
 * MailUtil
 *
 * Classe di utilità per la validazione sintattica degli indirizzi email.
 * Viene usata sia lato client che lato server per evitare
 * controlli duplicati sparsi nel codice.
 *
 * Qui controlliamo solo il formato, non l'esistenza reale dell'email.
 */
public final class MailUtil {

    // Regex per verificare che l'email abbia una struttura valida
    // È case-insensitive per gestire correttamente lettere maiuscole/minuscole
    private static final Pattern PATTERN = Pattern.compile(
            "^[a-z0-9_+&*-]+(?:\\.[a-z0-9_+&*-]+)*@" +
                    "(?:[a-z0-9-]+\\.)+[a-z]{2,7}$",
            Pattern.CASE_INSENSITIVE
    );

    /**
     * Verifica se una stringa rispetta il formato sintattico di un'email.
     * Ritorna false se la stringa è null o non matcha la regex.
     */
    public static boolean validate(String email) {
        return email != null && PATTERN.matcher(email).matches();
    }
}
