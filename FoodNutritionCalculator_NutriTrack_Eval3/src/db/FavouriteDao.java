package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

/** Favourite food IDs. */
public class FavouriteDao {
    public ArrayList<Integer> readAll() throws SQLException {
        ArrayList<Integer> ids = new ArrayList<>();
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement("SELECT food_id FROM favourites");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) ids.add(Integer.valueOf(rs.getInt(1)));
        }
        return ids;
    }

    public void add(int foodId) throws SQLException {
        try (Connection con = Database.connect()) {
            if (exists(con, foodId)) return;
            try (PreparedStatement ps = con.prepareStatement("INSERT INTO favourites (food_id) VALUES (?)")) {
                ps.setInt(1, foodId);
                ps.executeUpdate();
            }
        }
    }

    public void remove(int foodId) throws SQLException {
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("DELETE FROM favourites WHERE food_id = ?")) {
            ps.setInt(1, foodId);
            ps.executeUpdate();
        }
    }

    private boolean exists(Connection con, int foodId) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT 1 FROM favourites WHERE food_id = ?")) {
            ps.setInt(1, foodId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }
}
