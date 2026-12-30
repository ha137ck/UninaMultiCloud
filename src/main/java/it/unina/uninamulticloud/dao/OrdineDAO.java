package it.unina.uninamulticloud.dao;

import it.unina.uninamulticloud.entity.Ordine;

import java.sql.SQLException;
import java.util.List;

public interface OrdineDAO {

    void save(long idAlbum, long idElementoMultimediale) ;
    void delete(long idAlbum, int posizione);
    List<Ordine> findByAlbum(long idAlbum);
}
