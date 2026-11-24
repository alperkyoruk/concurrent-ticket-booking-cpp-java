package tr.edu.ytu.bilet;

import java.util.List;
import java.util.concurrent.CountDownLatch;

/** Eşzamanlılık modeli (Strategy deseni). Hata olursa kodu Metrics'e yazılır. */
public interface RequestRunner {

    void run(List<Request> requests, Venue venue, Metrics metrics) throws InterruptedException;

    /**
     * Tek bir isteği saran görev: önce başlangıç kapısında bekler, sonra isteği
     * çalıştırıp sonucu kaydeder. Request kapıdan habersizdir.
     */
    static Runnable task(Request request, Venue venue, Metrics metrics, CountDownLatch gate) {
        return () -> {
            try {
                gate.await();
                boolean success = request.execute(venue);
                metrics.record(request.type(), success);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (OutOfMemoryError e) {
                metrics.recordError("bellek_yetersiz");
            }
        };
    }

    /** Thread oluşturma hatasını diğer bellek hatalarından ayırır (SPEC §6 hata sözlüğü). */
    static String errorCode(OutOfMemoryError e, int threadsCreated) {
        String message = e.getMessage();
        if (message != null && message.contains("unable to create native thread")) {
            return "thread_olusturulamadi:" + threadsCreated;
        }
        return "bellek_yetersiz";
    }
}
