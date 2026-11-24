package tr.edu.ytu.bilet;

import java.util.ArrayList;
import java.util.List;

/** Deterministik iş yükü üretir. C++ tarafıyla birebir aynı diziyi verir (SPEC §5). */
public final class IstekUretici {

    private IstekUretici() {}

    public static List<Istek> uret(int n, int k, long seed) {
        SplitMix64 rng = new SplitMix64(seed);
        List<Istek> istekler = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            long r1 = rng.sonraki();
            long r2 = rng.sonraki();
            long r3 = rng.sonraki();
            boolean rezervasyon = Long.remainderUnsigned(r1, 100) < 90;
            int hedefKoltuk = (int) Long.remainderUnsigned(r2, k);
            int gecikmeMs = 20 + (int) Long.remainderUnsigned(r3, 31);
            istekler.add(rezervasyon
                    ? new RezervasyonIstegi(i, hedefKoltuk, gecikmeMs)
                    : new IptalIstegi(i, hedefKoltuk, gecikmeMs));
        }
        return istekler;
    }

    /** SplitMix64; dilin kendi RNG'si yerine elle yazıldı. long taşması kasıtlı. */
    private static final class SplitMix64 {
        private long state;

        SplitMix64(long seed) { this.state = seed; }

        long sonraki() {
            state += 0x9E3779B97F4A7C15L;
            long z = state;
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            return z ^ (z >>> 31);
        }
    }
}
