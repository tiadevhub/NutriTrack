package service;

import db.ActivityDao;
import java.sql.SQLException;

/** Synchronous activity logging; no worker thread or queue. */
public class ActivityLogger {
    private final ActivityDao dao;
    public ActivityLogger(ActivityDao dao) { this.dao = dao; }
    public void log(String message) {
        try { dao.insert(ActivityEvent.now(message)); }
        catch (SQLException e) { System.out.println("Activity log failed: " + e.getMessage()); }
    }
}
