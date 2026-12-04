package it.unina.uninamulticloud.control;

import it.unina.uninamulticloud.dao.CollaborazioneDAO;
import it.unina.uninamulticloud.dao.ElementoMultimedialeDAO;
import it.unina.uninamulticloud.dao.ModificaDAO;
import it.unina.uninamulticloud.dao.UtenteDAO;
import it.unina.uninamulticloud.dao.postgresql.CollaborazioneDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ElementoMultimedialeDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ModificaDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.UtenteDAOImpl;
import it.unina.uninamulticloud.entity.Collaborazione;
import it.unina.uninamulticloud.entity.Modifica;
import it.unina.uninamulticloud.entity.Playlist;
import it.unina.uninamulticloud.entity.PlaylistCondivisa;
import it.unina.uninamulticloud.entity.Utente;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;

public class CollaborazioneControl {

    private final CollaborazioneDAO collaborazioneDAO = new CollaborazioneDAOImpl();
    private final ModificaDAO modificaDAO = new ModificaDAOImpl();
    private final UtenteDAO utenteDAO = new UtenteDAOImpl();
    private final ElementoMultimedialeDAO elementoDAO = new ElementoMultimedialeDAOImpl();
    private static CollaborazioneControl instance;

    private CollaborazioneControl() {}

    public static CollaborazioneControl getInstance() {
        if (instance == null) {
            instance = new CollaborazioneControl();
        }
        return instance;
    }

    /**
     * Invita un utente (cercato per email) a collaborare a una playlist condivisa.
     * Solo il proprietario può invitare; gli altri vincoli (tipo condivisa, proprietario non collaboratore,
     * date) sono controllati dai trigger del DB.
     * @throws IllegalArgumentException se l'email non è valida o l'utente è già collaboratore
     * @throws IllegalStateException se non si è proprietari o il DB rifiuta l'invito
     */
    public void invita(long idPlaylist, String email) {
        PlaylistControl playlistControl = PlaylistControl.getInstance();
        Playlist playlist = playlistControl.getPlaylistVisibile(idPlaylist);
        if (!playlistControl.isProprietario(playlist))
            throw new IllegalStateException("Solo il proprietario può invitare collaboratori.");
        if (!(playlist instanceof PlaylistCondivisa))
            throw new IllegalStateException("Si può invitare solo su una playlist condivisa.");
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Inserisci l'email dell'utente da invitare.");

        Utente invitato = utenteDAO.findByEmail(email.trim());
        if (invitato == null) throw new IllegalArgumentException("Nessun utente registrato con questa email.");
        if (collaborazioneDAO.findByPlaylist(idPlaylist).stream()
                .anyMatch(c -> c.getCollaboratore().getMatricola().equals(invitato.getMatricola())))
            throw new IllegalArgumentException("L'utente è già collaboratore di questa playlist.");

        try {
            collaborazioneDAO.save(new Collaborazione(LocalDateTime.now(), invitato, (PlaylistCondivisa) playlist));
        } catch (RuntimeException e) {
            throw erroreTrigger(e);
        }
    }

    public List<Collaborazione> getCollaboratori(long idPlaylist) {
        PlaylistControl.getInstance().getPlaylistVisibile(idPlaylist);
        return collaborazioneDAO.findByPlaylist(idPlaylist);
    }

    /** Cronologia delle modifiche dei collaboratori, dalla più recente, con i titoli degli elementi risolti. */
    public List<Modifica> getCronologia(long idPlaylist) throws SQLException {
        PlaylistControl.getInstance().getPlaylistVisibile(idPlaylist);
        List<Modifica> cronologia = modificaDAO.findByPlaylist(idPlaylist);
        for (Modifica m : cronologia) {
            m.setElementoCoinvolto(elementoDAO.findById(m.getElementoCoinvolto().getIdElementoMultimediale()));
        }
        return cronologia;
    }

    /** Estrae da un errore JDBC il solo messaggio del trigger, leggibile dall'utente. */
    private IllegalStateException erroreTrigger(RuntimeException e) {
        Throwable causa = e.getCause() != null ? e.getCause() : e;
        String msg = causa.getMessage() == null ? "operazione rifiutata dal database" : causa.getMessage().lines().findFirst().orElse("");
        return new IllegalStateException(msg.replaceFirst("^ERROR:\\s*", ""), e);
    }
}
