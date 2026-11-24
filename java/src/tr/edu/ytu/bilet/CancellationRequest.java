package tr.edu.ytu.bilet;

public final class CancellationRequest extends Request {

    public CancellationRequest(int id, int targetSeat, int delayMs) {
        super(id, targetSeat, delayMs);
    }

    @Override
    public boolean execute(Venue venue) throws InterruptedException {
        simulateDbLatency();
        return venue.seat(targetSeat()).tryCancel();
    }

    @Override
    public Type type() { return Type.CANCELLATION; }
}
