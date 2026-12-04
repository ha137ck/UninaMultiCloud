package it.unina.uninamulticloud.boundary;

import it.unina.uninamulticloud.SceneManager;
import it.unina.uninamulticloud.control.AutenticazioneControl;
import it.unina.uninamulticloud.control.PlaylistControl;
import it.unina.uninamulticloud.entity.Audio;
import it.unina.uninamulticloud.entity.Composizione;
import it.unina.uninamulticloud.control.CollaborazioneControl;
import it.unina.uninamulticloud.entity.Modifica;
import it.unina.uninamulticloud.entity.Playlist;
import it.unina.uninamulticloud.entity.PlaylistCondivisa;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.stream.Collectors;

import static it.unina.uninamulticloud.util.FormattatoreData.formattaData;
import static it.unina.uninamulticloud.util.FormattatoreData.formattaDurata;

public class PlaylistDettaglioBoundary {

    @FXML private Label titoloLabel;
    @FXML private Label infoLabel;
    @FXML private Label descrizioneLabel;
    @FXML private TableView<Composizione> tabellaElementi;
    @FXML private TableColumn<Composizione, String> colPosizione;
    @FXML private TableColumn<Composizione, String> colTitolo;
    @FXML private TableColumn<Composizione, String> colTipo;
    @FXML private TableColumn<Composizione, String> colDurata;
    @FXML private Button suButton;
    @FXML private Button giuButton;
    @FXML private Button rimuoviButton;
    @FXML private Button eliminaButton;
    @FXML private Label messaggioLabel;
    @FXML private VBox sezioneCondivisa;
    @FXML private TextField emailInvitoField;
    @FXML private Button invitaButton;
    @FXML private Label collaboratoriLabel;
    @FXML private TableView<Modifica> tabellaCronologia;
    @FXML private TableColumn<Modifica, String> colDataModifica;
    @FXML private TableColumn<Modifica, String> colAutore;
    @FXML private TableColumn<Modifica, String> colAzione;
    @FXML private TableColumn<Modifica, String> colElementoModifica;

    private final PlaylistControl playlistControl = PlaylistControl.getInstance();
    private final CollaborazioneControl collaborazioneControl = CollaborazioneControl.getInstance();
    private Playlist playlist;

    @FXML
    public void initialize() {
        if (AutenticazioneControl.getInstance().getUtenteLoggato() == null) {
            SceneManager.getInstance().switchScene("Login.fxml");
            return;
        }

        colPosizione.setCellValueFactory(r -> new SimpleStringProperty(String.valueOf(r.getValue().getPosizione())));
        colTitolo.setCellValueFactory(r -> new SimpleStringProperty(r.getValue().getElemento().getTitolo()));
        colTipo.setCellValueFactory(r -> new SimpleStringProperty(
                r.getValue().getElemento() instanceof Audio ? "Audio" : "Video"));
        colDurata.setCellValueFactory(r -> new SimpleStringProperty(formattaDurata(r.getValue().getElemento().getDurata())));

        try {
            playlist = playlistControl.getPlaylistSelezionata();
        } catch (IllegalArgumentException | IllegalStateException e) {
            // playlist cancellata o non visibile: torno alla Home
            SceneManager.getInstance().switchScene("Home.fxml");
            return;
        }

        colDataModifica.setCellValueFactory(r -> new SimpleStringProperty(formattaData(r.getValue().getData())));
        colAutore.setCellValueFactory(r -> new SimpleStringProperty(r.getValue().getAutoreModifica().getMatricola()));
        colAzione.setCellValueFactory(r -> new SimpleStringProperty(r.getValue().getAzioneEseguita()));
        colElementoModifica.setCellValueFactory(r -> new SimpleStringProperty(r.getValue().getElementoCoinvolto().getTitolo()));

        // proprietario e collaboratori modificano; elimina e inviti solo il proprietario
        boolean proprietario = playlistControl.isProprietario(playlist);
        boolean modificabile = proprietario || playlistControl.isCollaboratore(playlist);
        mostra(modificabile, suButton, giuButton, rimuoviButton);
        mostra(proprietario, eliminaButton);
        mostra(playlist instanceof PlaylistCondivisa, sezioneCondivisa);
        mostra(proprietario, emailInvitoField, invitaButton);
        System.out.println("Caricata la schermata di dettaglio della playlist " + playlist.getIdPlaylist());
        aggiorna();
    }

