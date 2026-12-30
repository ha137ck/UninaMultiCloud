package it.unina.uninamulticloud.dao.postgresql;

import it.unina.uninamulticloud.dao.PlaylistDAO;
import it.unina.uninamulticloud.entity.*;
import it.unina.uninamulticloud.util.DBConnection;

import java.sql.*;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * IL CODICE PER L'APERTURA DELLA CONNESSIONE E RESULTSET può essere fattorizzato.
 * */
public class PlaylistDAOImpl implements PlaylistDAO {

    private final String SELECT_BASE = "SELECT u.username, u.nome, u.cognome, p.*," +
            " EXTRACT(EPOCH FROM p.durataTotale) as durataTotaleSecondi " +
            " FROM Playlist as p JOIN Utente as u ON p.matricola = u.matricola ";

    @Override
    public Playlist findById(long idPlaylist) {
        Playlist playlist = null;
        String query = SELECT_BASE + " WHERE p.idPlaylist = ?";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setLong(1, idPlaylist);
            try (ResultSet rs = pstmt.executeQuery()) {
                if (rs.next()) {
                    playlist = mapResultSetToPlaylist(rs);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella ricerca della playlist", e);
        }
        return playlist;
    }

    @Override
    public List<Playlist> findVisibiliByTitolo(String titolo, String matricolaUtente) {
        String testo = titolo.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return findVisibili("p.titolo ILIKE ? ESCAPE '\\'", matricolaUtente, "%" + testo + "%");
    }

    @Override
    public List<Playlist> findVisibiliByAutore(String matricolaOrUsername, String matricolaUtente) {
        return findVisibili("(u.matricola = ? OR u.username = ?)", matricolaUtente, matricolaOrUsername, matricolaOrUsername);
    }

    // visibilità: pubblica per tutti, privata/condivisa solo al proprietario (e ai collaboratori per la condivisa)
    //varargs per poter passare più parametri String
    private List<Playlist> findVisibili(String filtro, String matricolaUtente, String... parametri) {
        List<Playlist> lista = new ArrayList<>();
        String query = SELECT_BASE + " WHERE " + filtro + " AND (p.tipo = 'pubblica' OR p.matricola = ?" +
                " OR EXISTS (SELECT 1 FROM Collaborazione c WHERE c.idPlaylist = p.idPlaylist AND c.matricola = ?))" +
                " ORDER BY p.dataPubblicazione DESC";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            int i = 1;
            for (String parametro : parametri) pstmt.setString(i++, parametro);
            pstmt.setString(i++, matricolaUtente);
            pstmt.setString(i, matricolaUtente);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapResultSetToPlaylist(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella ricerca delle playlist", e);
        }
        return lista;
    }

    @Override
    public List<Playlist> findByProprietario(String matricola) {
        List<Playlist> lista = new ArrayList<>();
        String query = SELECT_BASE + " WHERE p.matricola = ? ORDER BY dataPubblicazione DESC";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setString(1, matricola);

            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapResultSetToPlaylist(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella ricerca delle playlist", e);
        }
        return lista;
    }

    @Override
    public void save(Playlist playlist, String matricolaProprietario) {
        String query = "INSERT INTO Playlist (titolo, descrizione, tipo, matricola) " +
                "VALUES (?, ?, ?::TIPO_PLAYLIST, ?)";
        Connection conn = DBConnection.getInstance().getConnection();
        //creo lo statement con l'opzione RETURN_GENERATED_KEYS per ottenere l'ID generato.
        try (PreparedStatement pstmt = conn.prepareStatement(query, Statement.RETURN_GENERATED_KEYS)) {

            pstmt.setString(1, playlist.getTitolo());
            pstmt.setString(2, playlist.getDescrizione());

            if (playlist instanceof PlaylistPubblica) {
                pstmt.setString(3, "pubblica");
            } else if (playlist instanceof PlaylistPrivata) {
                pstmt.setString(3, "privata");
            } else if (playlist instanceof PlaylistCondivisa) {
                pstmt.setString(3, "condivisa");
            } else {
                throw new IllegalArgumentException("Tipo di playlist sconosciuto");
            }

            pstmt.setString(4, matricolaProprietario);
            //esegue l'inserimento e restituisce il numero di righe interessate (1 in questo caso)
            int affectedRows = pstmt.executeUpdate();
            if (affectedRows > 0) {
                try (ResultSet generatedKeys = pstmt.getGeneratedKeys()) {
                    if (generatedKeys.next()) {
                        // Recupera l'ID generato e lo assegna all'oggetto Playlist.
                        //l'id viene recuperato dalla tabella GeneratedKeys alla colonna 1 che corrisponde all'ID generato.
                        playlist.setIdPlaylist(generatedKeys.getLong(1));
                    }
                }
            }
        } catch (SQLException e) {
           throw new RuntimeException("Errore nella creazione della playlist", e);
        }
    }

    /**
     * Restituisce tutte le playlist di un determinato tipo
     * @param tipo
     * @return Lista di playlist di tipo specificato
     */
    @Override
    public List<Playlist> findByTipo(String tipo) {
        List<Playlist> lista = new ArrayList<>();
        String query = SELECT_BASE + " WHERE p.tipo = ?::TIPO_PLAYLIST ORDER BY p.dataPubblicazione DESC";
        //Richiesta di connesione
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, tipo);
            try (ResultSet rs = pstmt.executeQuery()) {
                while (rs.next()) {
                    //aggiungo gli oggetti "mappati" alla lista
                    lista.add(mapResultSetToPlaylist(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella ricerca delle playlist", e);
        }
        return lista;
    }

    @Override
    public void updateTitolo(long idPlaylist, String nuovoTitolo) {
        String query = "UPDATE Playlist SET titolo = ? WHERE idPlaylist = ?";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {
            pstmt.setString(1, nuovoTitolo);
            pstmt.setLong(2, idPlaylist);
            pstmt.executeUpdate();
        } catch (SQLException e) {
            throw new RuntimeException("Errore nella modifica del titolo della playlist", e);
        }
    }

    @Override
    public void delete(long idPlaylist) {
        String query = "DELETE FROM Playlist WHERE idPlaylist = ?";
        Connection conn = DBConnection.getInstance().getConnection();
        try (PreparedStatement pstmt = conn.prepareStatement(query)) {

            pstmt.setLong(1, idPlaylist);
            pstmt.executeUpdate();

        } catch (SQLException e) {
            throw new RuntimeException("Errore nella cancellazione della playlist", e);
        }
    }

    //non usa le lambda
    private Playlist mapResultSetToPlaylist(ResultSet rs) throws SQLException {
        String tipo = rs.getString("tipo");
        long id = rs.getLong("idPlaylist");
        String titolo = rs.getString("titolo");
        LocalDateTime dataPub = rs.getTimestamp("dataPubblicazione").toLocalDateTime();
        String descrizione = (rs.getString("descrizione") == null) ? "" : rs.getString("descrizione");
        Duration durataTotale = Duration.ofSeconds(rs.getLong("durataTotaleSecondi"));

        //creo l'oggetto Playlist con il tipo specificato (uso una switch expression)
        Playlist p = switch(tipo) {
            case "pubblica" -> new PlaylistPubblica(id, titolo, dataPub, descrizione, durataTotale);
            case "privata" -> new PlaylistPrivata(id, titolo, dataPub, descrizione, durataTotale);
            case "condivisa" -> new PlaylistCondivisa(id, titolo, dataPub, descrizione, durataTotale);
            default -> throw new IllegalArgumentException("Tipo di playlist sconosciuto");
        };

        //imposto il proprietario della playlist, recupero solo le info utili per la playlist
        Utente proprietario = new Utente();
        proprietario.setMatricola(rs.getString("matricola"));
        proprietario.setNome(rs.getString("nome"));
        proprietario.setCognome(rs.getString("cognome"));
        proprietario.setUsername(rs.getString("username"));
        p.setProprietario(proprietario);

        return p;
    }
}