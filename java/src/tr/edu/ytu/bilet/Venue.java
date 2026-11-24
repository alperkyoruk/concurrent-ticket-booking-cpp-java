package tr.edu.ytu.bilet;

/** K koltuklu etkinlik salonu. Koltuk numaraları 0..K-1. */
public final class Venue {

    private final Seat[] seats;

    public Venue(int seatCount) {
        seats = new Seat[seatCount];
        for (int i = 0; i < seatCount; i++) {
            seats[i] = new Seat(i);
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