    private void aggiorna() {
        try {
            playlist = playlistControl.getPlaylistSelezionata(); // rilegge la durataTotale calcolata dal trigger
            titoloLabel.setText(playlist.getTitolo());
            infoLabel.setText(HomeBoundary.nomeTipo(playlist) + " · di " + playlist.getProprietario().getUsername()
                    + " · durata " + formattaDurata(playlist.getDurataTotale()));
            descrizioneLabel.setText(playlist.getDescrizione() == null ? "" : playlist.getDescrizione());
            tabellaElementi.setItems(FXCollections.observableArrayList(
                    playlistControl.getElementi(playlist.getIdPlaylist())));
            if (playlist instanceof PlaylistCondivisa) {
                collaboratoriLabel.setText("Collaboratori: " + collaborazioneControl.getCollaboratori(playlist.getIdPlaylist())
                        .stream().map(c -> c.getCollaboratore().getMatricola()).collect(Collectors.joining(", ")));
                tabellaCronologia.setItems(FXCollections.observableArrayList(
                        collaborazioneControl.getCronologia(playlist.getIdPlaylist())));
            }
        } catch (SQLException | RuntimeException e) {
            errore(e);
        }
    }

    private void mostra(boolean visibile, Node... nodi) {
        for (Node n : nodi) {
            n.setVisible(visibile);
            n.setManaged(visibile);
        }
    }

    @FXML
    private void onInvita() {
        try {
            collaborazioneControl.invita(playlist.getIdPlaylist(), emailInvitoField.getText());
            System.out.println("Invitato " + emailInvitoField.getText() + " alla playlist " + playlist.getIdPlaylist());
            emailInvitoField.clear();
            messaggioLabel.setText("");
            aggiorna();
        } catch (RuntimeException e) {
            errore(e);
        }
    }

    @FXML
    private void onSu() {
        sposta(true);
    }

    @FXML
    private void onGiu() {
        sposta(false);
    }

    private void sposta(boolean su) {
        Composizione scelta = tabellaElementi.getSelectionModel().getSelectedItem();
        if (scelta == null) { errore("Seleziona un elemento."); return; }
        int nuovaPos = scelta.getPosizione() + (su ? -1 : 1);
        try {
            playlistControl.spostaElemento(playlist.getIdPlaylist(), scelta.getPosizione(), su);
            System.out.println("Sposto l'elemento in posizione " + scelta.getPosizione() + (su ? " verso l'alto" : " verso il basso")
                    + " nella playlist " + playlist.getIdPlaylist());
            aggiorna();
            // mantiene la selezione sull'elemento spostato
            if (nuovaPos >= 1 && nuovaPos <= tabellaElementi.getItems().size()) {
                tabellaElementi.getSelectionModel().select(nuovaPos - 1);
            }
        } catch (RuntimeException e) {
            errore(e);
        }
    }

    @FXML
    private void onRimuovi() {
        Composizione scelta = tabellaElementi.getSelectionModel().getSelectedItem();
        if (scelta == null) { errore("Seleziona un elemento."); return; }
        try {
            playlistControl.rimuoviElemento(playlist.getIdPlaylist(), scelta.getPosizione());
            System.out.println("Rimosso l'elemento in posizione " + scelta.getPosizione()
                    + " dalla playlist " + playlist.getIdPlaylist());
            aggiorna();
        } catch (RuntimeException e) {
            errore(e);
        }
    }

    @FXML
    private void onElimina() {
        Alert conferma = new Alert(Alert.AlertType.CONFIRMATION,
                "Eliminare la playlist \"" + playlist.getTitolo() + "\"?", ButtonType.OK, ButtonType.CANCEL);
        if (conferma.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            playlistControl.eliminaPlaylist(playlist.getIdPlaylist());
            System.out.println("Eliminata la playlist " + playlist.getIdPlaylist());
            SceneManager.getInstance().switchScene("Home.fxml");
        } catch (RuntimeException e) {
            errore(e);
        }
    }

    @FXML
    private void onIndietro() {
        System.out.println("Torno alla home...");
        SceneManager.getInstance().switchScene("Home.fxml");
    }

    private void errore(Exception e) {
        errore(e.getMessage());
    }

    private void errore(String msg) {
        messaggioLabel.setStyle("-fx-text-fill: red;");
        messaggioLabel.setText(msg);
    }
}
