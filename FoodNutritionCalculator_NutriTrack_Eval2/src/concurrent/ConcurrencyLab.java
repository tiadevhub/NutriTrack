package concurrent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Teaching demos that run on request.
 *  1. race(): the same job with an unsafe counter, a volatile counter and a synchronized counter.
 *  2. states(): walks four threads through NEW, RUNNABLE, TIMED_WAITING, BLOCKED, WAITING and TERMINATED.
 */
public class ConcurrencyLab {

    // ---------- 1. race condition ----------
    private interface Counter { void inc(); int get(); }

    private static class UnsafeCounter implements Counter {
        private int count;
        public void inc() { count++; }                 // read-modify-write: NOT atomic
        public int get() { return count; }
    }

    private static class VolatileCounter implements Counter {
        private volatile int count;
        public void inc() { count++; }                 // visible to others, but still NOT atomic
        public int get() { return count; }
    }

    private static class SyncCounter implements Counter {
        private int count;
        public synchronized void inc() { count++; }    // intrinsic lock => atomic + visible
        public synchronized int get() { return count; }
    }

    public static class RaceResult {
        public int threads, increments, expected;
        public int unsafeValue, volatileValue, syncValue;
        public long unsafeMs, volatileMs, syncMs;
    }

    public static RaceResult race(int threads, int increments) throws InterruptedException {
        RaceResult r = new RaceResult();
        r.threads = threads;
        r.increments = increments;
        r.expected = threads * increments;

        Counter unsafe = new UnsafeCounter();
        long t0 = System.nanoTime();
        runThreads(unsafe, threads, increments);
        r.unsafeMs = (System.nanoTime() - t0) / 1_000_000;
        r.unsafeValue = unsafe.get();

        Counter vol = new VolatileCounter();
        t0 = System.nanoTime();
        runThreads(vol, threads, increments);
        r.volatileMs = (System.nanoTime() - t0) / 1_000_000;
        r.volatileValue = vol.get();

        Counter sync = new SyncCounter();
        t0 = System.nanoTime();
        runThreads(sync, threads, increments);
        r.syncMs = (System.nanoTime() - t0) / 1_000_000;
        r.syncValue = sync.get();
        return r;
    }

    private static void runThreads(Counter counter, int threads, int increments) throws InterruptedException {
        List<Thread> list = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            Thread t = new Thread(() -> {
                for (int k = 0; k < increments; k++) counter.inc();
            }, "nutri-lab-worker-" + (i + 1));
            list.add(t);
        }
        for (Thread t : list) t.start();
        for (Thread t : list) t.join();               // wait until every worker is TERMINATED
    }

    // ---------- 2. thread states ----------
    private static class Flag { volatile boolean stop; }

    public static class StateReport {
        /** phase title -> rows of {thread, state, daemon, priority} */
        public final LinkedHashMap<String, List<String[]>> phases = new LinkedHashMap<>();
        public final List<String> trace = Collections.synchronizedList(new ArrayList<>());
    }

    public static StateReport states() throws InterruptedException {
        final StateReport report = new StateReport();
        final Object lock = new Object();
        final Object monitor = new Object();
        final Flag runnerFlag = new Flag();
        final boolean[] released = {false};

        Thread holder = new Thread(() -> {
            synchronized (lock) {
                trace(report, "holds the lock and sleeps 600 ms");
                try { Thread.sleep(600); } catch (InterruptedException e) { return; }
            }
            trace(report, "released the lock");
        }, "nutri-demo-holder");

        Thread blocked = new Thread(() -> {
            trace(report, "wants the lock held by holder");
            synchronized (lock) {                      // cannot enter until holder leaves: BLOCKED
                trace(report, "finally got the lock");
            }
        }, "nutri-demo-blocked");

        Thread waiter = new Thread(() -> {
            synchronized (monitor) {
                trace(report, "calls wait() and releases the monitor");
                while (!released[0]) {
                    try { monitor.wait(); } catch (InterruptedException e) { return; }
                }
                trace(report, "was notified and continues");
            }
        }, "nutri-demo-waiter");

        Thread runner = new Thread(() -> {
            trace(report, "is busy computing (daemon, priority 7)");
            long x = 0;
            while (!runnerFlag.stop) x += 1;           // spinning: RUNNABLE
            trace(report, "stops spinning");
        }, "nutri-demo-runner");
        runner.setDaemon(true);
        runner.setPriority(7);

        List<Thread> all = new ArrayList<>();
        all.add(holder); all.add(blocked); all.add(waiter); all.add(runner);

        report.phases.put("1. Created, start() not called yet", snap(all));

        holder.start();
        Thread.sleep(100);                             // let holder take the lock first
        blocked.start();
        waiter.start();
        runner.start();
        Thread.sleep(250);
        report.phases.put("2. While running", snap(all));

        runnerFlag.stop = true;
        synchronized (monitor) {
            released[0] = true;
            monitor.notifyAll();                       // wake the waiter
        }
        for (Thread t : all) t.join(3000);
        report.phases.put("3. After finishing", snap(all));
        return report;
    }

    private static void trace(StateReport report, String text) {
        report.trace.add(Thread.currentThread().getName() + " " + text);
    }

    private static List<String[]> snap(List<Thread> threads) {
        List<String[]> rows = new ArrayList<>();
        for (Thread t : threads) {
            rows.add(new String[] { t.getName(), t.getState().toString(), String.valueOf(t.isDaemon()),
                String.valueOf(t.getPriority()) });
        }
        return rows;
    }
}
