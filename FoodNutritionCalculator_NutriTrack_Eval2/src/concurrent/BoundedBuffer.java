package concurrent;

import java.util.LinkedList;

/**
 * Generic bounded buffer for the producer-consumer pattern.
 *
 * Correct monitor usage:
 *  - every method that touches the queue is synchronized (the intrinsic lock of this object)
 *  - wait() is always called inside a while loop (a "guarded block") because a thread can wake up
 *    when the condition is still false
 *  - notifyAll() is called after every change so that waiting producers AND consumers re-check
 */
public class BoundedBuffer<T> {
    private final LinkedList<T> queue = new LinkedList<>();
    private final int capacity;

    public BoundedBuffer(int capacity) {
        this.capacity = capacity;
    }

    /** Producer side: waits while the buffer is full. */
    public synchronized void put(T item) throws InterruptedException {
        while (queue.size() == capacity) {
            wait();                       // thread state: WAITING, lock released
        }
        queue.addLast(item);
        notifyAll();                      // wake a consumer that waits for data
    }

    /** Consumer side: waits while the buffer is empty. */
    public synchronized T take() throws InterruptedException {
        while (queue.isEmpty()) {
            wait();
        }
        T item = queue.removeFirst();
        notifyAll();                      // wake a producer that waits for space
        return item;
    }

    public synchronized int size() { return queue.size(); }
    public int getCapacity() { return capacity; }
}
