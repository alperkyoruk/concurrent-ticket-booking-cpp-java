package tr.edu.ytu.bilet;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Her isteğe bir thread açan modellerin ortak iskeleti (Template Method).
 * Alt sınıflar yalnızca hangi tür thread açılacağını söyler.
 */
public abstract class ThreadBasinaIstekCalistirici implements Calistirici {

    private final KaynakOrnekleyici ornekleyici;

    protected ThreadBasinaIstekCalistirici(KaynakOrnekleyici ornekleyici) {
        this.ornekleyici = ornekleyici;
    }

    protected abstract Thread.Builder threadUretici();

    @Override
    public final void calistir(List<Istek> istekler, Salon salon, Metrikler metrikler)
            throws InterruptedException {
        CountDownLatch kapi = new CountDownLatch(1);
        List<Thread> threadler = new ArrayList<>(istekler.size());
        Thread.Builder uretici = threadUretici();
        try {
            for (Istek istek : istekler) {
                threadler.add(uretici.start(Calistirici.gorev(istek, salon, metrikler, kapi)));
            }
        } catch (OutOfMemoryError e) {
            metrikler.hataKaydet(Calistirici.hataKodu(e, threadler.size()));
        } finally {
            try {
                ornekleyici.ornekle(); // tepe: tüm thread'ler kapıda bekliyor
            } finally {
                kapi.countDown();      // ne olursa olsun açılmalı, yoksa join kilitlenir
            }
        }
        for (Thread t : threadler) {
            t.join();
        }
    }
}
