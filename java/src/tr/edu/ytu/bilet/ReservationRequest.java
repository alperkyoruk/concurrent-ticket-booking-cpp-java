package tr.edu.ytu.bilet;

public final class ReservationRequest extends Request {

    public ReservationRequest(int id, int targetSeat, int delayMs) {
        super(id, targetSeat, delayMs);
    }

    @Override
    public boolean execute(Venue venue) throws InterruptedException {
        simulateDbLatency();
        return venue.seat(targetSeat()).tryReserve();
    }

    @Override
    public Type type() { return Type.RESERVATION; }
}
