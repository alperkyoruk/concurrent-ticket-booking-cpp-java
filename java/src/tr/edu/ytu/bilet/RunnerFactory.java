package tr.edu.ytu.bilet;

import java.util.List;

/** Model adından doğru RequestRunner'ı üretir (Factory). Main somut sınıfları bilmez. */
public final class RunnerFactory {

    public static final List<String> MODELS = List.of("java-vt", "java-pt", "java-pool");

    private RunnerFactory() {}

    public static RequestRunner create(String model, int poolSize, ResourceSampler sampler) {
        return switch (model) {
            case "java-vt" -> new JavaVirtualThreadRunner(sampler);
            case "java-pt" -> new JavaPlatformThreadRunner(sampler);
            case "java-pool" -> new JavaPoolRunner(sampler, poolSize);
            default -> throw new IllegalArgumentException("bilinmeyen model: " + model);
        };
    }

    public static boolean usesPool(String model) {
        return model.equals("java-pool");
    }
}
