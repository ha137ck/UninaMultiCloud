package it.unina.uninamulticloud.control;

import it.unina.uninamulticloud.dao.CollaborazioneDAO;
import it.unina.uninamulticloud.dao.ComposizioneDAO;
import it.unina.uninamulticloud.dao.ElementoMultimedialeDAO;
import it.unina.uninamulticloud.dao.PlaylistDAO;
import it.unina.uninamulticloud.dao.postgresql.CollaborazioneDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ComposizioneDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.ElementoMultimedialeDAOImpl;
import it.unina.uninamulticloud.dao.postgresql.PlaylistDAOImpl;
import it.unina.uninamulticloud.entity.*;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PlaylistControl {

    private final PlaylistDAO playlistDAO;
    private final ComposizioneDAO composizioneDAO = new ComposizioneDAOImpl();
    private final ElementoMultimedialeDAO elementoDAO = new ElementoMultimedialeDAOImpl();
    private final CollaborazioneDAO collaborazioneDAO = new CollaborazioneDAOImpl();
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
        getPlaylistModificabile(idPlaylist);
        composizioneDAO.save(idPlaylist, idElemento);
    }

    public void rimuoviElemento(long idPlaylist, int posizione) {
        getPlaylistModificabile(idPlaylist);
        composizioneDAO.delete(idPlaylist, posizione);
    }

    /** Sposta l'elemento di una posizione verso l'alto (verso 1) o verso il basso. */
    public void spostaElemento(long idPlaylist, int posizione, boolean su) {
        getPlaylistModificabile(idPlaylist);
        int altra = su ? posizione - 1 : posizione + 1;
        if (altra < 1 || altra > composizioneDAO.findByPlaylist(idPlaylist).size()) return; // già ai bordi
        composizioneDAO.swapPosizioni(idPlaylist, posizione, altra);
    }

    public void eliminaPlaylist(long idPlaylist) {
        getPlaylistModificabile(idPlaylist);
        playlistDAO.delete(idPlaylist);
    }

    // shortcut: solo il proprietario modifica; i collaboratori delle condivise (con log in Modifica) arrivano al Passo 4
    private Playlist getPlaylistModificabile(long idPlaylist) {
        Playlist playlist = getPlaylistVisibile(idPlaylist);
        if (!isProprietario(playlist)) throw new IllegalStateException("Solo il proprietario può modificare la playlist.");
        return playlist;
    }

    private Playlist getPlaylistVisibile(long idPlaylist) {
        Playlist playlist = playlistDAO.findById(idPlaylist);
        if (playlist == null) throw new IllegalArgumentException("La playlist non esiste più.");
        if (!puoVisualizzare(playlist)) throw new IllegalStateException("Non hai i permessi per vedere questa playlist.");
        return playlist;
    }

    private boolean puoVisualizzare(Playlist playlist) {
        if (playlist instanceof PlaylistPubblica || isProprietario(playlist)) return true;
        if (playlist instanceof PlaylistPrivata) return false;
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
