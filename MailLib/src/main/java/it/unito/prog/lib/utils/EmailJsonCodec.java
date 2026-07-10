package it.unito.prog.lib.utils;

import it.unito.prog.lib.objects.Email;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * EmailJsonCodec
 *
 * Classe di utilità che si occupa di convertire Email in JSON e viceversa.
 * Viene usata per scambiare dati testuali tra client e server tramite socket,
 * evitando la serializzazione Java binaria.
 *
 * Non mantiene stato: contiene solo metodi statici.
 */
public final class EmailJsonCodec {

    // Costruttore privato: la classe non deve essere istanziata
    private EmailJsonCodec() {}

    /**
     * Converte una Email in un JSONObject.
     * Tutti i campi principali vengono copiati nel JSON,
     * in modo da poter ricostruire l'oggetto lato ricezione.
     */
    public static JSONObject toJson(Email e) {
        JSONObject o = new JSONObject();
        if (e == null) return o;

        o.put("uuid", e.getUuid());
        o.put("sender", safe(e.getSender()));

        // I destinatari vengono salvati come array JSON
        JSONArray rec = new JSONArray();
        if (e.getRecipients() != null) {
            for (String r : e.getRecipients()) {
                if (r != null && !r.isBlank()) {
                    rec.put(r.trim());
                }
            }
        }
        o.put("recipients", rec);

        // Subject e body vengono salvati come stringhe semplici
        o.put("subject", safe(e.getSubject()));
        o.put("body", safe(e.getBody()));

        // Metadati utili per ricostruire lo stato della mail
        o.put("sentEpoch", e.getSentEpoch());
        o.put("read", e.isRead());

        return o;
    }

    /**
     * Ricostruisce una Email a partire da un JSONObject ricevuto.
     * Uso optXXX per essere più tollerante in caso di campi mancanti
     * o JSON non perfettamente formattato.
     */
    public static Email fromJson(JSONObject o) {
        if (o == null) return null;

        String uuid = o.optString("uuid", "");
        String sender = o.optString("sender", "");

        // Parsing dei destinatari dall'array JSON
        JSONArray rec = o.optJSONArray("recipients");
        List<String> recipients = new ArrayList<>();
        if (rec != null) {
            for (int i = 0; i < rec.length(); i++) {
                String r = rec.optString(i, "");
                if (r != null && !r.isBlank()) {
                    recipients.add(r.trim());
                }
            }
        }

        String subject = o.optString("subject", "");
        String body = o.optString("body", "");
        long sentEpoch = o.optLong("sentEpoch", 0L);
        boolean read = o.optBoolean("read", false);

        // Uso il costruttore completo per ripristinare l'email con tutti i campi
        return new Email(uuid, sender, recipients, subject, body, sentEpoch, read);
    }

    /**
     * Converte una lista di Email in un JSONArray.
     * Utile per inviare l'inbox o più email in un'unica risposta.
     */
    public static JSONArray toJsonArray(List<Email> emails) {
        JSONArray a = new JSONArray();
        if (emails == null) return a;

        for (Email e : emails) {
            a.put(toJson(e));
        }
        return a;
    }

    /**
     * Ricostruisce una lista di Email a partire da un JSONArray ricevuto.
     * Ogni elemento viene convertito singolarmente.
     */
    public static List<Email> fromJsonArray(JSONArray a) {
        List<Email> out = new ArrayList<>();
        if (a == null) return out;

        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            Email e = fromJson(o);
            if (e != null) {
                out.add(e);
            }
        }
        return out;
    }

    /**
     * Metodo di supporto per evitare valori null nei campi testuali.
     * Semplifica la serializzazione e il parsing lato ricezione.
     */
    private static String safe(String s) {
        return s == null ? "" : s;
    }
}
