package tr.edu.ytu.bilet;

/** Bir kullanıcının salona gönderdiği istek. Alt sınıflar ne yapılacağını belirler. */
public abstract sealed class Request permits ReservationRequest, CancellationRequest {

    public enum Type {
        RESERVATION('R'), CANCELLATION('I');

        private final char code;

        Type(char code) { this.code = code; }

        public char code() { return code; }
    }

    private final int id;
    private final int targetSeat;
    private final int delayMs;

    protected Request(int id, int targetSeat, int delayMs) {
        this.id = id;
        this.targetSeat = targetSeat;
        this.delayMs = delayMs;
    }

    /** İsteği çalıştırır; işlem başarılıysa true döner. */
    public abstract boolean execute(Venue venue) throws InterruptedException;

    public abstract Type type();

    /** Veritabanı gecikmesi: kilit dışında, bloklayan sleep. */
    protected void simulateDbLatency() throws InterruptedException {
        Thread.sleep(delayMs);
    }

    public int id() { return id; }
    public int targetSeat() { return targetSeat; }
    public int delayMs() { return delayMs; }
}
