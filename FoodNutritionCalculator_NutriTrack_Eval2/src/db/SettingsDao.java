package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/** Key/value settings (currently the daily calorie goal). */
public class SettingsDao {
    public String get(String key, String fallback) throws SQLException {
        try (Connection con = Database.connect();
             PreparedStatement ps = con.prepareStatement("SELECT setting_value FROM settings WHERE setting_key = ?")) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : fallback;
            }
        }
    }

    public void put(String key, String value) throws SQLException {
        try (Connection con = Database.connect()) {
            int changed;
            try (PreparedStatement up = con.prepareStatement("UPDATE settings SET setting_value = ? WHERE setting_key = ?")) {
                up.setString(1, value);
                up.setString(2, key);
                changed = up.executeUpdate();
            }
            if (changed == 0) {
                try (PreparedStatement in = con.prepareStatement("INSERT INTO settings (setting_key, setting_value) VALUES (?,?)")) {
                    in.setString(1, key);
                    in.setString(2, value);
                    in.executeUpdate();
                }
            }
        }
    }
}
