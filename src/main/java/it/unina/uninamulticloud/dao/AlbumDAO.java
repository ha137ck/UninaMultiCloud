package it.unina.uninamulticloud.dao;

import it.unina.uninamulticloud.entity.Album;

import java.sql.SQLException;
import java.util.List;

public interface AlbumDAO {

    void save(Album album) throws SQLException;
    void delete(long idAlbum) throws SQLException;
    Album findById(long idAlbum) throws SQLException;
    List<Album> findAll() throws SQLException;
    List<Album> findByAutore(String autore) throws SQLException;
    List<Album> findByTitolo(String titolo) throws SQLException;
}
