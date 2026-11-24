package tr.edu.ytu.bilet;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** java-pool: sabit boyutlu platform thread havuzu. */
public final class JavaPoolRunner implements RequestRunner {

    private final ResourceSampler sampler;
    private final int poolSize;

    public JavaPoolRunner(ResourceSampler sampler, int poolSize) {
        this.sampler = sampler;
        this.poolSize = poolSize;
    }

    @Override
    public void run(List<Request> requests, Venue venue, Metrics metrics)
            throws InterruptedException {
        // Executors.newFixedThreadPool ile aynı yapılandırma; getPoolSize() için açık yazıldı.
        ThreadPoolExecutor pool = new ThreadPoolExecutor(poolSize, poolSize,
                0L, TimeUnit.MILLISECONDS, new LinkedBlockingQueue<>());
        CountDownLatch gate = new CountDownLatch(1);
        try {
            for (Request request : requests) {
                pool.execute(RequestRunner.task(request, venue, metrics, gate));
            }
        } catch (OutOfMemoryError e) {
            metrics.recordError(RequestRunner.errorCode(e, pool.getPoolSize()));
        } finally {
            try {
                sampler.sample();
            } finally {
                gate.countDown(); // kapı açılmadan awaitTermination kilitlenir
            }
        }
        pool.shutdown();
        pool.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS);
    }
}
