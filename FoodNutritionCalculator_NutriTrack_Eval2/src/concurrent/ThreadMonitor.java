package concurrent;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Reads the live thread table: name, state, daemon flag and priority. Uses streams and lambdas. */
public class ThreadMonitor {

    public static class Info {
        public final String name, state;
        public final boolean daemon;
        public final int priority;
        public Info(Thread t) {
            name = t.getName();
            state = t.getState().toString();
            daemon = t.isDaemon();
            priority = t.getPriority();
        }
    }

    /** Application threads only (main, nutri-*, and the HTTP dispatcher), sorted by name. */
    public static List<Info> snapshot() {
        return Thread.getAllStackTraces().keySet().stream()
            .filter(t -> t.getName().startsWith("nutri-") || t.getName().equals("main")
                      || t.getName().startsWith("HTTP-Dispatcher"))
            .sorted(Comparator.comparing(Thread::getName))
            .map(Info::new)
            .collect(java.util.stream.Collectors.toList());
    }

    public static int totalThreads() { return Thread.getAllStackTraces().size(); }
}
