package tr.edu.ytu.bilet;

/** K koltuklu etkinlik salonu. Koltuk numaraları 0..K-1. */
public final class Salon {

    private final Koltuk[] koltuklar;

    public Salon(int koltukSayisi) {
        koltuklar = new Koltuk[koltukSayisi];
        for (int i = 0; i < koltukSayisi; i++) {
            koltuklar[i] = new Koltuk(i);
        }
    }

    public Koltuk koltuk(int i) {
        return koltuklar[i];
    }

    public int koltukSayisi() {
        return koltuklar.length;
    }

    public long satilmisKoltukSayisi() {
        long sayac = 0;
        for (Koltuk k : koltuklar) {
            if (k.satildiMi()) sayac++;
        }
        return sayac;
    }
}
