package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import model.Food;
import service.FoodFactory;
import service.FoodService;

/** CRUD for the foods table using PreparedStatement (parameter binding => no SQL injection). */
public class FoodDao implements Dao<Food, Integer> {

    private static final String COLUMNS = "id, name, category, serving, calories, protein, carbs, fat, fibre";

    /** CREATE */
    public void create(Food f) throws SQLException {
        String sql = "INSERT INTO foods (" + COLUMNS + ", is_custom) VALUES (?,?,?,?,?,?,?,?,?,?)";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            bind(ps, f);
            ps.executeUpdate();
        }
    }

    /** Batch insert used once to seed the 40 predefined foods. */
    public void createAll(ArrayList<Food> list) throws SQLException {
        String sql = "INSERT INTO foods (" + COLUMNS + ", is_custom) VALUES (?,?,?,?,?,?,?,?,?,?)";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            con.setAutoCommit(false);
            try {
                for (Food f : list) {
                    bind(ps, f);
                    ps.addBatch();
                }
                ps.executeBatch();
                con.commit();
            } catch (SQLException e) {
                con.rollback();
                throw e;
            }
        }
    }

    /** READ one */
    public Food read(Integer id) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM foods WHERE id = ?";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setInt(1, id.intValue());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** READ all - cursor iteration with rs.next() */
    public ArrayList<Food> readAll() throws SQLException {
        ArrayList<Food> list = new ArrayList<>();
        String sql = "SELECT " + COLUMNS + " FROM foods ORDER BY id";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(map(rs));
        }
        return list;
    }

    /** UPDATE (used for editing a custom food) */
    public boolean update(Food f) throws SQLException {
        String sql = "UPDATE foods SET name=?, category=?, serving=?, calories=?, protein=?, carbs=?, fat=?, fibre=? "
            + "WHERE id=? AND is_custom=1";
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(sql)) {
            ps.setString(1, f.getName());
            ps.setString(2, f.getCategory());
            ps.setString(3, f.getServing());
            ps.setDouble(4, f.getCalories());
            ps.setDouble(5, f.getProtein());
            ps.setDouble(6, f.getCarbs());
            ps.setDouble(7, f.getFat());
            ps.setDouble(8, f.getFibre());
            ps.setInt(9, f.getId());
            return ps.executeUpdate() == 1;       // executeUpdate returns the number of rows changed
        }
    }

    /** DELETE */
    public boolean delete(Integer id) throws SQLException {
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("DELETE FROM foods WHERE id = ? AND is_custom = 1")) {
            ps.setInt(1, id.intValue());
            return ps.executeUpdate() == 1;
        }
    }

    public int maxId() throws SQLException {
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement("SELECT MAX(id) FROM foods");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;   // typed getter; NULL becomes 0
        }
    }

    private void bind(PreparedStatement ps, Food f) throws SQLException {
        ps.setInt(1, f.getId());
        ps.setString(2, f.getName());
        ps.setString(3, f.getCategory());
        ps.setString(4, f.getServing());
        ps.setDouble(5, f.getCalories());
        ps.setDouble(6, f.getProtein());
        ps.setDouble(7, f.getCarbs());
        ps.setDouble(8, f.getFat());
        ps.setDouble(9, f.getFibre());
        ps.setInt(10, FoodService.isCustomId(f.getId()) ? 1 : 0);
    }

    /** ResultSet row -> Java object (typed getters). */
    private Food map(ResultSet rs) throws SQLException {
        return FoodFactory.create(rs.getInt("id"), rs.getString("name"), rs.getString("category"),
            rs.getString("serving"), rs.getDouble("calories"), rs.getDouble("protein"),
            rs.getDouble("carbs"), rs.getDouble("fat"), rs.getDouble("fibre"));
    }
}
