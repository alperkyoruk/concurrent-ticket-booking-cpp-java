package tr.edu.ytu.bilet;

public final class IptalIstegi extends Istek {

    public IptalIstegi(int id, int hedefKoltuk, int gecikmeMs) {
        super(id, hedefKoltuk, gecikmeMs);
    }

    @Override
    public boolean calistir(Salon salon) throws InterruptedException {
        gecikmeyiSimuleEt();
        return salon.koltuk(hedefKoltuk()).iptalEtmeyiDene();
    }

    @Override
    public Tip tip() { return Tip.IPTAL; }
}
