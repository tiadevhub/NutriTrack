package concurrent;

import java.sql.SQLException;
import service.MealService;

/**
 * Background daemon thread that saves today's summary every few seconds.
 * It waits with wait(timeout) on its own lock, so it is TIMED_WAITING most of the time
 * and can be woken immediately with notifyAll() when the application stops.
 */
public class AutoSaver implements Runnable {
    private final MealService meals;
    private final ActivityLogger activity;
    private final long intervalMillis;
    private final Object lock = new Object();
    private boolean running = true;
    private int runs = 0;
    private String lastRun = "never";
    private Thread worker;

    public AutoSaver(MealService meals, ActivityLogger activity, long intervalMillis) {
        this.meals = meals;
        this.activity = activity;
        this.intervalMillis = intervalMillis;
    }

    public void start() {
        worker = new Thread(this, "nutri-auto-saver");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    public void run() {
        while (true) {
            synchronized (lock) {
                if (!running) return;
                try {
                    lock.wait(intervalMillis);        // TIMED_WAITING
                } catch (InterruptedException e) {
                    return;
                }
                if (!running) return;
            }
            try {
                if (meals.autoSave()) {
                    synchronized (lock) {
                        runs++;
                        lastRun = java.time.LocalTime.now().withNano(0).toString();
                    }
                    activity.log("Auto-saved today's summary");
                }
            } catch (SQLException e) {
                System.out.println("Auto-save failed: " + e.getMessage());
            }
        }
    }

    public void stop() {
        synchronized (lock) {
            running = false;
            lock.notifyAll();
        }
    }

    public long getIntervalSeconds() { return intervalMillis / 1000; }
    public int getRuns() { synchronized (lock) { return runs; } }
    public String getLastRun() { synchronized (lock) { return lastRun; } }
    public Thread getWorker() { return worker; }
}
