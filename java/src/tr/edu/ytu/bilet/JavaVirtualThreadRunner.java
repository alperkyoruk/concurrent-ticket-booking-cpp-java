package tr.edu.ytu.bilet;

/** java-vt: her isteğe bir virtual thread. */
public final class JavaVirtualThreadRunner extends ThreadPerRequestRunner {

    public JavaVirtualThreadRunner(ResourceSampler sampler) {
        super(sampler);
    }

    @Override
    protected Thread.Builder threadBuilder() {
        return Thread.ofVirtual();
    }
}
