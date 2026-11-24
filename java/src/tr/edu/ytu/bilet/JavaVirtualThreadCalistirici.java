package tr.edu.ytu.bilet;

/** java-vt: her isteğe bir virtual thread. */
public final class JavaVirtualThreadCalistirici extends ThreadBasinaIstekCalistirici {

    public JavaVirtualThreadCalistirici(KaynakOrnekleyici ornekleyici) {
        super(ornekleyici);
    }

    @Override
    protected Thread.Builder threadUretici() {
        return Thread.ofVirtual();
    }
}
