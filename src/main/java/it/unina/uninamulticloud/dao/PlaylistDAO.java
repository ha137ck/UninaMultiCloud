package it.unina.uninamulticloud.dao;

import it.unina.uninamulticloud.entity.Playlist;
import java.util.List;

public interface PlaylistDAO {

    Playlist findById(long idPlaylist);

    List<Playlist> findByProprietario(String matricola);

    /** Playlist visibili a {@code matricolaUtente} (pubbliche, proprie, condivise con lui) il cui titolo contiene il testo. */
    List<Playlist> findVisibiliByTitolo(String titolo, String matricolaUtente);

    /** Come sopra, ma per matricola o username del proprietario. */
    List<Playlist> findVisibiliByAutore(String matricolaOrUsername, String matricolaUtente);

    public List<Playlist> findByTipo(String tipo);

    public void updateTitolo(long idPlaylist, String nuovoTitolo);

    void save(Playlist playlist, String matricolaProprietario);

    void delete(long idPlaylist);
}