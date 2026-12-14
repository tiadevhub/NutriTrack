package db;

import java.sql.SQLException;
import java.util.ArrayList;

/**
 * Generic DAO contract (Generics + CRUD).
 * T = the object stored (Food, HistoryRecord ...), K = the type of its key (Integer, String ...).
 */
public interface Dao<T, K> {
    void create(T item) throws SQLException;          // C - INSERT
    T read(K key) throws SQLException;                // R - SELECT one row
    ArrayList<T> readAll() throws SQLException;       // R - SELECT all rows
    boolean update(T item) throws SQLException;       // U - UPDATE
    boolean delete(K key) throws SQLException;        // D - DELETE
}
