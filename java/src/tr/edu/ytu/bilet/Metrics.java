package tr.edu.ytu.bilet;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Koşu sonuçları. Sayaçlar istek thread'lerinden eşzamanlı yazılır. */
public final class Metrics {

    private final AtomicLong successfulReservations = new AtomicLong();
    private final AtomicLong successfulCancellations = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final AtomicReference<String> error = new AtomicReference<>();

    private long peakRssKb = -1;
    private long vmHwmKb = -1;
    private long peakThreads = -1;

    public void record(Request.Type type, boolean success) {
        if (!success) {
            failed.incrementAndGet();
        } else if (type == Request.Type.RESERVATION) {
            successfulReservations.incrementAndGet();
        } else {
            successfulCancellations.incrementAndGet();
        }
    }

    /** İlk yazılan hata kodu kazanır. */
    public void recordError(String code) {
        error.compareAndSet(null, code);
    }

    public void setResources(long peakRssKb, long vmHwmKb, long peakThreads) {
        this.peakRssKb = peakRssKb;
        this.vmHwmKb = vmHwmKb;
        this.peakThreads = peakThreads;
    }

    public long successfulReservations() { return successfulReservations.get(); }
    public long successfulCancellations() { return successfulCancellations.get(); }
    public long successful() { return successfulReservations() + successfulCancellations(); }
    public long failed() { return failed.get(); }
    public long completed() { return successful() + failed(); }
    public String error() { return error.get(); }
    public long peakRssKb() { return peakRssKb; }
    public long vmHwmKb() { return vmHwmKb; }
    public long peakThreads() { return peakThreads; }
}
