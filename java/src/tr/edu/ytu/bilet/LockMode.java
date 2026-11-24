package tr.edu.ytu.bilet;

/** --kilit değerleri. CLI adları Türkçe (SPEC §6). */
public enum LockMode {
    SEAT("koltuk"), GLOBAL("global"), NONE("yok");

    private final String cliName;

    LockMode(String cliName) { this.cliName = cliName; }

    public String cliName() { return cliName; }

    public static LockMode fromCli(String name) {
        for (LockMode m : values()) {
            if (m.cliName.equals(name)) return m;
        }
        throw new IllegalArgumentException("bilinmeyen kilit: " + name);
    }
}
