package it.unina.uninamulticloud.dao.postgresql;

import it.unina.uninamulticloud.dao.ModificaDAO;
import it.unina.uninamulticloud.entity.ElementoMultimediale;
import it.unina.uninamulticloud.entity.Modifica;
import it.unina.uninamulticloud.entity.PlaylistCondivisa;
import it.unina.uninamulticloud.entity.Utente;
import it.unina.uninamulticloud.util.DBConnection;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class ModificaDAOImpl implements ModificaDAO {

    @Override
    public void save(Modifica modifica) {
        String query = "INSERT INTO Modifica (dataModifica, azioneEseguita, matricola, idElementoMultimediale, idPlaylist) " +
                "VALUES (?, ?::TIPO_AZIONE, ?, ?, ?)";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setTimestamp(1, Timestamp.valueOf(modifica.getData()));
            pstmt.setString(2, modifica.getAzioneEseguita()); // Deve essere "INSERIMENTO", "ELIMINAZIONE" o "SPOSTAMENTO"

            pstmt.setString(3, modifica.getAutoreModifica().getMatricola());
            pstmt.setLong(4, modifica.getElementoCoinvolto().getIdElementoMultimediale());
            pstmt.setLong(5, modifica.getPlaylistModificata().getIdPlaylist());

            pstmt.executeUpdate();

        } catch (SQLException e) {
            throw new RuntimeException("Errore nella registrazione della modifica", e);
        }
    }

    @Override
    public List<Modifica> findByPlaylist(long idPlaylist) {
        List<Modifica> storico = new ArrayList<>();
        // Ordiniamo in modo decrescente (dalla più recente alla meno recente)
        String query = "SELECT * FROM Modifica WHERE idPlaylist = ? ORDER BY dataModifica DESC";
        //Richiesta di connessione
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setLong(1, idPlaylist);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    storico.add(mapResultSetToModifica(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella ricerca dello storico modifiche", e);
        }
        return storico;
    }

    // ==========================================
    // METODI DI SUPPORTO PRIVATI
    // ==========================================

    private Modifica mapResultSetToModifica(ResultSet rs) throws SQLException {
        LocalDateTime dataModifica = rs.getTimestamp("dataModifica").toLocalDateTime();
        String azione = rs.getString("azioneEseguita");

        // Creazione fittizia dell'Utente (solo ID)
        Utente autore = new Utente();
        autore.setMatricola(rs.getString("matricola"));

        // Creazione fittizia dell'ElementoMultimediale (solo ID estratto prima della chiusura del ResultSet)
        long idElemento = rs.getLong("idElementoMultimediale");
        ElementoMultimediale elemento = new ElementoMultimediale() {};
        elemento.setIdElementoMultimediale(idElemento);

        // Creazione fittizia della Playlist (solo ID)
        PlaylistCondivisa playlist = new PlaylistCondivisa(
                rs.getLong("idPlaylist"),
                null, null, null, null
        );

        return new Modifica(dataModifica, azione, autore, elemento, playlist);
    }
}