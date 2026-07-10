package it.unito.prog.server.app;

import it.unito.prog.server.controller.ServerController;
import it.unito.prog.server.controller.ServerImpl;
import it.unito.prog.server.model.ServerModel;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

import java.util.Objects;

/**
 * ServerApp
 *
 * Entry point JavaFX del MailServer.
 * Qui faccio il bootstrap dell'app lato server:
 * - creo il model (log + stato osservabile dalla GUI)
 * - creo il core server (ServerImpl)
 * - carico la GUI (FXML)
 * - avvio il server in un thread separato per non bloccare JavaFX
 *
 * Nota: tenere separati GUI e socket evita blocchi e rende più pulita la struttura MVC.
 */
public class ServerApp extends Application {

    // Riferimento al core server, così posso chiuderlo quando termino l'app
    private ServerImpl serverImpl;

    @Override
    public void start(Stage primaryStage) {
        try {
            // Model lato server: è la fonte dati osservata dalla GUI (soprattutto per i log)
            ServerModel model = new ServerModel();

            // Core server: gestisce ServerSocket + richieste client
            serverImpl = new ServerImpl(5555, model);

            // Carico l'FXML del server (Objects.requireNonNull per fallire subito se il path è sbagliato)
            FXMLLoader loader = new FXMLLoader(
                    Objects.requireNonNull(
                            getClass().getResource("/it/unito/prog/server/view/server.fxml"),
                            "FXML non trovato: /it/unito/prog/server/view/server.fxml"
                    )
            );

            // Controller impostato via codice perché deve ricevere model e serverImpl nel costruttore
            loader.setController(new ServerController(model, serverImpl));

            BorderPane root = loader.load();

            // Setup finestra JavaFX
            primaryStage.setScene(new Scene(root, 800, 400));
            primaryStage.setTitle("Mail Server");
            primaryStage.show();

            // Avvio il server in un thread separato:
            // start() entra in un loop accept(), quindi non deve girare sul thread JavaFX
            Thread serverThread = new Thread(() -> {
                try {
                    serverImpl.start();
                } catch (Exception e) {
                    // Se il server fallisce in avvio voglio vedere subito lo stacktrace
                    e.printStackTrace();
                }
            }, "mail-server-thread");
            serverThread.setDaemon(true);
            serverThread.start();

            // Alla chiusura della finestra chiudo anche server socket e thread pool
            primaryStage.setOnCloseRequest(e -> {
                try {
                    if (serverImpl != null) serverImpl.close();
                } catch (Exception ignored) {
                }
            });

        } catch (Exception e) {
            // Se fallisce il bootstrap (FXML, controller, ecc.) meglio crashare con messaggio chiaro
            e.printStackTrace();
            throw new RuntimeException("Exception in Application start method", e);
        }
    }

    @Override
    public void stop() {
        // Chiusura di sicurezza nel caso JavaFX chiuda l'app senza passare dalla finestra
        try {
            if (serverImpl != null) serverImpl.close();
        } catch (Exception ignored) {
        }
    }

    /**
     * Main classico per lanciare l'app JavaFX.
     */
    public static void main(String[] args) {
        launch(args);
    }
}
