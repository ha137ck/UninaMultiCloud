package it.unina.uninamulticloud.dao.postgresql;

import it.unina.uninamulticloud.dao.AlbumDAO;
import it.unina.uninamulticloud.entity.Album;
import it.unina.uninamulticloud.entity.Utente;
import it.unina.uninamulticloud.util.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class AlbumDAOImpl implements AlbumDAO {
    @Override
    public void save(Album album) throws SQLException {
        //durataTotale e dataPubblicazione sono gestite automaticamente dal database
        String sql = "INSERT INTO Album (titolo, descrizione, matricola) VALUES (?,?,?)";
        Connection connection = DBConnection.getInstance().getConnection();
        try(PreparedStatement statement = connection.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS)){
            statement.setString(1, album.getTitolo());
            statement.setString(2, album.getDescrizione());
            statement.setString(3, album.getAutore().getMatricola());
            int numRighe = statement.executeUpdate();
            if(numRighe > 0){
                try (ResultSet generatedKeys = statement.getGeneratedKeys()){
                    if(generatedKeys.next()) { album.setIdAlbum(generatedKeys.getLong(1)); }
                }
            }
        }
    }

    @Override
    public void delete(long idAlbum) throws SQLException{

        String sql = "DELETE FROM Album WHERE idAlbum = ?";
        Connection connection = DBConnection.getInstance().getConnection();
        try(PreparedStatement statement = connection.prepareStatement(sql)){
            statement.setLong(1, idAlbum);
            statement.executeUpdate();
        }
    }

    @Override
    public Album findById(long idAlbum) throws SQLException {
        String sql = "SELECT a.*, u.username, u.nome, u.cognome, EXTRACT(EPOCH FROM a.durataTotale) as durataTotaleSecondi"+
                " FROM Album as a JOIN Utente as u ON a.matricola = u.matricola " +
                "WHERE a.idAlbum = ? "+
                "ORDER BY a.dataPubblicazione DESC";
        Album album = null;
        Connection connection = DBConnection.getInstance().getConnection();
        try(PreparedStatement statement = connection.prepareStatement(sql)){
            statement.setLong(1, idAlbum);
            try(ResultSet rs = statement.executeQuery()){
                if(rs.next()){
                    album = mapResultSetToAlbum(rs);
                }
            }
        }
        return album;
    }

    @Override
    public List<Album> findAll() throws SQLException {
        String sql = "SELECT a.*, u.username, u.nome, u.cognome, EXTRACT(EPOCH FROM a.durataTotale) as durataTotaleSecondi"+
                " FROM Album as a JOIN Utente as u ON a.matricola = u.matricola "+
                "ORDER BY a.dataPubblicazione DESC";
        List<Album> listaAlbum = new ArrayList<>();
        Connection connection = DBConnection.getInstance().getConnection();
        try(PreparedStatement statement = connection.prepareStatement(sql)){

            try(ResultSet rs = statement.executeQuery()){
                while(rs.next()){
                    listaAlbum.add(mapResultSetToAlbum(rs));
                }
            }
        }
        return listaAlbum;
    }

    @Override
    public List<Album> findByAutore(String username) throws SQLException {

        String sql = "SELECT a.*, u.username, u.nome, u.cognome, EXTRACT(EPOCH FROM a.durataTotale) as durataTotaleSecondi"+
                " FROM Album as a JOIN Utente as u ON a.matricola = u.matricola " +
                "WHERE u.username ILIKE ? ESCAPE '\\' "+
                "ORDER BY a.dataPubblicazione DESC";

        String usernameCorretto = username.replace("\\", "\\\\").replace("%","\\%").replace("_","\\_");

        List<Album> listaAlbum = new ArrayList<>();
        Connection connection = DBConnection.getInstance().getConnection();
        try(PreparedStatement statement = connection.prepareStatement(sql)){
            statement.setString(1, "%" + usernameCorretto + "%");
            try(ResultSet rs = statement.executeQuery()){
                while(rs.next()){
                    listaAlbum.add(mapResultSetToAlbum(rs));
                }
            }
        }
        return listaAlbum;

    }

    @Override
    public List<Album> findByTitolo(String titolo) throws SQLException{

        String sql = "SELECT a.*, u.username, u.nome, u.cognome, EXTRACT(EPOCH FROM a.durataTotale) as durataTotaleSecondi"+
                " FROM Album as a JOIN Utente as u ON a.matricola = u.matricola " +
                "WHERE a.titolo ILIKE ? ESCAPE '\\' "+
                "ORDER BY a.dataPubblicazione DESC";
        String titoloCorretto = titolo.replace("\\", "\\\\").replace("%","\\%").replace("_","\\_");

        List<Album> listaAlbum = new ArrayList<>();
        Connection connection = DBConnection.getInstance().getConnection();
        try(PreparedStatement statement = connection.prepareStatement(sql)){

            statement.setString(1, "%" + titoloCorretto + "%");
            try(ResultSet rs = statement.executeQuery()){
                while(rs.next()){
                    listaAlbum.add(mapResultSetToAlbum(rs));
                }
            }
        }
        return listaAlbum;
    }

    private Album mapResultSetToAlbum(ResultSet resultSet) throws SQLException {

        Utente autore = new Utente();
        autore.setMatricola(resultSet.getString("matricola"));
        autore.setNome(resultSet.getString("nome"));
        autore.setCognome(resultSet.getString("cognome"));
        autore.setUsername(resultSet.getString("username"));

        Long idAlbum = resultSet.getLong("idAlbum");
        String titolo = resultSet.getString("titolo");
        LocalDateTime dataPubblicazione = resultSet.getTimestamp("dataPubblicazione").toLocalDateTime();
        String descrizione = (resultSet.getString("descrizione") == null) ? "" : resultSet.getString("descrizione");
        Duration durataTotale = Duration.ofSeconds(resultSet.getLong("durataTotaleSecondi"));

        return new Album(idAlbum, titolo, dataPubblicazione, descrizione, autore, durataTotale);
    }
}
