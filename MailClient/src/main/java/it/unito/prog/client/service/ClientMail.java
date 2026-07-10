package it.unito.prog.client.service;

import it.unito.prog.lib.enums.Command;
import it.unito.prog.lib.enums.ServerResponse;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ClientMail
 *
 * Service di rete del MailClient.
 * Qui è incapsulata tutta la comunicazione client ↔ server:
 * - apertura socket
 * - costruzione richiesta JSON
 * - invio comando
 * - lettura risposta
 *
 * I controller non parlano mai direttamente con i socket,
 * ma passano sempre da questa classe.
 */
public class ClientMail implements AutoCloseable {

    // Host e porta del server
    private final String host;
    private final int port;

    // Thread pool per eseguire le richieste senza bloccare la UI JavaFX
    private final ExecutorService pool = Executors.newFixedThreadPool(8);

    public ClientMail(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * Invia un comando al server in modo asincrono.
     *
     * Flusso:
     * 1) costruisco il JSON di richiesta (auth + cmd + params)
     * 2) apro il socket
     * 3) invio la richiesta come stringa
     * 4) leggo una riga di risposta JSON
     *
     * Ritorna un CompletableFuture così il caller può gestire la risposta
     * senza bloccare il thread JavaFX.
     */
    public CompletableFuture<JSONObject> send(Command cmd, String userEmail, String... params) {

        return CompletableFuture.supplyAsync(() -> {
            try (Socket socket = new Socket(host, port);
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(socket.getInputStream()));
                 PrintWriter out = new PrintWriter(socket.getOutputStream(), true)) {

                // === Costruzione richiesta JSON ===
                JSONObject req = new JSONObject();

                // Blocco auth: per ora contiene solo l'email dell'utente
                JSONObject auth = new JSONObject();
                auth.put("email", userEmail);
                req.put("auth", auth);

                // Comando da eseguire (stringa)
                req.put("cmd", cmd.toString());

                // Parametri del comando (array JSON)
                JSONArray ja = new JSONArray();
                for (String p : params) {
                    ja.put(p);
                }
                req.put("params", ja);

                // Invio richiesta al server (una riga JSON)
                out.println(req.toString());

                // Lettura risposta: il protocollo prevede una riga JSON di risposta
                String line = in.readLine();
                if (line == null) {
                    throw new IOException("Connessione chiusa dal server");
                }

                return new JSONObject(line);

            } catch (IOException e) {
                // In caso di errore di rete o server offline
                // ritorno comunque un JSON "coerente" col protocollo
                JSONObject err = new JSONObject();
                err.put("status", ServerResponse.SERVER_OFFLINE.name());
                err.put("args", new String[]{e.getMessage()});
                return err;
            }
        }, pool);
    }

    /**
     * Chiusura del servizio.
     * Viene chiamata alla chiusura dell'applicazione
     * per interrompere eventuali richieste pendenti.
     */
    @Override
    public void close() {
        pool.shutdownNow();
    }
}
