package tr.edu.ytu.bilet;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Her isteğe bir thread açan modellerin ortak iskeleti (Template Method).
 * Alt sınıflar yalnızca hangi tür thread açılacağını söyler.
 */
public abstract class ThreadPerRequestRunner implements RequestRunner {

    private final ResourceSampler sampler;

    protected ThreadPerRequestRunner(ResourceSampler sampler) {
        this.sampler = sampler;
    }

    protected abstract Thread.Builder threadBuilder();

    @Override
    public final void run(List<Request> requests, Venue venue, Metrics metrics)
            throws InterruptedException {
        CountDownLatch gate = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>(requests.size());
        Thread.Builder builder = threadBuilder();
        try {
            for (Request request : requests) {
                threads.add(builder.start(RequestRunner.task(request, venue, metrics, gate)));
            }
        } catch (OutOfMemoryError e) {
            metrics.recordError(RequestRunner.errorCode(e, threads.size()));
        } finally {
            try {
                sampler.sample(); // tepe: tüm thread'ler kapıda bekliyor
            } finally {
                gate.countDown(); // ne olursa olsun açılmalı, yoksa join kilitlenir
            }
        }
        for (Thread t : threads) {
            t.join();
        }
    }
}
