package tr.edu.ytu.bilet;

/** K koltuklu etkinlik salonu. Koltuk numaraları 0..K-1. Kilit düzenini burada kurar. */
public final class Venue {

    private final Seat[] seats;

    public Venue(int seatCount, LockMode lockMode, int criticalMs) {
        seats = new Seat[seatCount];
        SeatLock shared = switch (lockMode) {
            case SEAT -> null;                 // her koltuğa ayrı kilit
            case GLOBAL -> new MutexLock();    // tüm salon tek kilit
            case NONE -> NoOpLock.INSTANCE;    // kilitsiz
        };
        for (int i = 0; i < seatCount; i++) {
            SeatLock lock = shared != null ? shared : new MutexLock();
            seats[i] = new Seat(i, lock, criticalMs);
        }
    }

    public Seat seat(int i) {
        return seats[i];
    }

    public int seatCount() {
        return seats.length;
    }

    public long soldSeatCount() {
        long count = 0;
        for (Seat s : seats) {
            if (s.isSold()) count++;
        }
        return count;
    }
}
