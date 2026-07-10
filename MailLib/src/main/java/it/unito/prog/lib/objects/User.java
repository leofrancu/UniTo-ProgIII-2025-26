package it.unito.prog.lib.objects;

import java.io.Serializable;

/**
 * User
 *
 * Oggetto di dominio minimale che rappresenta un utente del sistema.
 * In questo progetto l'autenticazione è semplificata: l'utente è
 * identificato solo tramite l'indirizzo email.
 *
 * La classe è Serializable perché può essere scambiata tra client e server
 * tramite socket.
 */
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    // Email dell'utente: nel progetto funge da identificatore univoco
    private String email;

    /**
     * Costruttore base.
     * Non gestiamo password o altri dati perché non fanno parte
     * degli obiettivi del progetto.
     */
    public User(String email) {
        this.email = email;
    }

    /**
     * Ritorna l'email associata all'utente.
     */
    public String getEmail() {
        return email;
    }
}
