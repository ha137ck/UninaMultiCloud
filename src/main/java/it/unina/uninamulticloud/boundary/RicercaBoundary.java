package it.unina.uninamulticloud.boundary;

import it.unina.uninamulticloud.SceneManager;
import it.unina.uninamulticloud.control.ElementoMultimedialeControl;
import it.unina.uninamulticloud.control.PlaylistControl;
import it.unina.uninamulticloud.entity.ElementoMultimediale;
import it.unina.uninamulticloud.entity.Playlist;
import it.unina.uninamulticloud.entity.Utente;
import it.unina.uninamulticloud.entity.enums.CriterioRicerca;
import it.unina.uninamulticloud.entity.enums.OggettoRicerca;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.input.MouseEvent;
import static it.unina.uninamulticloud.util.FormattatoreData.formattaDurata;
import java.sql.SQLException;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;

public class RicercaBoundary {

    // le righe sono ElementoMultimediale o Playlist, a seconda di "Cerca in"
    @FXML private TableView<Object> risultatiTableView;
    @FXML private TableColumn<Object, String> titoloTableColumn;
    @FXML private TableColumn<Object, String> autoreTableColumn;
    @FXML private TableColumn<Object, String> durataTableColumn;

    @FXML private TextField barraRicercaTextField;
    @FXML private Button cercaButton;
    @FXML private ComboBox<OggettoRicerca> oggettoComboBox;
    @FXML private ComboBox<CriterioRicerca> criterioComboBox;

    @FXML private Label messaggioLabel;

    ObservableList<Object> elementiObservableList;

    private final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @FXML
    private void initialize() {
        // inizializzo i campi dei ComboBox con gli enum (ALBUM escluso: non ha ancora una tabella nel DB)
        oggettoComboBox.getItems().setAll(OggettoRicerca.ELEMENTO_MULTIMEDIALE, OggettoRicerca.PLAYLIST);
        oggettoComboBox.setValue(OggettoRicerca.ELEMENTO_MULTIMEDIALE);

        criterioComboBox.getItems().setAll(CriterioRicerca.values());
        criterioComboBox.setValue(CriterioRicerca.TITOLO);
        //Listener per aggiornare il tipo di oggetto della ricerca
        oggettoComboBox.valueProperty().addListener(
                (osservato, vecchio, nuovo)
                                                                                    -> mostraTabella(nuovo));

        // Collega ogni colonna alla proprietà corrispondente dell'oggetto ElementoMultimediale
        titoloTableColumn.setCellValueFactory(riga -> new SimpleStringProperty(
                riga.getValue() instanceof Playlist p ? p.getTitolo() : ((ElementoMultimediale) riga.getValue()).getTitolo()));
        autoreTableColumn.setCellValueFactory(riga -> {
            Utente autore = riga.getValue() instanceof Playlist p ? p.getProprietario()
                    : ((ElementoMultimediale) riga.getValue()).getAutore();
            return new SimpleStringProperty((autore == null) ? "Sconosciuto" : autore.getUsername());
        });
        durataTableColumn.setCellValueFactory(riga -> new SimpleStringProperty(formattaDurata(
                riga.getValue() instanceof Playlist p ? p.getDurataTotale() : ((ElementoMultimediale) riga.getValue()).getDurata())));

        // doppio clic su una playlist: apre il dettaglio
        risultatiTableView.setOnMouseClicked(e -> {
            Object scelta = risultatiTableView.getSelectionModel().getSelectedItem();
            if (e.getClickCount() == 2 && scelta instanceof Playlist p) {
                PlaylistControl.getInstance().selezionaPlaylist(p.getIdPlaylist());
                SceneManager.getInstance().switchScene("PlaylistDettaglio.fxml");
            }
        });
    }

    // cambiando l'oggetto cercato, i risultati precedenti non sono più coerenti
    private void mostraTabella(OggettoRicerca nuovo) {
        risultatiTableView.getItems().clear();
        messaggioLabel.setText("");
    }

    @FXML
    public void onEseguiRicerca() {
        try {
            String valoreRicerca = barraRicercaTextField.getText();
            CriterioRicerca criterioSelezionato = criterioComboBox.getValue();
            OggettoRicerca oggettoSelezionato = oggettoComboBox.getValue();

            List<?> risultatiList = (oggettoSelezionato == OggettoRicerca.PLAYLIST)
                    ? PlaylistControl.getInstance().cerca(criterioSelezionato, valoreRicerca)
                    : ElementoMultimedialeControl.getInstance().cerca(criterioSelezionato, valoreRicerca);

            //Converto la lista in un ObservableList per la visualizzazione nella tabella
            elementiObservableList = FXCollections.observableArrayList(risultatiList);
            risultatiTableView.setItems(elementiObservableList);

            messaggioLabel.setStyle("-fx-text-fill: #0F172A;");
            messaggioLabel.setText("Trovati " + risultatiList.size() + (oggettoSelezionato == OggettoRicerca.PLAYLIST
                    ? " playlist (doppio clic per aprirla)." : " elementi."));
        }
        catch (IllegalArgumentException | IllegalStateException e) {
            messaggioLabel.setStyle("-fx-text-fill: red;");
            messaggioLabel.setText(e.getMessage());
        }
        catch (SQLException e) {
            messaggioLabel.setStyle("-fx-text-fill: red;");
            messaggioLabel.setText("Errore durante la ricerca: " + e.getMessage());
        }
    }

    @FXML
    public void onAggiungiAPlaylist() {
        System.out.println("Apro il dialog 'aggiungi a playlist' dalla ricerca...");
        Object scelto = risultatiTableView.getSelectionModel().getSelectedItem();
        String esito = AggiungiAPlaylistDialog.mostra(scelto instanceof ElementoMultimediale e ? e : null);
        if (esito != null) {
            messaggioLabel.setStyle("-fx-text-fill: #0F172A;");
            messaggioLabel.setText(esito);
        }
    }

    @FXML
    public void onIndietro() {
        System.out.println("Torno alla home...");
        SceneManager.getInstance().switchScene("Home.fxml");
    }
}
