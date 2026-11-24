package tr.edu.ytu.bilet;

/** Null Object: hiçbir şey yapmaz. Yalnızca kilit deneyindeki --kilit yok için. */
public final class NoOpLock implements SeatLock {

    public static final NoOpLock INSTANCE = new NoOpLock();

    private NoOpLock() {}

    @Override
    public void lock() {}

    @Override
    public void unlock() {}
}
