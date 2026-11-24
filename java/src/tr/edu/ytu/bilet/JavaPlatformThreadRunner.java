package tr.edu.ytu.bilet;

/** java-pt: her isteğe bir platform (OS) thread'i. Stack boyutu varsayılan bırakılır. */
public final class JavaPlatformThreadRunner extends ThreadPerRequestRunner {

    public JavaPlatformThreadRunner(ResourceSampler sampler) {
        super(sampler);
    }

    @Override
    protected Thread.Builder threadBuilder() {
        return Thread.ofPlatform();
    }
}
