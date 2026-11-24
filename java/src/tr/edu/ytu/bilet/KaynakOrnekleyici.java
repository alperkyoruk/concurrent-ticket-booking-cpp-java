package tr.edu.ytu.bilet;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Ayrı bir platform thread'inde her 20 ms'de /proc/self/status okur ve
 * VmRSS ile Threads alanlarının tepesini tutar. /proc yoksa (macOS) değerler -1 kalır.
 */
public final class KaynakOrnekleyici {

    private static final Path STATUS = Path.of("/proc/self/status");
    private static final long PERIYOT_MS = 20;

    private final boolean destekleniyor = Files.isReadable(STATUS);
    private final AtomicLong tepeRssKb = new AtomicLong(-1);
    private final AtomicLong tepeThread = new AtomicLong(-1);
    private volatile boolean calisiyor;
    private Thread thread;

    public void baslat() {
        if (!destekleniyor) return;
        calisiyor = true;
        thread = Thread.ofPlatform().daemon().name("kaynak-ornekleyici").start(() -> {
            while (calisiyor) {
                ornekle();
                try {
                    Thread.sleep(PERIYOT_MS);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
    }

    /** Tek bir örnek alır. Örnekleyici thread'inden ve Calistirici'den çağrılabilir. */
    public void ornekle() {
        if (!destekleniyor) return;
        for (String satir : oku()) {
            if (satir.startsWith("VmRSS:")) {
                tepeRssKb.accumulateAndGet(sayi(satir), Math::max);
            } else if (satir.startsWith("Threads:")) {
                tepeThread.accumulateAndGet(sayi(satir), Math::max);
            }
        }
    }

    /** Örneklemeyi durdurur, son bir örnek alır ve sonuçları metriklere yazar. */
    public void durdur(Metrikler metrikler) throws InterruptedException {
        if (!destekleniyor) return;
        calisiyor = false;
        thread.interrupt();
        thread.join();
        ornekle();
        long vmHwmKb = -1;
        for (String satir : oku()) {
            if (satir.startsWith("VmHWM:")) vmHwmKb = sayi(satir);
        }
        metrikler.kaynaklariYaz(tepeRssKb.get(), vmHwmKb, tepeThread.get());
    }

    private static List<String> oku() {
        try {
            return Files.readAllLines(STATUS);
        } catch (IOException e) {
            return List.of();
        }
    }

    /** "VmRSS:\t  12345 kB" → 12345 */
    private static long sayi(String satir) {
        String[] parcalar = satir.trim().split("\\s+");
        return Long.parseLong(parcalar[1]);
    }
}
