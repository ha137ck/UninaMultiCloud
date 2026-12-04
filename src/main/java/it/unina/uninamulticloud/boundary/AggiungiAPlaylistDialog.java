package it.unina.uninamulticloud.boundary;

import it.unina.uninamulticloud.control.PlaylistControl;
import it.unina.uninamulticloud.entity.ElementoMultimediale;
import it.unina.uninamulticloud.entity.Playlist;
import javafx.scene.control.ChoiceDialog;

import java.util.ArrayList;
import java.util.List;

/** Dialog modale per scegliere una delle proprie playlist e aggiungervi un elemento. */
final class AggiungiAPlaylistDialog {

    private AggiungiAPlaylistDialog() {}

    /** @return il messaggio da mostrare all'utente, o null se ha annullato */
    static String mostra(ElementoMultimediale elemento) {
        if (elemento == null) return "Seleziona un elemento.";
        PlaylistControl control = PlaylistControl.getInstance();
        try {
            List<Playlist> playlist = new ArrayList<>(control.getPlaylistUtenteLoggato());
            playlist.addAll(control.getPlaylistCondiviseConMe()); // i collaboratori possono aggiungere
            if (playlist.isEmpty()) return "Non hai ancora nessuna playlist: creane una dalla Home.";

            // i titoli possono ripetersi: mostro "titolo (id)" e risalgo alla playlist dall'indice
            List<String> voci = playlist.stream().map(p -> p.getTitolo() + " (#" + p.getIdPlaylist() + ")").toList();
            ChoiceDialog<String> dialog = new ChoiceDialog<>(voci.get(0), voci);
            dialog.setTitle("Aggiungi a playlist");
            dialog.setHeaderText("Aggiungi \"" + elemento.getTitolo() + "\" a:");
            dialog.setContentText("Playlist:");

            return dialog.showAndWait().map(scelta -> {
                Playlist p = playlist.get(voci.indexOf(scelta));
                control.aggiungiElemento(p.getIdPlaylist(), elemento.getIdElementoMultimediale());
                System.out.println("Aggiunto l'elemento " + elemento.getIdElementoMultimediale()
                        + " alla playlist " + p.getIdPlaylist());
                return "Aggiunto a \"" + p.getTitolo() + "\".";
            }).orElse(null);
        } catch (RuntimeException e) {
            return e.getMessage();
        }
    }
}
