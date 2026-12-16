package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;

/** Meal log rows: one row per (date, meal, food). */
public class MealEntryDao {

    /** Simple holder for one row. */
    public static class Row {
        public final String meal;
        public final int foodId;
        public final double servings;
        public Row(String meal, int foodId, double servings) {
            this.meal = meal; this.foodId = foodId; this.servings = servings;
        }
    }

    public ArrayList<Row> readDay(String date) throws SQLException {
        ArrayList<Row> rows = new ArrayList<>();
        String sql = "SELECT meal, food_id, servings FROM meal_entries WHERE log_date = ?";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, date);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(new Row(rs.getString(1), rs.getInt(2), rs.getDouble(3)));
            }
        }
        return rows;
    }

    /** INSERT or UPDATE: tries UPDATE first, inserts when no row was changed. */
    public void save(String date, String meal, int foodId, double servings) throws SQLException {
        try (Connection con = Database.connect()) {
            try (PreparedStatement up = con.prepareStatement(
                    "UPDATE meal_entries SET servings = ? WHERE log_date = ? AND meal = ? AND food_id = ?")) {
                up.setDouble(1, servings);
                up.setString(2, date);
                up.setString(3, meal);
                up.setInt(4, foodId);
                if (up.executeUpdate() > 0) return;
            }
            try (PreparedStatement in = con.prepareStatement(
                    "INSERT INTO meal_entries (log_date, meal, food_id, servings) VALUES (?,?,?,?)")) {
                in.setString(1, date);
                in.setString(2, meal);
                in.setInt(3, foodId);
                in.setDouble(4, servings);
                in.executeUpdate();
            }
        }
    }

    public void delete(String date, String meal, int foodId) throws SQLException {
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(
                "DELETE FROM meal_entries WHERE log_date = ? AND meal = ? AND food_id = ?")) {
            ps.setString(1, date);
            ps.setString(2, meal);
            ps.setInt(3, foodId);
            ps.executeUpdate();
        }
    }

    public void clearMeal(String date, String meal) throws SQLException {
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(
                "DELETE FROM meal_entries WHERE log_date = ? AND meal = ?")) {
            ps.setString(1, date);
            ps.setString(2, meal);
            ps.executeUpdate();
        }
    }

    /** Used when a custom food is deleted: remove it from every day. */
    public void deleteFoodEverywhere(int foodId) throws SQLException {
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("DELETE FROM meal_entries WHERE food_id = ?")) {
            ps.setInt(1, foodId);
            ps.executeUpdate();
        }
    }
}
