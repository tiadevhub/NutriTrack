package db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import concurrent.ActivityEvent;

/** Stores the activity feed written by the logger thread. */
public class ActivityDao {
    private long nextId = -1;

    /** Only the single logger thread calls this, but the method is synchronized to be safe. */
    public synchronized void insert(ActivityEvent e) throws SQLException {
        try (Connection con = Database.connect()) {
            if (nextId < 0) nextId = maxId(con) + 1;
            try (PreparedStatement ps = con.prepareStatement(
                    "INSERT INTO activity_log (id, created_at, thread_name, message) VALUES (?,?,?,?)")) {
                ps.setLong(1, nextId++);
                ps.setString(2, e.getTime());
                ps.setString(3, e.getThreadName());
                ps.setString(4, e.getMessage());
                ps.executeUpdate();
            }
        }
    }

    /** Newest first; LIMIT is bound as a parameter too. */
    public ArrayList<ActivityEvent> latest(int count) throws SQLException {
        ArrayList<ActivityEvent> list = new ArrayList<>();
        try (Connection con = Database.connect(); PreparedStatement ps = con.prepareStatement(
                "SELECT created_at, thread_name, message FROM activity_log ORDER BY id DESC LIMIT ?")) {
            ps.setInt(1, count);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(new ActivityEvent(rs.getString(1), rs.getString(2), rs.getString(3)));
            }
        }
        return list;
    }

    private long maxId(Connection con) throws SQLException {
        try (PreparedStatement ps = con.prepareStatement("SELECT MAX(id) FROM activity_log"); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        }
    }
}
