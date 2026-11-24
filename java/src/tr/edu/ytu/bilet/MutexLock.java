package tr.edu.ytu.bilet;

import java.util.concurrent.locks.ReentrantLock;

/** Gerçek kilit: ReentrantLock sarar. Virtual thread'i taşıyıcıya sabitlemez. */
public final class MutexLock implements SeatLock {

    private final ReentrantLock lock = new ReentrantLock();

    @Override
    public void lock() { lock.lock(); }

    @Override
    public void unlock() { lock.unlock(); }
}
