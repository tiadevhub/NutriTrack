package concurrent;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** One line of the activity feed. The thread name that produced it is recorded (execution tracing). */
public class ActivityEvent {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** Special marker that tells the consumer thread to stop (the "poison pill"). */
    public static final ActivityEvent STOP = new ActivityEvent("", "", "STOP");

    private final String time;
    private final String threadName;
    private final String message;

    public ActivityEvent(String time, String threadName, String message) {
        this.time = time;
        this.threadName = threadName;
        this.message = message;
    }

    /** Creates an event stamped with the current time and the CURRENT thread's name. */
    public static ActivityEvent now(String message) {
        String shortMessage = message.length() > 190 ? message.substring(0, 190) : message;
        return new ActivityEvent(LocalDateTime.now().format(FORMAT), Thread.currentThread().getName(), shortMessage);
    }

    public String getTime() { return time; }
    public String getThreadName() { return threadName; }
    public String getMessage() { return message; }
}
