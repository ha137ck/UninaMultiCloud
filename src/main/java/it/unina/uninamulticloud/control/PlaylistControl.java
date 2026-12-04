package it.unina.uninamulticloud.control;

import it.unina.uninamulticloud.dao.CollaborazioneDAO;
import it.unina.uninamulticloud.dao.ComposizioneDAO;
import it.unina.uninamulticloud.dao.ElementoMultimedialeDAO;
import it.unina.uninamulticloud.dao.PlaylistDAO;
import it.unina.uninamulticloud.dao.ModificaDAO;
import it.unina.uninamulticloud.dao.postgresql.CollaborazioneDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ComposizioneDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ElementoMultimedialeDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ModificaDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.PlaylistDAOImpl;
import it.unina.uninamulticloud.entity.*;
import it.unina.uninamulticloud.entity.enums.AzioneModifica;
import it.unina.uninamulticloud.entity.enums.CriterioRicerca;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class PlaylistControl {

    private final PlaylistDAO playlistDAO;
    private final ComposizioneDAO composizioneDAO = new ComposizioneDAOImpl();
    private final ElementoMultimedialeDAO elementoDAO = new ElementoMultimedialeDAOImpl();
    private final CollaborazioneDAO collaborazioneDAO = new CollaborazioneDAOImpl();
    private final ModificaDAO modificaDAO = new ModificaDAOImpl();
    private long idPlaylistSelezionata;
    private static PlaylistControl instance;

    private PlaylistControl(){
        this.playlistDAO = new PlaylistDAOImpl();
    }

    public static PlaylistControl getInstance(){
        if(instance == null){
            instance = new PlaylistControl();
        }
        return instance;
    }

    /**
     * Crea e salva una nuova playlist (inizialmente vuota) di proprietà dell'utente loggato.
     * @return la playlist salvata, con l'id assegnato dal database
     * @throws IllegalArgumentException se nome o visibilità non sono validi
     */
    public Playlist creaPlaylist(String titolo, String descrizione, String tipo) throws SQLException {

        if(titolo == null || titolo.isBlank()) throw new IllegalArgumentException("Il nome della playlist è obbligatorio.");
        if(tipo == null) throw new IllegalArgumentException("Seleziona la visibilità");

        Utente proprietario = AutenticazioneControl.getInstance().getUtenteLoggato();
        if(proprietario == null) throw new IllegalStateException("Utente non autenticato.");

        Playlist playlist;

        switch (tipo) {
            case "Pubblica" -> playlist = new PlaylistPubblica(titolo, descrizione);
            case "Privata" -> playlist = new PlaylistPrivata(titolo, descrizione);
            case "Condivisa" -> playlist = new PlaylistCondivisa(titolo, descrizione);
            default -> throw new IllegalArgumentException("Tipo di playlist non valido");
        }

        playlist.setProprietario(proprietario);
        playlistDAO.save(playlist, proprietario.getMatricola());
        return playlist;
    }

    /** Playlist di cui l'utente loggato è proprietario. */
    public List<Playlist> getPlaylistUtenteLoggato() {
        return playlistDAO.findByProprietario(utenteLoggato().getMatricola());
    }

    /** Playlist condivise di altri a cui l'utente loggato collabora. */
    public List<Playlist> getPlaylistCondiviseConMe() {
        List<Playlist> risultato = new ArrayList<>();
        for (Collaborazione c : collaborazioneDAO.findByUtente(utenteLoggato().getMatricola())) {
            Playlist p = playlistDAO.findById(c.getPlaylistCondivisa().getIdPlaylist());
            if (p != null) risultato.add(p);
        }
        return risultato;
    }

    /** Cerca tra le playlist visibili all'utente loggato per titolo o autore. */
    public List<Playlist> cerca(CriterioRicerca criterio, String valore) {
        if (valore == null || valore.isBlank()) throw new IllegalArgumentException("Inserisci un valore da cercare.");
        if (criterio == null) throw new IllegalArgumentException("Seleziona un criterio di ricerca.");
        String matricola = utenteLoggato().getMatricola();
        return switch (criterio) {
            case TITOLO -> playlistDAO.findVisibiliByTitolo(valore, matricola);
            case AUTORE -> playlistDAO.findVisibiliByAutore(valore, matricola);
        };
    }

    /** Id della playlist da mostrare in PlaylistDettaglio.fxml (SceneManager non passa parametri). */
    public void selezionaPlaylist(long idPlaylist) {
        this.idPlaylistSelezionata = idPlaylist;
    }

    /**
     * Restituisce la playlist selezionata, solo se l'utente loggato può vederla
     * (privata: proprietario; pubblica: tutti; condivisa: proprietario e collaboratori).
     */
    public Playlist getPlaylistSelezionata() {
        return getPlaylistVisibile(idPlaylistSelezionata);
    }

    public boolean isProprietario(Playlist playlist) {
        return playlist.getProprietario().getMatricola().equals(utenteLoggato().getMatricola());
    }

    /** Elementi della playlist in ordine di posizione, con i dati completi dell'elemento. */
    public List<Composizione> getElementi(long idPlaylist) throws SQLException {
        getPlaylistVisibile(idPlaylist);
        List<Composizione> risultato = new ArrayList<>();
        for (Composizione c : composizioneDAO.findByPlaylist(idPlaylist)) {
            ElementoMultimediale completo = elementoDAO.findById(c.getElemento().getIdElementoMultimediale());
            risultato.add(new Composizione(c.getPosizione(), completo, c.getPlaylist()));
        }
        return risultato;
    }

    public void aggiungiElemento(long idPlaylist, long idElemento) {
        Playlist playlist = getPlaylistModificabile(idPlaylist);
        composizioneDAO.save(idPlaylist, idElemento);
        registraModifica(playlist, AzioneModifica.INSERIMENTO, idElemento);
    }

    public void rimuoviElemento(long idPlaylist, int posizione) {
        Playlist playlist = getPlaylistModificabile(idPlaylist);
        long idElemento = idElementoInPosizione(idPlaylist, posizione);
        composizioneDAO.delete(idPlaylist, posizione);
        registraModifica(playlist, AzioneModifica.ELIMINAZIONE, idElemento);
    }

    /** Sposta l'elemento di una posizione verso l'alto (verso 1) o verso il basso. */
    public void spostaElemento(long idPlaylist, int posizione, boolean su) {
        Playlist playlist = getPlaylistModificabile(idPlaylist);
        int altra = su ? posizione - 1 : posizione + 1;
        if (altra < 1 || altra > composizioneDAO.findByPlaylist(idPlaylist).size()) return; // già ai bordi
        long idElemento = idElementoInPosizione(idPlaylist, posizione);
        composizioneDAO.swapPosizioni(idPlaylist, posizione, altra);
        registraModifica(playlist, AzioneModifica.SPOSTAMENTO, idElemento);
    }

    public void eliminaPlaylist(long idPlaylist) {
        if (!isProprietario(getPlaylistVisibile(idPlaylist)))
            throw new IllegalStateException("Solo il proprietario può eliminare la playlist.");
        playlistDAO.delete(idPlaylist);
    }

    /** Modificabile dal proprietario e, per le condivise, dai collaboratori. */
    private Playlist getPlaylistModificabile(long idPlaylist) {
        Playlist playlist = getPlaylistVisibile(idPlaylist);
        if (!isProprietario(playlist) && !isCollaboratore(playlist))
            throw new IllegalStateException("Non hai i permessi per modificare questa playlist.");
        return playlist;
    }

    private long idElementoInPosizione(long idPlaylist, int posizione) {
        return composizioneDAO.findByPlaylist(idPlaylist).stream()
                .filter(c -> c.getPosizione() == posizione).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Posizione non valida."))
                .getElemento().getIdElementoMultimediale();
    }

    /** Il trigger ammette righe in Modifica solo per i collaboratori: le azioni del proprietario non si registrano. */
    private void registraModifica(Playlist playlist, AzioneModifica azione, long idElemento) {
        if (isProprietario(playlist)) return;
        try {
            modificaDAO.save(new Modifica(LocalDateTime.now(), azione.name(), utenteLoggato(),
                    elementoDAO.findById(idElemento), (PlaylistCondivisa) playlist));
        } catch (SQLException e) {
            throw new IllegalStateException("Impossibile registrare la modifica nella cronologia.", e);
        }
    }

    /** Playlist visibile all'utente loggato (stessa regola di visibilità del dettaglio). */
    public Playlist getPlaylistVisibile(long idPlaylist) {
        Playlist playlist = playlistDAO.findById(idPlaylist);
        if (playlist == null) throw new IllegalArgumentException("La playlist non esiste più.");
        if (!puoVisualizzare(playlist)) throw new IllegalStateException("Non hai i permessi per vedere questa playlist.");
        return playlist;
    }

    private boolean puoVisualizzare(Playlist playlist) {
        if (playlist instanceof PlaylistPubblica || isProprietario(playlist)) return true;
        if (playlist instanceof PlaylistPrivata) return false;
        return isCollaboratore(playlist);
    }

    public boolean isCollaboratore(Playlist playlist) {
        String matricola = utenteLoggato().getMatricola();
        return collaborazioneDAO.findByPlaylist(playlist.getIdPlaylist()).stream()
                .anyMatch(c -> c.getCollaboratore().getMatricola().equals(matricola));
    }

    private Utente utenteLoggato() {
        Utente utente = AutenticazioneControl.getInstance().getUtenteLoggato();
        if (utente == null) throw new IllegalStateException("Utente non autenticato.");
        return utente;
    }
}
