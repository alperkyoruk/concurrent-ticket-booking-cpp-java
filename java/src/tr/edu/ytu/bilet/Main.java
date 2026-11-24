package tr.edu.ytu.bilet;

import java.util.List;
import java.util.Locale;

/** Argümanları ayrıştırır, seçilen modeli çalıştırır, doğrular ve tek satır CSV yazar. */
public final class Main {

    private Main() {}

    private record Options(String model, int requests, int seats, int poolSize, long seed,
                           LockMode lockMode, int criticalMs, boolean idle, int dump) {}

    public static void main(String[] args) throws InterruptedException {
        Options o;
        try {
            o = parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("hata: " + e.getMessage());
            System.err.println("kullanim: java -jar bilet.jar --model java-vt|java-pt|java-pool"
                    + " [--istek N] [--koltuk K] [--havuz P] [--seed S]"
                    + " [--kilit koltuk|global|yok] [--kritik-ms C] [--bos] [--dokum M]");
            System.exit(2);
            return;
        }

        if (o.idle()) return;

        if (o.dump() >= 0) {
            printDump(RequestGenerator.generate(o.dump(), o.seats(), o.seed()));
            return;
        }

        Venue venue = new Venue(o.seats(), o.lockMode(), o.criticalMs());
        List<Request> requests = RequestGenerator.generate(o.requests(), o.seats(), o.seed());
        Metrics metrics = new Metrics();
        ResourceSampler sampler = new ResourceSampler();
        RequestRunner runner = RunnerFactory.create(o.model(), o.poolSize(), sampler);

        sampler.start();
        long cpu0 = ResourceSampler.processCpuTimeNs();
        long t0 = System.nanoTime();
        runner.run(requests, venue, metrics);
        long durationNs = System.nanoTime() - t0;
        long cpuNs = ResourceSampler.processCpuTimeNs() - cpu0;
        sampler.stop(metrics);

        String error = metrics.error();
        if (error == null && !validate(metrics, venue, o.requests())) {
            error = "dogrulama";
        }
        System.out.println(csvLine(o, durationNs, cpuNs, metrics, error));
    }

    /** SPEC §7 değişmezleri. */
    private static boolean validate(Metrics m, Venue venue, int n) {
        boolean totalsMatch = m.completed() == n;
        boolean seatsMatch =
                venue.soldSeatCount() == m.successfulReservations() - m.successfulCancellations();
        return totalsMatch && seatsMatch;
    }

    private static String csvLine(Options o, long durationNs, long cpuNs, Metrics m, String error) {
        double seconds = durationNs / 1e9;
        double throughput = seconds > 0 ? m.completed() / seconds : 0;
        int poolSize = RunnerFactory.usesPool(o.model()) ? o.poolSize() : 0;
        return String.format(Locale.ROOT,
                "java,%s,%d,%d,%d,%s,%d,%d,%.1f,%d,%s,%s,%d,%d,%d,%s,%s",
                o.model(), o.requests(), o.seats(), poolSize,
                o.lockMode().cliName(), o.criticalMs(),
                durationNs / 1_000_000, throughput, cpuNs / 1_000_000,
                mb(m.peakRssKb()), mb(m.vmHwmKb()), m.peakThreads(),
                m.successful(), m.failed(),
                error == null ? "OK" : "HATA", error == null ? "" : error);
    }

    private static String mb(long kb) {
        return kb < 0 ? "-1" : String.format(Locale.ROOT, "%.1f", kb / 1024.0);
    }

    private static void printDump(List<Request> requests) {
        StringBuilder sb = new StringBuilder();
        for (Request r : requests) {
            sb.append(r.type().code()).append(',')
              .append(r.targetSeat()).append(',')
              .append(r.delayMs()).append('\n');
        }
        System.out.print(sb);
    }

    private static Options parse(String[] args) {
        String model = null;
        int requests = 10_000;
        Integer seats = null;
        int poolSize = 200;
        long seed = 42;
        LockMode lockMode = LockMode.SEAT;
        int criticalMs = 0;
        boolean idle = false;
        int dump = -1;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--model" -> model = value(args, ++i);
                case "--istek" -> requests = positiveInt(args, ++i);
                case "--koltuk" -> seats = positiveInt(args, ++i);
                case "--havuz" -> poolSize = positiveInt(args, ++i);
                case "--seed" -> seed = Long.parseUnsignedLong(value(args, ++i));
                case "--kilit" -> lockMode = LockMode.fromCli(value(args, ++i));
                case "--kritik-ms" -> criticalMs = nonNegativeInt(args, ++i);
                case "--dokum" -> dump = positiveInt(args, ++i);
                case "--bos" -> idle = true;
                default -> throw new IllegalArgumentException("bilinmeyen arguman: " + args[i]);
            }
        }
        if (!idle && dump < 0) {
            if (model == null) throw new IllegalArgumentException("--model gerekli");
            if (!RunnerFactory.MODELS.contains(model)) {
                throw new IllegalArgumentException("bilinmeyen model: " + model);
            }
        }
        int k = seats != null ? seats : Math.max(1, requests / 2);
        return new Options(model, requests, k, poolSize, seed, lockMode, criticalMs, idle, dump);
    }

    private static String value(String[] args, int i) {
        if (i >= args.length) throw new IllegalArgumentException(args[i - 1] + " icin deger eksik");
        return args[i];
    }

    private static int positiveInt(String[] args, int i) {
        int v = nonNegativeInt(args, i);
        if (v < 1) throw new IllegalArgumentException(args[i - 1] + " pozitif tamsayi olmali: " + v);
        return v;
    }

    private static int nonNegativeInt(String[] args, int i) {
        String s = value(args, i);
        try {
            int v = Integer.parseInt(s);
            if (v < 0) throw new NumberFormatException();
            return v;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(args[i - 1] + " gecersiz tamsayi: " + s);
        }
    }
}
