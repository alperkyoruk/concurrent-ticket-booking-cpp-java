package tr.edu.ytu.bilet;

/**
 * Koltuk kilidi politikası (Strategy). java.util.concurrent.locks.Lock ile
 * karışmasın diye adı SeatLock.
 */
public interface SeatLock {
    void lock();
    void unlock();
}
