package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import model.HistoryRecord;

/** CRUD for saved days (day_history table). The key is the date text YYYY-MM-DD. */
public class HistoryDao implements Dao<HistoryRecord, String> {

    public void create(HistoryRecord r) throws SQLException {
        String sql = "INSERT INTO day_history (log_date, calories, protein, carbs, fat, fibre, goal, summary) "
            + "VALUES (?,?,?,?,?,?,?,?)";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, r.getDate());
            ps.setDouble(2, r.getCalories());
            ps.setDouble(3, r.getProtein());
            ps.setDouble(4, r.getCarbs());
            ps.setDouble(5, r.getFat());
            ps.setDouble(6, r.getFibre());
            ps.setDouble(7, r.getGoal());
            ps.setString(8, r.getSummary());
            ps.executeUpdate();
        }
    }

    public HistoryRecord read(String date) throws SQLException {
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM day_history WHERE log_date = ?")) {
            ps.setString(1, date);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    public ArrayList<HistoryRecord> readAll() throws SQLException {
        ArrayList<HistoryRecord> list = new ArrayList<>();
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("SELECT * FROM day_history ORDER BY log_date");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(map(rs));
        }
        return list;
    }

    public boolean update(HistoryRecord r) throws SQLException {
        String sql = "UPDATE day_history SET calories=?, protein=?, carbs=?, fat=?, fibre=?, goal=?, summary=? WHERE log_date=?";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setDouble(1, r.getCalories());
            ps.setDouble(2, r.getProtein());
            ps.setDouble(3, r.getCarbs());
            ps.setDouble(4, r.getFat());
            ps.setDouble(5, r.getFibre());
            ps.setDouble(6, r.getGoal());
            ps.setString(7, r.getSummary());
            ps.setString(8, r.getDate());
            return ps.executeUpdate() == 1;
        }
    }

    public boolean delete(String date) throws SQLException {
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("DELETE FROM day_history WHERE log_date = ?")) {
            ps.setString(1, date);
            return ps.executeUpdate() == 1;
        }
    }

    /** "Save day" = update if the date exists, otherwise create. */
    public void save(HistoryRecord r) throws SQLException {
        if (!update(r)) create(r);
    }

    private HistoryRecord map(ResultSet rs) throws SQLException {
        return new HistoryRecord(rs.getString("log_date"), rs.getDouble("calories"), rs.getDouble("protein"),
            rs.getDouble("carbs"), rs.getDouble("fat"), rs.getDouble("fibre"), rs.getDouble("goal"),
            rs.getString("summary"));
    }
}
