package concurrent;

import db.ActivityDao;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.sql.SQLException;

/**
 * Producer-consumer in action.
 *   Producers : the HTTP request threads call log(...) which only puts an event in the buffer (fast).
 *   Consumer  : ONE daemon thread "nutri-activity-logger" takes events and writes them to the
 *               database (JDBC) and to data/logs/activity.log (file handling).
 */
public class ActivityLogger implements Runnable {
    private final BoundedBuffer<ActivityEvent> buffer = new BoundedBuffer<>(200);
    private final ActivityDao dao;
    private final File logFile = new File("data/logs/activity.log");
    private Thread worker;
    private long produced = 0;
    private long consumed = 0;

    public ActivityLogger(ActivityDao dao) {
        this.dao = dao;
    }

    public void start() {
        worker = new Thread(this, "nutri-activity-logger");
        worker.setDaemon(true);                       // daemon: does not keep the JVM alive
        worker.setPriority(Thread.MIN_PRIORITY + 2);  // background work, low priority
        worker.start();
    }

    /** Called by producer threads. */
    public void log(String message) {
        try {
            buffer.put(ActivityEvent.now(message));
            synchronized (this) { produced++; }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Consumer loop. */
    public void run() {
        File folder = logFile.getParentFile();
        if (folder != null) folder.mkdirs();
        while (true) {
            try {
                ActivityEvent event = buffer.take();
                if (event == ActivityEvent.STOP) break;
                store(event);
                synchronized (this) { consumed++; }
            } catch (InterruptedException e) {
                break;
            }
        }
    }

    private void store(ActivityEvent e) {
        try {
            dao.insert(e);
        } catch (SQLException ex) {
            System.out.println("Activity log (database) failed: " + ex.getMessage());
        }
        // append mode: true => keep earlier lines
        try (PrintWriter out = new PrintWriter(new BufferedWriter(new FileWriter(logFile, true)))) {
            out.println(e.getTime() + " [" + e.getThreadName() + "] " + e.getMessage());
        } catch (IOException ex) {
            System.out.println("Activity log (file) failed: " + ex.getMessage());
        }
    }

    /** Used by the shutdown hook: send the stop marker and wait for the consumer to finish. */
    public void stop() {
        try {
            buffer.put(ActivityEvent.STOP);
            if (worker != null) worker.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public synchronized long getProduced() { return produced; }
    public synchronized long getConsumed() { return consumed; }
    public int getQueued() { return buffer.size(); }
    public int getCapacity() { return buffer.getCapacity(); }
    public Thread getWorker() { return worker; }
}
