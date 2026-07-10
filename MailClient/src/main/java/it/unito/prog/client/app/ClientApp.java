package it.unito.prog.client.app;

import it.unito.prog.client.model.ClientModel;
import it.unito.prog.client.service.ClientMail;
import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.stage.Stage;

/**
 * ClientApp
 *
 * Classe di avvio dell'applicazione JavaFX lato client.
 * Qui vengono inizializzati il model e il servizio di comunicazione
 * e viene caricata la prima schermata (login).
 */
public class ClientApp extends Application {

    // Riferimenti statici usati come "singleton semplice"
    // per condividere model, servizio e stage tra i controller
    private static ClientModel model;
    private static ClientMail clientMail;
    private static Stage primaryStage;

    // Accesso al model condiviso
    public static ClientModel model() {
        return model;
    }

    // Accesso al servizio di comunicazione col server
    public static ClientMail mail() {
        return clientMail;
    }

    // Accesso allo stage principale (usato per cambiare scene)
    public static Stage stage() {
        return primaryStage;
    }

    @Override
    public void start(Stage stage) throws Exception {
        // Inizializzazione del model lato client
        // (utente loggato, inbox, stato applicazione, ecc.)
        model = new ClientModel();

        // Inizializzazione del servizio che gestisce la comunicazione col server
        clientMail = new ClientMail("127.0.0.1", 5555);

        primaryStage = stage;
        primaryStage.setTitle("Mail Client");

        // Carichiamo la prima view: schermata di login
        FXMLLoader loader = new FXMLLoader(
                ClientApp.class.getResource("/it/unito/prog/client/view/login.fxml")
        );
        Scene scene = new Scene(loader.load());
        primaryStage.setScene(scene);
        primaryStage.show();

        // Alla chiusura dell'app rilasciamo le risorse di rete
        primaryStage.setOnCloseRequest(e -> {
            try {
                clientMail.close();
            } catch (Exception ignored) {
                // Ignoriamo eventuali errori in fase di chiusura
            }
        });
    }

    /**
     * Metodo main richiesto da JavaFX per avviare l'applicazione.
     */
    public static void main(String[] args) {
        launch(args);
    }
}
