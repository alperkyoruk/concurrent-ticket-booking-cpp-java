package tr.edu.ytu.bilet;

public final class RezervasyonIstegi extends Istek {

    public RezervasyonIstegi(int id, int hedefKoltuk, int gecikmeMs) {
        super(id, hedefKoltuk, gecikmeMs);
    }

    @Override
    public boolean calistir(Salon salon) throws InterruptedException {
        gecikmeyiSimuleEt();
        return salon.koltuk(hedefKoltuk()).satmayiDene();
    }

    @Override
    public Tip tip() { return Tip.REZERVASYON; }
}
