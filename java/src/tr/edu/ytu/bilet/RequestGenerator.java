package tr.edu.ytu.bilet;

import java.util.ArrayList;
import java.util.List;

/** Deterministik iş yükü üretir. C++ tarafıyla birebir aynı diziyi verir (SPEC §5). */
public final class RequestGenerator {

    private RequestGenerator() {}

    public static List<Request> generate(int n, int seatCount, long seed) {
        SplitMix64 rng = new SplitMix64(seed);
        List<Request> requests = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            long r1 = rng.next();
            long r2 = rng.next();
            long r3 = rng.next();
            boolean reservation = Long.remainderUnsigned(r1, 100) < 90;
            int targetSeat = (int) Long.remainderUnsigned(r2, seatCount);
            int delayMs = 20 + (int) Long.remainderUnsigned(r3, 31);
            requests.add(reservation
                    ? new ReservationRequest(i, targetSeat, delayMs)
                    : new CancellationRequest(i, targetSeat, delayMs));
        }
        return requests;
    }

    /** SplitMix64; dilin kendi RNG'si yerine elle yazıldı. long taşması kasıtlı. */
    private static final class SplitMix64 {
        private long state;

        SplitMix64(long seed) { this.state = seed; }

        long next() {
            state += 0x9E3779B97F4A7C15L;
            long z = state;
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            return z ^ (z >>> 31);
        }
    }
}
