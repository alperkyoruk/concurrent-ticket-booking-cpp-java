package tr.edu.ytu.bilet;

/** Bir kullanıcının salona gönderdiği istek. Alt sınıflar ne yapılacağını belirler. */
public abstract sealed class Istek permits RezervasyonIstegi, IptalIstegi {

    public enum Tip {
        REZERVASYON('R'), IPTAL('I');

        private final char kod;

        Tip(char kod) { this.kod = kod; }

        public char kod() { return kod; }
    }

    private final int id;
    private final int hedefKoltuk;
    private final int gecikmeMs;

    protected Istek(int id, int hedefKoltuk, int gecikmeMs) {
        this.id = id;
        this.hedefKoltuk = hedefKoltuk;
        this.gecikmeMs = gecikmeMs;
    }

    /** İsteği çalıştırır; işlem başarılıysa true döner. */
    public abstract boolean calistir(Salon salon) throws InterruptedException;

    public abstract Tip tip();

    /** Veritabanı gecikmesi: kilit dışında, bloklayan sleep. */
    protected void gecikmeyiSimuleEt() throws InterruptedException {
        Thread.sleep(gecikmeMs);
    }

    public int id() { return id; }
    public int hedefKoltuk() { return hedefKoltuk; }
    public int gecikmeMs() { return gecikmeMs; }
}
