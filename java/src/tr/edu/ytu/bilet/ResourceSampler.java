package tr.edu.ytu.bilet;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Ayrı bir platform thread'inde her 20 ms'de /proc/self/status okur ve
 * VmRSS ile Threads alanlarının tepesini tutar. /proc yoksa (macOS) değerler -1 kalır.
 */
public final class ResourceSampler {

    private static final Path STATUS = Path.of("/proc/self/status");
    private static final long PERIOD_MS = 20;

    private final boolean supported = Files.isReadable(STATUS);
    private final AtomicLong peakRssKb = new AtomicLong(-1);
    private final AtomicLong peakThreads = new AtomicLong(-1);
    private volatile boolean running;
    private Thread thread;

    public void start() {
        if (!supported) return;
        running = true;
        thread = Thread.ofPlatform().daemon().name("resource-sampler").start(() -> {
            while (running) {
                sample();
                try {
                    Thread.sleep(PERIOD_MS);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
    }

    /** Tek bir örnek alır. Örnekleyici thread'inden ve RequestRunner'dan çağrılabilir. */
    public void sample() {
        if (!supported) return;
        for (String line : readStatus()) {
            if (line.startsWith("VmRSS:")) {
                peakRssKb.accumulateAndGet(parseValue(line), Math::max);
            } else if (line.startsWith("Threads:")) {
                peakThreads.accumulateAndGet(parseValue(line), Math::max);
            }
        }
    }

    /** Örneklemeyi durdurur, son bir örnek alır ve sonuçları metriklere yazar. */
    public void stop(Metrics metrics) throws InterruptedException {
        if (!supported) return;
        running = false;
        thread.interrupt();
        thread.join();
        sample();
        long vmHwmKb = -1;
        for (String line : readStatus()) {
            if (line.startsWith("VmHWM:")) vmHwmKb = parseValue(line);
        }
        metrics.setResources(peakRssKb.get(), vmHwmKb, peakThreads.get());
    }

    /**
     * Sürecin toplam CPU zamanı (user + sys, tüm thread'ler, GC/JIT dahil), ns.
     * macOS'ta da çalışır. Main bunu sure_ms ile aynı pencerede fark olarak ölçer.
     */
    public static long processCpuTimeNs() {
        var os = (com.sun.management.OperatingSystemMXBean)
                ManagementFactory.getOperatingSystemMXBean();
        return os.getProcessCpuTime();
    }

    private static List<String> readStatus() {
        try {
            return Files.readAllLines(STATUS);
        } catch (IOException e) {
            return List.of();
        }
    }

    /** "VmRSS:\t  12345 kB" → 12345 */
    private static long parseValue(String line) {
        String[] parts = line.trim().split("\\s+");
        return Long.parseLong(parts[1]);
    }
}
