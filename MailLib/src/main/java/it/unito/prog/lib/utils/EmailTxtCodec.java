package it.unito.prog.lib.utils;

import it.unito.prog.lib.objects.Email;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * EmailTxtCodec
 *
 * Classe di supporto per salvare e leggere le email da file di testo.
 * Il formato è volutamente semplice e leggibile, così è facile
 * fare debug e controllare i file a mano.
 *
 * Ogni email è salvata come un blocco delimitato da BEGIN_EMAIL / END_EMAIL.
 */
public final class EmailTxtCodec {

    // Classe di utilità: non ha senso istanziarla
    private EmailTxtCodec() {}

    /**
     * Converte una Email in una stringa testuale pronta da scrivere su file.
     * Subject e body vengono codificati per evitare problemi con newline
     * o caratteri speciali.
     */
    public static String serialize(Email email) {
        // I destinatari vengono salvati come stringa separata da virgole
        String to = String.join(",", email.getRecipients() == null ? List.of() : email.getRecipients());

        return String.join("\n",
                "BEGIN_EMAIL",
                "UUID=" + email.getUuid(),
                "FROM=" + safe(email.getSender()),
                "TO=" + safe(to),

                // Subject e body possono contenere caratteri “sporchi”, quindi li encodiamo
                "SUBJECT=" + enc(nullToEmpty(email.getSubject())),
                "BODY=" + enc(nullToEmpty(email.getBody())),

                // Timestamp e stato di lettura servono per ricostruire l’email correttamente
                "DATE=" + email.getSentEpoch(),
                "READ=" + (email.isRead() ? "1" : "0"),

                "END_EMAIL",
                "" // newline finale per separare meglio i blocchi su file
        );
    }

    /**
     * Ricostruisce una Email a partire da un blocco di righe letto da file.
     * Se qualcosa non torna (blocco incompleto o malformato),
     * ritorna Optional.empty() invece di lanciare eccezioni.
     */
    public static Optional<Email> deserialize(List<String> blockLines) {
        if (blockLines == null || blockLines.isEmpty()) return Optional.empty();

        // Controllo minimo sui delimitatori
        if (!"BEGIN_EMAIL".equals(blockLines.get(0).trim())) return Optional.empty();
        if (!"END_EMAIL".equals(blockLines.get(blockLines.size() - 1).trim())) return Optional.empty();

        // Mappa temporanea per raccogliere i campi chiave=valore
        Map<String, String> map = new HashMap<>();

        // Scorriamo solo le righe interne al blocco
        for (int i = 1; i < blockLines.size() - 1; i++) {
            String line = blockLines.get(i);
            int idx = line.indexOf('=');

            // Se la riga non è nel formato corretto, la saltiamo
            if (idx <= 0) continue;

            String key = line.substring(0, idx).trim();
            String value = line.substring(idx + 1);
            map.put(key, value);
        }

        try {
            // Campi obbligatori: senza questi l’email non ha senso
            String uuid = required(map, "UUID");
            String from = required(map, "FROM");

            // Parsing dei destinatari (separati da virgole)
            String toRaw = map.getOrDefault("TO", "");
            List<String> recipients = toRaw.isBlank()
                    ? List.of()
                    : Arrays.stream(toRaw.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .toList();

            // Subject e body vanno decodificati perché erano stati encodati
            String subject = dec(map.getOrDefault("SUBJECT", ""));
            String body = dec(map.getOrDefault("BODY", ""));

            // Data di invio salvata come epoch millis
            long date = Long.parseLong(required(map, "DATE"));

            // Stato di lettura: 1 = letto, 0 = non letto
            boolean read = "1".equals(map.getOrDefault("READ", "0"));

            // Usiamo il costruttore completo per ripristinare lo stato originale
            return Optional.of(new Email(uuid, from, recipients, subject, body, date, read));

        } catch (Exception ex) {
            // Se qualcosa va storto, consideriamo il blocco non valido
            return Optional.empty();
        }
    }

    // ===== Metodi di supporto =====

    /**
     * Recupera un valore obbligatorio dalla mappa.
     * Se manca, il blocco è considerato non valido.
     */
    private static String required(Map<String, String> map, String key) {
        String v = map.get(key);
        if (v == null) throw new IllegalArgumentException("Missing key: " + key);
        return v;
    }

    /**
     * Evita problemi con stringhe null durante la serializzazione.
     */
    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    /**
     * Per FROM e TO non serve encoding, ma evitiamo comunque null.
     */
    private static String safe(String s) {
        return s == null ? "" : s;
    }

    /**
     * Encoding UTF-8 per mantenere subject e body su una sola riga nel file.
     */
    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /**
     * Decoding complementare all’encoding usato in serialize().
     */
    private static String dec(String s) {
        if (s == null) return "";
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }
}
