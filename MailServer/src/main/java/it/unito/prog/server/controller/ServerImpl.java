package it.unito.prog.server.controller;

import it.unito.prog.lib.enums.Command;
import it.unito.prog.lib.enums.ServerResponse;
import it.unito.prog.lib.objects.Email;
import it.unito.prog.lib.utils.EmailJsonCodec;
import it.unito.prog.lib.utils.MailUtil;
import it.unito.prog.server.model.MailStore;
import it.unito.prog.server.model.ServerModel;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;

/**
 * ServerImpl
 *
 * Implementazione del core server (senza GUI).
 *
 * Protocollo usato:
 * - line-based JSON: il client invia 1 riga JSON e il server risponde con 1 riga JSON.
 * - formato richiesta: {cmd, auth:{email}, params:[...]}
 *
 * Concorrenza:
 * - uso un thread pool per accettare e gestire più client in parallelo
 * - l'accesso ai file della inbox è protetto dal MailStore (lock/sync lato storage)
 *
 * Scelta progettuale: "connessione breve"
 * accept -> leggo una richiesta -> rispondo -> chiudo
 * (più semplice da debuggare e non devo gestire sessioni persistenti).
 */
public class ServerImpl implements AutoCloseable {

    // Porta TCP su cui il server ascolta
    private final int port;

    // Model usato per loggare su GUI (ServerModel)
    private final ServerModel model;

    // Pool di thread: gestisce connessioni e richieste in parallelo
    private final ExecutorService threadPool = Executors.newFixedThreadPool(20);

    // started evita doppi start(); running controlla il loop accept()
    private final AtomicBoolean started = new AtomicBoolean(false);
    private volatile boolean running = false;
    private ServerSocket serverSocket;

    // Storage delle email (persistenza su filesystem)
    private final MailStore mailStore;

    // Utenti autorizzati: per il progetto è una whitelist semplice
    private final Set<String> users = ConcurrentHashMap.newKeySet();

    /**
     * Costruttore "standard" usato dall'app: persistenza nella cartella "data".
     * Mantengo questa firma per compatibilità con le versioni precedenti del progetto.
     */
    public ServerImpl(int port, ServerModel model) {
        this(port, Paths.get("data"), model);
    }

    /**
     * Costruttore esteso: permette di scegliere la directory di persistenza.
     * Utile per test (es. usare una cartella diversa senza sporcare "data").
     */
    public ServerImpl(int port, Path storeRootDir, ServerModel model) {
        this.port = port;
        this.model = model;
        this.mailStore = new MailStore(storeRootDir);

        // Utenti di test (nel progetto non c'è registrazione)
        users.add("alice@uni.mail");
        users.add("bob@uni.mail");
        users.add("carol@uni.mail");

        // Preparo le cartelle inbox degli utenti così il server è pronto subito
        for (String u : users) {
            mailStore.ensureUserExists(u);
        }
    }

    /**
     * Log "centrale" del server: scrivo sia su GUI (model) sia su console.
     * synchronized perché più thread possono loggare insieme.
     */
    private synchronized void log(String msg) {
        model.addLog(msg);
        System.out.println(msg);
    }

    // ===================== Log connessioni =====================

    // Ritorna stringa "ip:porta" per stampare nei log
    private static String endpoint(Socket s) {
        if (s == null) return "unknown";
        try {
            return s.getInetAddress().getHostAddress() + ":" + s.getPort();
        } catch (Exception e) {
            return "unknown";
        }
    }

    private void logConnOpen(Socket s) {
        log("CONNECTION_OPEN | remote=" + endpoint(s));
    }

    private void logConnClose(Socket s, long startedAtNanos) {
        long elapsedMs = (System.nanoTime() - startedAtNanos) / 1_000_000;
        log("CONNECTION_CLOSE | remote=" + endpoint(s) + " | durationMs=" + elapsedMs);
    }

