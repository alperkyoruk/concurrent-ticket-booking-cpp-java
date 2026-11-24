package tr.edu.ytu.bilet;

import java.util.List;
import java.util.concurrent.CountDownLatch;

/** Eşzamanlılık modeli (Strategy deseni). Hata olursa kodu Metrikler'e yazılır. */
public interface Calistirici {

    void calistir(List<Istek> istekler, Salon salon, Metrikler metrikler) throws InterruptedException;

    /**
     * Tek bir isteği saran görev: önce başlangıç kapısında bekler, sonra isteği
     * çalıştırıp sonucu kaydeder. Istek kapıdan habersizdir.
     */
    static Runnable gorev(Istek istek, Salon salon, Metrikler metrikler, CountDownLatch kapi) {
        return () -> {
            try {
                kapi.await();
                boolean basarili = istek.calistir(salon);
                metrikler.kaydet(istek.tip(), basarili);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (OutOfMemoryError e) {
                metrikler.hataKaydet("bellek_yetersiz");
            }
        };
    }

    /** Thread oluşturma hatasını diğer bellek hatalarından ayırır (SPEC §6 hata sözlüğü). */
    static String hataKodu(OutOfMemoryError e, int olusturulanThread) {
        String mesaj = e.getMessage();
        if (mesaj != null && mesaj.contains("unable to create native thread")) {
            return "thread_olusturulamadi:" + olusturulanThread;
        }
        return "bellek_yetersiz";
    }
}
