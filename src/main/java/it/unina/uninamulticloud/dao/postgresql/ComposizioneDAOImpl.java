package it.unina.uninamulticloud.dao.postgresql;

import it.unina.uninamulticloud.dao.ComposizioneDAO;
import it.unina.uninamulticloud.entity.Composizione;
import it.unina.uninamulticloud.entity.ElementoMultimediale;
import it.unina.uninamulticloud.entity.Playlist;
import it.unina.uninamulticloud.util.DBConnection;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class ComposizioneDAOImpl implements ComposizioneDAO {

    @Override
    public void save(long idPlaylist, long idElementoMultimediale) {
        String queryMax = "SELECT COALESCE(MAX(posizione), 0) FROM Composizione WHERE idPlaylist = ?";
        String queryInsert = "INSERT INTO Composizione (posizione, idPlaylist, idElementoMultimediale) VALUES (?, ?, ?)";
        //Richiesta di connesione
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmtMax = conn.prepareStatement(queryMax);
             PreparedStatement pstmtInsert = conn.prepareStatement(queryInsert)) {

            // 1. Troviamo l'attuale posizione massima per quella playlist
            pstmtMax.setLong(1, idPlaylist);
            int nuovaPosizione = 1;
            try (ResultSet rs = pstmtMax.executeQuery()) {
                if (rs.next()) {
                    nuovaPosizione = rs.getInt(1) + 1;
                }
            }

            // 2. Inseriamo il nuovo elemento in coda
            pstmtInsert.setInt(1, nuovaPosizione);
            pstmtInsert.setLong(2, idPlaylist);
            pstmtInsert.setLong(3, idElementoMultimediale);
            pstmtInsert.executeUpdate();

        } catch (SQLException e) {
           throw new RuntimeException("Errore nell'inserimento dell'elemento nella playlist", e);
        }
    }

    @Override
    public void delete(long idPlaylist, int posizione) {
        String queryDelete = "DELETE FROM Composizione WHERE idPlaylist = ? AND posizione = ?";
        String queryMax = "SELECT COALESCE(MAX(posizione), 0) FROM Composizione WHERE idPlaylist = ?";
        // Una riga alla volta in ordine crescente: un UPDATE unico può violare la PK (non differibile) a metà
        String queryCompatta = "UPDATE Composizione SET posizione = posizione - 1 WHERE idPlaylist = ? AND posizione = ?";
        //Richiesta di connesione
        Connection conn = DBConnection.getInstance().getConnection();
        try {
            // È buona prassi usare una transazione per operazioni concatenate
            conn.setAutoCommit(false);

            try (PreparedStatement pstmtDelete = conn.prepareStatement(queryDelete);
                 PreparedStatement pstmtMax = conn.prepareStatement(queryMax);
                 PreparedStatement pstmtCompatta = conn.prepareStatement(queryCompatta)) {

                // 1. Eliminiamo la riga
                pstmtDelete.setLong(1, idPlaylist);
                pstmtDelete.setInt(2, posizione);
                pstmtDelete.executeUpdate();

                // 2. Scaliamo di -1 le posizioni successive, una alla volta, per chiudere il buco
                pstmtMax.setLong(1, idPlaylist);
                int max = 0;
                try (ResultSet rs = pstmtMax.executeQuery()) {
                    rs.next();
                    max = rs.getInt(1);
                }
                pstmtCompatta.setLong(1, idPlaylist);
                for (int p = posizione + 1; p <= max; p++) {
                    pstmtCompatta.setInt(2, p);
                    pstmtCompatta.executeUpdate();
                }
                //fine transazione
                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw new RuntimeException("Errore nella cancellazione dell'elemento", ex);
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella cancellazione dell'elemento", e);
        }
    }

    @Override
    public void swapPosizioni(long idPlaylist, int pos1, int pos2) {
        // "Parcheggio" a MAX+1 (>= 1, rispetta il CHECK) per evitare violazioni della PK (posizione, idPlaylist)
        String queryMax = "SELECT COALESCE(MAX(posizione), 0) + 1 FROM Composizione WHERE idPlaylist = ?";
        String query1 = "UPDATE Composizione SET posizione = ? WHERE idPlaylist = ? AND posizione = ?";
        String query2 = "UPDATE Composizione SET posizione = ? WHERE idPlaylist = ? AND posizione = ?";
        String query3 = "UPDATE Composizione SET posizione = ? WHERE idPlaylist = ? AND posizione = ?";
        //Richiesta di connesione
        Connection conn = DBConnection.getInstance().getConnection();
        try {
            //Inizio transazione
            conn.setAutoCommit(false);

            try (PreparedStatement pstmtMax = conn.prepareStatement(queryMax);
                 PreparedStatement pstmt1 = conn.prepareStatement(query1);
                 PreparedStatement pstmt2 = conn.prepareStatement(query2);
                 PreparedStatement pstmt3 = conn.prepareStatement(query3)) {

                pstmtMax.setLong(1, idPlaylist);
                int parcheggio;
                try (ResultSet rs = pstmtMax.executeQuery()) {
                    rs.next();
                    parcheggio = rs.getInt(1);
                }

                // Sposta il primo elemento sul parcheggio (MAX+1)
                pstmt1.setInt(1, parcheggio);
                pstmt1.setLong(2, idPlaylist);
                pstmt1.setInt(3, pos1);
                pstmt1.executeUpdate();

                // Sposta il secondo elemento sulla vecchia posizione del primo
                pstmt2.setInt(1, pos1);
                pstmt2.setLong(2, idPlaylist);
                pstmt2.setInt(3, pos2);
                pstmt2.executeUpdate();

                // Sposta il primo elemento (dal parcheggio) sulla vecchia posizione del secondo
                pstmt3.setInt(1, pos2);
                pstmt3.setLong(2, idPlaylist);
                pstmt3.setInt(3, parcheggio);
                pstmt3.executeUpdate();

                conn.commit();
            } catch (SQLException ex) {
                conn.rollback();
                throw new RuntimeException("Errore nella scambio delle posizioni", ex);
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella scambio delle posizioni", e);
        }
    }

    @Override
    public List<Composizione> findByPlaylist(long idPlaylist) {
        List<Composizione> elementi = new ArrayList<>();
        String query = "SELECT * FROM Composizione WHERE idPlaylist = ? ORDER BY posizione ASC";
        //Richiesta di connesione
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setLong(1, idPlaylist);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    elementi.add(mapResultSetToComposizione(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella ricerca delle composizioni", e);
        }
        return elementi;
    }

    // ==========================================
    // METODI DI SUPPORTO PRIVATI
    // ==========================================

    private Composizione mapResultSetToComposizione(ResultSet rs) throws SQLException {
        int posizione = rs.getInt("posizione");

        // Mock object per la Playlist (solo ID)
        Playlist playlist = new Playlist(rs.getLong("idPlaylist"), null, null, null, null) {};

        // Mock object per l'ElementoMultimediale (solo ID estratto prima della chiusura del ResultSet)
        long idElemento = rs.getLong("idElementoMultimediale");
        ElementoMultimediale elemento = new ElementoMultimediale() {};
        elemento.setIdElementoMultimediale(idElemento);

        return new Composizione(posizione, elemento, playlist);
    }
}