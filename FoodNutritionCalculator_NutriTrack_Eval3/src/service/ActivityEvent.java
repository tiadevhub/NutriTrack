package service;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
public class ActivityEvent {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final String time, source, message;
    public ActivityEvent(String time, String source, String message) { this.time=time; this.source=source; this.message=message; }
    public static ActivityEvent now(String message) { String m=message.length()>190?message.substring(0,190):message; return new ActivityEvent(LocalDateTime.now().format(FORMAT), "application", m); }
    public String getTime(){return time;} public String getSource(){return source;} public String getMessage(){return message;}
}
