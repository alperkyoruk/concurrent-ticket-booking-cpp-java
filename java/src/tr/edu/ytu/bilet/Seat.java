package tr.edu.ytu.bilet;

/** Tek bir koltuk. Kilidi Venue verir: kendi kilidi, paylaşılan kilit ya da hiç. */
public final class Seat {

    private final int number;
    private final SeatLock lock;
    private final int criticalMs;
    private boolean sold; // --kilit yok dışında yalnızca kilit tutulurken değişir

    public Seat(int number, SeatLock lock, int criticalMs) {
        this.number = number;
        this.lock = lock;
        this.criticalMs = criticalMs;
    }

    public boolean tryReserve() throws InterruptedException {
        lock.lock();
        try {
            boolean wasSold = sold;
            simulateCriticalSection();
            if (wasSold) return false;
            sold = true;
            return true;
        } finally {
            lock.unlock();
        }
    }

    public boolean tryCancel() throws InterruptedException {
        lock.lock();
        try {
            boolean wasSold = sold;
            simulateCriticalSection();
            if (!wasSold) return false;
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

    /** Okuma ile yazma arası: veritabanına yazmayı simüle eder (SPEC §3). */
    private void simulateCriticalSection() throws InterruptedException {
        if (criticalMs > 0) Thread.sleep(criticalMs);
    }

    public int number() { return number; }
}
