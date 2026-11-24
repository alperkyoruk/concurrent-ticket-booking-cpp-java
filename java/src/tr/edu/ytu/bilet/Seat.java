package tr.edu.ytu.bilet;

import java.util.concurrent.locks.ReentrantLock;

/** Tek bir koltuk. Her koltuğun kendi kilidi var (global kilit yok). */
public final class Seat {

    private final int number;
    private final ReentrantLock lock = new ReentrantLock();
    private boolean sold; // yalnızca kilit tutulurken değişir

    public Seat(int number) {
        this.number = number;
    }

    public boolean tryReserve() {
        lock.lock();
        try {
            if (sold) return false;
            sold = true;
            return true;
        } finally {
            lock.unlock();
        }
    }

    public boolean tryCancel() {
        lock.lock();
        try {
            if (!sold) return false;
            sold = false;
            return true;
        } finally {
            lock.unlock();
        }
    }

    public boolean isSold() {
        lock.lock();
        try {
            return sold;
        } finally {
            lock.unlock();
        }
    }

    public int number() { return number; }
}
