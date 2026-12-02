package it.unina.uninamulticloud.control;

import it.unina.uninamulticloud.dao.ElementoMultimedialeDAO;
import it.unina.uninamulticloud.dao.PlaylistDAO;
import it.unina.uninamulticloud.dao.postgresql.ElementoMultimedialeDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.PlaylistDAOImpl;
import it.unina.uninamulticloud.entity.Utente;

import java.sql.SQLException;

public class ReportControl {

    private final PlaylistDAO playlistDAO;
    private final ElementoMultimedialeDAO elementoMultimedialeDAO;

    public ReportControl() {
        this.playlistDAO = new PlaylistDAOImpl();
        this.elementoMultimedialeDAO = new ElementoMultimedialeDAOImpl();
    }

    public Utente getProfiloUtente() {
        return AutenticazioneControl.getInstance().getUtenteLoggato();
    }

    public void logout() {
        AutenticazioneControl.getInstance().logout();
    }

    public int getNumeroPlaylistUtente() {
        Utente utente = AutenticazioneControl.getInstance().getUtenteLoggato();
        if (utente == null) {
            return 0;
        }
        return playlistDAO.findByProprietario(utente.getMatricola()).size();
    }

    public int getNumeroPubblicazioniUtente() {
        Utente utente = AutenticazioneControl.getInstance().getUtenteLoggato();
        if (utente == null) {
            return 0;
        }
        try {
            return elementoMultimedialeDAO.findByAutoreEsatto(utente.getMatricola()).size();
        } catch (SQLException e) {
            throw new RuntimeException("Errore nel conteggio delle pubblicazioni", e);
        }
    }

}