    /**
     * Avvia il server.
     * Creo il ServerSocket e avvio il loop di accept() in un task del thread pool.
     * Ogni socket accettata viene delegata a handleClient().
     */
    public void start() {
        if (!started.compareAndSet(false, true)) return;

        running = true;

        threadPool.submit(() -> {
            try (ServerSocket ss = new ServerSocket(port)) {
                serverSocket = ss;
                log("Server in ascolto sulla porta " + port);

                while (running) {
                    try {
                        Socket clientSocket = ss.accept();
                        logConnOpen(clientSocket);

                        // Ogni connessione è gestita in un task separato
                        threadPool.submit(() -> handleClient(clientSocket));
                    } catch (IOException e) {
                        // Se sto chiudendo il server, accept() può lanciare eccezione ed è "normale"
                        if (running) log("Errore in accept(): " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                log("Errore critico del server: " + e.getMessage());
            } finally {
                running = false;
            }
        });
    }

    /**
     * Gestione di una connessione client (connessione breve).
     * Leggo la richiesta (una riga), processo, invio la risposta e poi chiudo.
     */
    public void handleClient(Socket clientSocket) {
        long t0 = System.nanoTime();

        try (clientSocket;
             BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
             PrintWriter out = new PrintWriter(clientSocket.getOutputStream(), true)) {

            // Protocollo: 1 richiesta = 1 riga JSON
            String line = in.readLine();
            if (line == null) return;

            JSONObject req = new JSONObject(line);
            processRequest(req, out, clientSocket.getRemoteSocketAddress().toString());

        } catch (IOException e) {
            log("Errore di I/O con il client: " + e.getMessage());
        } catch (Exception e) {
            // Catch generico per non far "morire" il thread su errori di parsing
            log("Errore in handleClient(): " + e.getMessage());
        } finally {
            // Log sempre la durata, utile per capire se qualche richiesta è lenta
            logConnClose(clientSocket, t0);
        }
    }

    /**
     * Parsing richiesta + validazioni + dispatch sull'handler giusto.
     *
     * Formato richiesta:
     * { "cmd": "...", "auth": { "email": "..." }, "params": [ ... ] }
     */
    private void processRequest(JSONObject req, PrintWriter out, String remoteAddress) {
        JSONObject auth = req.optJSONObject("auth");
        String email = auth != null ? auth.optString("email", "") : "";

        String cmdString = req.optString("cmd", "");
        Command cmd = Command.fromString(cmdString);

        log("Richiesta da " + remoteAddress + " | cmd=" + cmdString + " | user=" + email);

        // Controlli base per evitare richieste "malformate"
        if (cmd == null) {
            sendResponse(out, ServerResponse.UNKNOWN);
            return;
        }
        if (email.isEmpty()) {
            sendResponse(out, ServerResponse.MISSING_PARAMS);
            return;
        }
        if (!MailUtil.validate(email)) {
            sendResponse(out, ServerResponse.WRONG_ADDRESS_FORMAT);
            return;
        }
        if (!users.contains(email)) {
            // Nel progetto l'utente esiste solo se è nella whitelist
            sendResponse(out, ServerResponse.USER_NOT_FOUND, email);
            return;
        }

        JSONArray params = req.optJSONArray("params");

        // LOGIN è un caso speciale (non richiede params)
        if (cmd != Command.LOGIN && cmd.params > 0) {
            if (params == null || params.length() < cmd.params) {
                sendResponse(out, ServerResponse.MISSING_PARAMS);
                return;
            }
        }

        // Smisto verso il metodo specifico (più leggibile che fare tutto qui)
        switch (cmd) {
            case PING -> handlePing(email, out);
            case LOGIN -> handleLogin(email, out);
            case LIST_EMAILS -> handleListEmails(email, out);
            case LIST_NEW_EMAILS -> handleListNewEmails(email, params, out);
            case CHECK_EMAILS -> handleCheckEmails(email, out);
            case READ_EMAIL -> handleReadEmail(email, params, out);
            case DELETE_EMAIL -> handleDeleteEmail(email, params, out);
            case SEND_EMAIL -> handleSendEmail(email, params, out);
            default -> sendResponse(out, ServerResponse.UNKNOWN);
        }
    }

    // ===================== Handlers =====================

    // PING: controllo rapido "server vivo"
    private void handlePing(String email, PrintWriter out) {
        sendResponse(out, ServerResponse.OK);
        log("PING | user=" + email + " | status=OK");
    }

    // LOGIN: nel nostro caso basta essere nella whitelist utenti
    private void handleLogin(String email, PrintWriter out) {
        sendResponse(out, ServerResponse.OK);
        log("LOGIN | user=" + email + " | status=OK");
    }

    /**
     * LIST_EMAILS:
     * ritorna tutte le email della inbox.
     * args[0] è una stringa contenente un JSONArray (JSON puro, testuale).
     */
    private void handleListEmails(String email, PrintWriter out) {
        List<Email> emails = mailStore.getEmailDataForUser(email);
        String payload = EmailJsonCodec.toJsonArray(emails).toString();
        sendResponse(out, ServerResponse.OK, payload);
        log("LIST_EMAILS | user=" + email + " | count=" + emails.size());
    }

    /**
     * LIST_NEW_EMAILS:
     * sync incrementale basato su timestamp "since".
     */
    private void handleListNewEmails(String email, JSONArray params, PrintWriter out) {
        long since = 0L;
        try { since = params.getLong(0); } catch (Exception ignored) {}

        List<Email> emails = mailStore.getNewEmailsForUser(email, since);
        String payload = EmailJsonCodec.toJsonArray(emails).toString();
        sendResponse(out, ServerResponse.OK, payload);
        log("LIST_NEW_EMAILS | user=" + email + " | since=" + since + " | count=" + emails.size());
    }

    /**
     * CHECK_EMAILS:
     * ritorna quante email non lette ci sono (utile per badge/contatore).
     */
    private void handleCheckEmails(String email, PrintWriter out) {
        int unread = mailStore.countUnread(email);
        sendResponse(out, ServerResponse.OK, String.valueOf(unread));
        log("CHECK_EMAILS | user=" + email + " | unread=" + unread);
    }

    /**
     * READ_EMAIL:
     * marca una mail come letta e ritorna la mail aggiornata (come JSON).
     */
    private void handleReadEmail(String email, JSONArray params, PrintWriter out) {
        String uuid = params.getString(0);
        Email e = mailStore.setReadMail(email, uuid);

        if (e == null) {
            sendResponse(out, ServerResponse.RESOURCE_NOT_FOUND);
            log("READ_EMAIL | user=" + email + " | uuid=" + uuid + " | status=NOT_FOUND");
        } else {
            String payload = EmailJsonCodec.toJson(e).toString();
            sendResponse(out, ServerResponse.OK, payload);
            log("READ_EMAIL | user=" + email + " | uuid=" + uuid + " | status=OK");
        }
    }

    /**
     * DELETE_EMAIL:
     * cancella la mail dalla inbox dell'utente (fisicamente il file).
     */
    private void handleDeleteEmail(String email, JSONArray params, PrintWriter out) {
        String uuid = params.getString(0);
        boolean ok = mailStore.deleteEmail(email, uuid);

        if (ok) {
            sendResponse(out, ServerResponse.OK);
            log("DELETE_EMAIL | user=" + email + " | uuid=" + uuid + " | status=OK");
        } else {
            sendResponse(out, ServerResponse.RESOURCE_NOT_FOUND);
            log("DELETE_EMAIL | user=" + email + " | uuid=" + uuid + " | status=NOT_FOUND");
        }
    }

    /**
     * SEND_EMAIL:
     * params[0] contiene la Email serializzata come JSON string.
     * Qui faccio:
     * - parsing JSON -> Email
     * - controllo sender coerente (auth.email = sender)
     * - validazione destinatari (formato + esistenza sul server)
     * - scrittura su MailStore
     */
    private void handleSendEmail(String email, JSONArray params, PrintWriter out) {
        String emailJsonString = params.getString(0);
        Email mail;

        // Parsing payload
        try {
            JSONObject obj = new JSONObject(emailJsonString);
            mail = EmailJsonCodec.fromJson(obj);
        } catch (Exception e) {
            sendResponse(out, ServerResponse.UNKNOWN, "Bad payload");
            log("SEND_EMAIL | user=" + email + " | status=BAD_PAYLOAD");
            return;
        }

        // Controlli difensivi (evito null che farebbero crashare la request)
        if (mail == null || mail.getSender() == null || mail.getRecipients() == null) {
            sendResponse(out, ServerResponse.UNKNOWN, "Bad payload");
            log("SEND_EMAIL | user=" + email + " | status=BAD_PAYLOAD");
            return;
        }

        // Anti-spoof: non permetto di inviare "spacciandosi" per un altro utente
        if (!email.equals(mail.getSender())) {
            sendResponse(out, ServerResponse.UNKNOWN, "Sender mismatch");
            log("SEND_EMAIL | from=" + email + " | status=SENDER_MISMATCH");
            return;
        }

        // Verifica destinatari: devono essere validi e presenti nella whitelist utenti
        List<String> recipients = mail.getRecipients();
        List<String> invalid = recipients.stream()
                .filter(r -> !MailUtil.validate(r) || !users.contains(r))
                .collect(Collectors.toList());

        if (!invalid.isEmpty()) {
            sendResponse(out, ServerResponse.USER_NOT_FOUND, String.join(";", invalid));
            log("SEND_EMAIL | from=" + email + " | invalid=" + invalid);
            return;
        }

        // Salvataggio effettivo: MailStore si occupa della persistenza su file
        mailStore.inviaMail(mail);

        sendResponse(out, ServerResponse.OK);
        log("SEND_EMAIL | from=" + email + " | to=" + String.join(",", recipients) + " | status=OK");
    }

    // ===================== Utility protocollo =====================

    /**
     * Risposta standard server -> client.
     * Scelta: uso sempre {status, args} così lato client faccio parsing uniforme.
     */
    private void sendResponse(PrintWriter out, ServerResponse status, String... args) {
        JSONObject res = new JSONObject();
        res.put("status", status.toString());
        res.put("args", args);
        out.println(res.toString());
    }

    /**
     * Chiusura server:
     * - fermo loop accept
     * - chiudo serverSocket (così accept() si sblocca)
     * - stoppo il thread pool
     */
    @Override
    public void close() {
        running = false;

        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            log("Errore durante la chiusura del server: " + e.getMessage());
        }

        threadPool.shutdownNow();
        log("Server arrestato.");
    }
}
