package tr.edu.ytu.bilet;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** java-pool: sabit boyutlu platform thread havuzu. */
public final class JavaPoolCalistirici implements Calistirici {

    private final KaynakOrnekleyici ornekleyici;
    private final int havuzBoyutu;

    public JavaPoolCalistirici(KaynakOrnekleyici ornekleyici, int havuzBoyutu) {
        this.ornekleyici = ornekleyici;
        this.havuzBoyutu = havuzBoyutu;
    }

    @Override
    public void calistir(List<Istek> istekler, Salon salon, Metrikler metrikler)
            throws InterruptedException {
        // Executors.newFixedThreadPool ile aynı yapılandırma; getPoolSize() için açık yazıldı.
        ThreadPoolExecutor havuz = new ThreadPoolExecutor(havuzBoyutu, havuzBoyutu,
                0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>());
        CountDownLatch kapi = new CountDownLatch(1);
        try {
            for (Istek istek : istekler) {
                havuz.execute(Calistirici.gorev(istek, salon, metrikler, kapi));
            }
        } catch (OutOfMemoryError e) {
            metrikler.hataKaydet(Calistirici.hataKodu(e, havuz.getPoolSize()));
        } finally {
            try {
                ornekleyici.ornekle();
            } finally {
                kapi.countDown(); // kapı açılmadan awaitTermination kilitlenir
            }
        }
        havuz.shutdown();
        havuz.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
    }
}
