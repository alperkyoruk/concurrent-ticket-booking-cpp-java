package tr.edu.ytu.bilet;

/** java-pt: her isteğe bir platform (OS) thread'i. Stack boyutu varsayılan bırakılır. */
public final class JavaPlatformThreadCalistirici extends ThreadBasinaIstekCalistirici {

    public JavaPlatformThreadCalistirici(KaynakOrnekleyici ornekleyici) {
        super(ornekleyici);
    }

    @Override
    protected Thread.Builder threadUretici() {
        return Thread.ofPlatform();
    }
}
