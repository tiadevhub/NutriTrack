package concurrent;

import java.util.concurrent.Executor;

/** Gives every HTTP request its own named thread (nutri-req-1, nutri-req-2 ...) so requests really run concurrently. */
public class RequestExecutor implements Executor {
    private int count = 0;

    public void execute(Runnable task) {
        int number;
        synchronized (this) {
            number = ++count;
        }
        Thread t = new Thread(task, "nutri-req-" + number);
        t.start();
    }

    public synchronized int getCount() { return count; }
}
