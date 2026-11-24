package tr.edu.ytu.bilet;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** Koşu sonuçları. Sayaçlar istek thread'lerinden eşzamanlı yazılır. */
public final class Metrikler {

    private final AtomicLong basariliRezervasyon = new AtomicLong();
    private final AtomicLong basariliIptal = new AtomicLong();
    private final AtomicLong basarisiz = new AtomicLong();
    private final AtomicReference<String> hata = new AtomicReference<>();

    private long tepeRssKb = -1;
    private long vmHwmKb = -1;
    private long tepeThread = -1;

    public void kaydet(Istek.Tip tip, boolean basarili) {
        if (!basarili) {
            basarisiz.incrementAndGet();
        } else if (tip == Istek.Tip.REZERVASYON) {
            basariliRezervasyon.incrementAndGet();
        } else {
            basariliIptal.incrementAndGet();
        }
    }

    /** İlk yazılan hata kodu kazanır. */
    public void hataKaydet(String kod) {
        hata.compareAndSet(null, kod);
    }

    public void kaynaklariYaz(long tepeRssKb, long vmHwmKb, long tepeThread) {
        this.tepeRssKb = tepeRssKb;
        this.vmHwmKb = vmHwmKb;
        this.tepeThread = tepeThread;
    }

    public long basariliRezervasyon() { return basariliRezervasyon.get(); }
    public long basariliIptal() { return basariliIptal.get(); }
    public long basarili() { return basariliRezervasyon() + basariliIptal(); }
    public long basarisiz() { return basarisiz.get(); }
    public long tamamlanan() { return basarili() + basarisiz(); }
    public String hata() { return hata.get(); }
    public long tepeRssKb() { return tepeRssKb; }
    public long vmHwmKb() { return vmHwmKb; }
    public long tepeThread() { return tepeThread; }
}
