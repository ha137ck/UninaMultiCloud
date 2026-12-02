package it.unina.uninamulticloud.dao.postgresql;

import it.unina.uninamulticloud.dao.ElementoMultimedialeDAO;
import it.unina.uninamulticloud.entity.Audio;
import it.unina.uninamulticloud.entity.ElementoMultimediale;
import it.unina.uninamulticloud.entity.Utente;
import it.unina.uninamulticloud.entity.Video;
import it.unina.uninamulticloud.util.DBConnection;

import java.time.Duration;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class ElementoMultimedialeDAOImpl implements ElementoMultimedialeDAO {

    @Override
    public void insert(ElementoMultimediale elemento) throws SQLException {
        // idElementoMultimediale è gestito come BIGSERIAL (PK), pertanto viene omesso dall'insert statement
        String sql = "INSERT INTO ElementoMultimediale (titolo, durata, descrizione, " +
                "immagineCopertina, formato, filePath, tipo, risoluzione, bitRate, matricola) " +
                "VALUES (?, ?::interval, ?, ?, ?, ?, ?::TIPO_ELEMENTO_MULTIMEDIALE, ?, ?, ?)";
        //richiesta di connessione (fuori dal try with resources)
        Connection connection = DBConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, elemento.getTitolo());
            /*NOTA: Il formato INTERVAL di PostgreSQL accetta stringhe standard nel formato "HH:MM:SS"
             Duration.toString() restituisce una stringa nel formato "PT1H2M3S" accettato da postgresql */
            statement.setString(2, elemento.getDurata().toString());
            statement.setString(3, elemento.getDescrizione());

            // Gestione dell'immagine di copertina (memorizzata come varchar nel DB)
            if (elemento.getImmagineCopertina() != null) {
                statement.setString(4, elemento.getImmagineCopertina());
            } else {
                // In caso di valore nullo, bisogna specificare il tipo SQL: VARCHAR
                statement.setNull(4, java.sql.Types.VARCHAR);
            }

            statement.setString(5, elemento.getFormato());
            statement.setString(6, elemento.getFilePath());

            // RISOLUZIONE POLIMORFICA DELLA GERARCHIA
            //con una sola riga dell'if si controlla se l'oggetto è di tipo Audio o Video, si effettua un cast, si crea una variabile locale
            //si chiama pattern matching
            if (elemento instanceof Audio audio) {
                statement.setString(7, "audio");
                statement.setNull(8, Types.VARCHAR);          // imposta risoluzione null (non presente per audio)
                statement.setInt(9, audio.getBitRate());     // bitRate specifico per audio
            } else if (elemento instanceof Video video) {
                statement.setString(7, "video");
                statement.setString(8, video.getRisoluzione()); // risoluzione specifica per video
                statement.setNull(9, Types.INTEGER);          // bitRate non presente per video
            } else {
                throw new IllegalArgumentException("Sottoclasse di ElementoMultimediale non supportata.");
            }

            // Navigazione verso l'oggetto Utente (Autore) per estrarre la FK matricola
            if (elemento.getAutore() != null) {
                statement.setString(10, elemento.getAutore().getMatricola());
            } else {
                statement.setNull(10, Types.VARCHAR);
            }
            statement.executeUpdate();
        }
        //devo aggiungere un catch per SQLException?
    }

    @Override
    public ElementoMultimediale findById(long idElementoMultimediale) throws SQLException {
        String sql = "SELECT e.*, EXTRACT(EPOCH FROM e.durata) AS durata_sec, u.username, u.nome, u.cognome " +
                "FROM ElementoMultimediale e " +
                "LEFT JOIN Utente u ON e.matricola = u.matricola " +
                "WHERE e.idElementoMultimediale = ?";

        //EXTRACT(EPOCH FROM e.durata) AS durata_sec  serve per convertire il tipo interval di postgres in secondi (gestibili in java come long)

        Connection connection = DBConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, idElementoMultimediale);

            try (ResultSet resultSet = statement.executeQuery()) {
                if (resultSet.next()) {
                    return mapRow(resultSet);
                }
            }
        }
        //devo aggiungere un catch per SQLException?
        return null;
    }

    @Override
    public List<ElementoMultimediale> findAll() throws SQLException {
        String sql = "SELECT e.*, EXTRACT(EPOCH FROM e.durata) AS durata_sec, u.username, u.nome, u.cognome " +
                "FROM ElementoMultimediale e " +
                "LEFT JOIN Utente u ON e.matricola = u.matricola " +
                "ORDER BY e.dataCreazione DESC";

        return executeQueryList(sql, null);
    }

    //come funziona il parametro matricolaOrUsername? è un singolo parametro che uso nella select due volte?
    @Override
    public List<ElementoMultimediale> findByAutoreEsatto(String matricolaOrUsername) throws SQLException {
        // Consente la ricerca flessibile richiesta combinando matricola o username dell'utente
        String sql = "SELECT e.*, EXTRACT(EPOCH FROM e.durata) AS durata_sec, u.username, u.nome, u.cognome " +
                "FROM ElementoMultimediale e " +
                "JOIN Utente u ON e.matricola = u.matricola " +
                "WHERE u.matricola = ? OR u.username = ? " +
                "ORDER BY e.dataCreazione DESC";

        return executeQueryList(sql, statement -> {
            statement.setString(1, matricolaOrUsername);
            statement.setString(2, matricolaOrUsername);
        });
    }

    @Override
    public List<ElementoMultimediale> findByTipologiaPlaylist(String tipoPlaylist, Utente utenteLoggato) throws SQLException {
        String tipo = tipoPlaylist.toLowerCase();
        if (!"pubblica".equals(tipo) && utenteLoggato == null) {
            throw new IllegalArgumentException("Utente loggato necessario per playlist private o condivise.");
        }

        StringBuilder sql = new StringBuilder(
                "SELECT DISTINCT e.*, EXTRACT(EPOCH FROM e.durata) AS durata_sec, u.username, u.nome, u.cognome " +
                "FROM ElementoMultimediale e " +
                "JOIN Composizione c ON e.idElementoMultimediale = c.idElementoMultimediale " +
                "JOIN Playlist p ON c.idPlaylist = p.idPlaylist " +
                "LEFT JOIN Utente u ON e.matricola = u.matricola " +
                "WHERE p.tipo = ?::TIPO_PLAYLIST ");

        if ("privata".equals(tipo)) {
            sql.append("AND p.matricola = ? ");
        } else if ("condivisa".equals(tipo)) {
            sql.append("AND (p.matricola = ? OR EXISTS (" +
                    "SELECT 1 FROM Collaborazione col WHERE col.idPlaylist = p.idPlaylist AND col.matricola = ?)) ");
        }
        sql.append("ORDER BY e.idElementoMultimediale DESC");

        return executeQueryList(sql.toString(), statement -> {
            statement.setString(1, tipo);
            if ("privata".equals(tipo)) {
                statement.setString(2, utenteLoggato.getMatricola());
            } else if ("condivisa".equals(tipo)) {
                statement.setString(2, utenteLoggato.getMatricola());
                statement.setString(3, utenteLoggato.getMatricola());
            }
        });
    }

    @Override
    public List<ElementoMultimediale> findByTitolo(String titolo) throws SQLException {
        String titoloCorretto = titolo.replace("\\", "\\\\").replace("%","\\%").replace("_","\\_");
        String sql = "SELECT e.*, EXTRACT(EPOCH FROM e.durata) AS durata_sec, u.username, u.nome, u.cognome " +
                "FROM ElementoMultimediale e " +
                "JOIN Utente u ON e.matricola = u.matricola " +
                "WHERE e.titolo ILIKE ? ESCAPE '\\' " +
                "ORDER BY e.dataCreazione DESC";

        return executeQueryList(sql, statement ->{
            statement.setString(1, "%" + titoloCorretto + "%");
        });
    }


    // METODI di utilità


    /**
     * Metodo per mappare una riga del ResultSet nell'apposita classe Audio o Video.
     * Risolve a runtime l'istanza corretta (Audio o Video) basandosi sul discriminante del database.
     */
    private ElementoMultimediale mapRow(ResultSet resultSet) throws SQLException {
        //prendo il tipo per distinguere tra Audio e Video
        String tipo = resultSet.getString("tipo");
        ElementoMultimediale e;

        // Risoluzione della Gerarchia del Database per rientrare nel modello Astratto/Concreto OOP
        if ("audio".equalsIgnoreCase(tipo)) {
            Audio audio = new Audio();
            audio.setBitRate(resultSet.getInt("bitRate"));
            //perché assegno l'istanza di Audio an una variabile di tipo ElementoMultimediale?
            e = audio;
        } else if ("video".equalsIgnoreCase(tipo)) {
            Video video = new Video();
            video.setRisoluzione(resultSet.getString("risoluzione"));
            e = video;
        } else {
            throw new SQLException("Rilevato un tipo non valido per l'elemento multimediale: " + tipo);
        }

        // Popolamento dei campi comuni ereditati dalla classe astratta ElementoMultimediale:
        e.setIdElementoMultimediale(resultSet.getLong("idElementoMultimediale"));
        e.setTitolo(resultSet.getString("titolo"));


        //l'oggetto Duration è ottenuto un long che rappresenta i secondi
        e.setDurata(Duration.ofSeconds(resultSet.getLong("durata_sec")));
        e.setDescrizione(resultSet.getString("descrizione"));

        if (resultSet.getTimestamp("dataCreazione") != null) {
            e.setDataCreazione(resultSet.getTimestamp("dataCreazione").toLocalDateTime());
        }

        e.setImmagineCopertina(resultSet.getString("immagineCopertina"));
        e.setFormato(resultSet.getString("formato"));
        e.setFilePath(resultSet.getString("filePath"));

        // Ricostruzione dell'associazione ad Oggetti (Shallow loading dell'autore dell'elemento)
        //è possibile perché dalle select recupero con una join sulla tabella Utente i dati dell'utente "autore"
        String matricola = resultSet.getString("matricola");
        if (matricola != null) {
            Utente utente = new Utente();
            utente.setMatricola(matricola);
            utente.setUsername(resultSet.getString("username"));
            utente.setNome(resultSet.getString("nome"));
            utente.setCognome(resultSet.getString("cognome"));
            e.setAutore(utente); //Collego l'elemento all'utente proprietario
        }
        return e;
    }

    /**
     * Interfaccia funzionale adibita al binding dei parametri sulle query personalizzate.
     */
    //è un contenitore per poter passare come parametro un blocco di codice, in cui vengono impostati i parametri delle SELECT
    @FunctionalInterface
    private interface ParameterBinder {
        void bind(PreparedStatement statement) throws SQLException;
    }

    /**
     * Esegue una query strutturata riducendo la duplicazione del codice di gestione delle risorse JDBC.
     */
    //come funziona la lambda? come si usa il parametro binder?
    private List<ElementoMultimediale> executeQueryList(String sql, ParameterBinder binder) throws SQLException {
        List<ElementoMultimediale> lista = new ArrayList<>();
        //Richiesta di connessione
        Connection connection = DBConnection.getInstance().getConnection();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (binder != null) {
                binder.bind(statement);//cosa vuol dire?
            }
            // Esecuzione della query
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    //Creo un nuovo elemento multimediale e lo popolo con i dati del ResultSet
                    //Aggiungo l'elemento multimediale alla lista
                    lista.add(mapRow(resultSet)); //resulSet è una solo riga? o è tutta una tabella?
                }
            }
        }
        //devo aggiungere un catch per SQLException?

        return lista;
    }
}
