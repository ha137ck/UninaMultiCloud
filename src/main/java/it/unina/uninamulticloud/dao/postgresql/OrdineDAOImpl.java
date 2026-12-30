package it.unina.uninamulticloud.dao.postgresql;

import it.unina.uninamulticloud.dao.OrdineDAO;
import it.unina.uninamulticloud.entity.Album;
import it.unina.uninamulticloud.entity.ElementoMultimediale;
import it.unina.uninamulticloud.entity.Ordine;
import it.unina.uninamulticloud.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class OrdineDAOImpl implements OrdineDAO {

    @Override
    public void save(long idAlbum, long idElementoMultimediale) {
        String insert = "INSERT INTO Ordine (posizione, idAlbum, idElementoMultimediale) VALUES (?, ?, ?)";
        String maxPos = "SELECT COALESCE(MAX(posizione), 0) FROM Ordine WHERE idAlbum = ?";

        Connection conn = DBConnection.getInstance().getConnection();
        try(PreparedStatement pstmtInsert = conn.prepareStatement(insert);
            PreparedStatement pstmtMax = conn.prepareStatement(maxPos) ){

            //trovo la posizione massima per l'album'
            pstmtMax.setLong(1, idAlbum);
            int nuovaPosizione = 1;
            try(ResultSet rs = pstmtMax.executeQuery()){
                rs.next();
                nuovaPosizione = rs.getInt(1) + 1; //coalesce restituisce 0 se non sono presenti record
            }

            //inserisco il nuovo elemento all'ultima posizione
            pstmtInsert.setInt(1, nuovaPosizione);
            pstmtInsert.setLong(2, idAlbum);
            pstmtInsert.setLong(3, idElementoMultimediale);
            pstmtInsert.executeUpdate();
        }
        catch (SQLException e){
            throw new RuntimeException("Errore nella salvataggio dell'ordine", e);
        }
    }

    @Override
    public void delete(long idAlbum, int posizione) {
        String queryDelete = "DELETE FROM Ordine WHERE idAlbum = ? AND posizione = ?";
        String queryMaxPos = "SELECT COALESCE(MAX(posizione), 0) FROM Ordine WHERE idAlbum = ?";
        String queryCompattaPos = "UPDATE Ordine SET posizione = posizione - 1 WHERE idAlbum = ? AND posizione = ?";

        Connection conn = DBConnection.getInstance().getConnection();
        try{
            //inizio transazione
            conn.setAutoCommit(false);
            try( PreparedStatement pstmtDelete = conn.prepareStatement(queryDelete);
                PreparedStatement pstmtMax = conn.prepareStatement(queryMaxPos);
                PreparedStatement pstmtCompatta = conn.prepareStatement(queryCompattaPos) ){

                //trovo la posizione massima per l'album'
                pstmtMax.setLong(1, idAlbum);
                int maxPos = 0;
                try(ResultSet rs = pstmtMax.executeQuery()){
                    rs.next();
                    maxPos = rs.getInt(1);
                }

                //elimino l'ordine
                pstmtDelete.setLong(1, idAlbum);
                pstmtDelete.setInt(2, posizione);
                pstmtDelete.executeUpdate();

                //compatto le posizioni successive: eseguo un update per ogni posizione successiva
                pstmtCompatta.setLong(1, idAlbum);
                for(int p = posizione + 1; p <= maxPos; p++){
                    pstmtCompatta.setLong(2, p);
                    pstmtCompatta.executeUpdate();
                }
                //fine transazione
                conn.commit();
            }
            catch (SQLException e){
                conn.rollback();
                throw new RuntimeException("Errore nella cancellazione dell'ordine", e);
            }
            finally{
                conn.setAutoCommit(true);
            }
        }
        catch (SQLException e){
            throw new RuntimeException("Errore nella cancellazione dell'ordine", e);
        }
    }

    @Override
    public List<Ordine> findByAlbum(long idAlbum) {
        List<Ordine> ordini = new ArrayList<>();
        String query = "SELECT * FROM Ordine WHERE idAlbum = ? ORDER BY posizione ASC";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setLong(1, idAlbum);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    ordini.add(mapResultSetToOrdine(rs));
                }
            }
        }
        catch (SQLException e){
            throw new RuntimeException("Errore nella ricerca degli ordini", e);
        }
        return ordini;
    }


    private Ordine mapResultSetToOrdine(ResultSet rs) throws SQLException{
        int posizione = rs.getInt("posizione");
        //Mock object per l'Album (solo ID)
        Album album = new Album(rs.getLong("idAlbum"), null, null, null, null, null );
        //Mock object per l'ElementoMultimediale (solo ID)
        ElementoMultimediale elemento = new ElementoMultimediale() {};
        elemento.setIdElementoMultimediale(rs.getLong("idElementoMultimediale"));

        return new Ordine(posizione, album, elemento);
    }

}
