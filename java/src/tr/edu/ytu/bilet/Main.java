package tr.edu.ytu.bilet;

import java.util.List;
import java.util.Locale;

/** Argümanları ayrıştırır, seçilen modeli çalıştırır, doğrular ve tek satır CSV yazar. */
public final class Main {

    private Main() {}

    private record Ayarlar(String model, int istek, int koltuk, int havuz, long seed,
                           boolean bos, int dokum) {}

    public static void main(String[] args) throws InterruptedException {
        Ayarlar a;
        try {
            a = ayristir(args);
        } catch (IllegalArgumentException e) {
            System.err.println("hata: " + e.getMessage());
            System.err.println("kullanim: java -jar bilet.jar --model java-vt|java-pt|java-pool"
                    + " [--istek N] [--koltuk K] [--havuz P] [--seed S] [--bos] [--dokum M]");
            System.exit(2);
            return;
        }

        if (a.bos()) return;

        if (a.dokum() >= 0) {
            dokumYaz(IstekUretici.uret(a.dokum(), a.koltuk(), a.seed()));
            return;
        }

        Salon salon = new Salon(a.koltuk());
        List<Istek> istekler = IstekUretici.uret(a.istek(), a.koltuk(), a.seed());
        Metrikler metrikler = new Metrikler();
        KaynakOrnekleyici ornekleyici = new KaynakOrnekleyici();
        Calistirici calistirici = calistiriciSec(a, ornekleyici);

        ornekleyici.baslat();
        long t0 = System.nanoTime();
        calistirici.calistir(istekler, salon, metrikler);
        long sureNs = System.nanoTime() - t0;
        ornekleyici.durdur(metrikler);

        String hata = metrikler.hata();
        if (hata == null && !dogrula(metrikler, salon, a.istek())) {
            hata = "dogrulama";
        }
        System.out.println(csvSatiri(a, sureNs, metrikler, hata));
    }

    private static Calistirici calistiriciSec(Ayarlar a, KaynakOrnekleyici ornekleyici) {
        return switch (a.model()) {
            case "java-vt" -> new JavaVirtualThreadCalistirici(ornekleyici);
            case "java-pt" -> new JavaPlatformThreadCalistirici(ornekleyici);
            case "java-pool" -> new JavaPoolCalistirici(ornekleyici, a.havuz());
            default -> throw new IllegalStateException(a.model());
        };
    }

    /** SPEC §7 değişmezleri. */
    private static boolean dogrula(Metrikler m, Salon salon, int n) {
        boolean toplamTutuyor = m.tamamlanan() == n;
        boolean koltuklarTutuyor =
                salon.satilmisKoltukSayisi() == m.basariliRezervasyon() - m.basariliIptal();
        return toplamTutuyor && koltuklarTutuyor;
    }

    private static String csvSatiri(Ayarlar a, long sureNs, Metrikler m, String hata) {
        double saniye = sureNs / 1e9;
        double throughput = saniye > 0 ? m.tamamlanan() / saniye : 0;
        int havuz = a.model().equals("java-pool") ? a.havuz() : 0;
        return String.format(Locale.ROOT, "java,%s,%d,%d,%d,%d,%.1f,%s,%s,%d,%d,%d,%s,%s",
                a.model(), a.istek(), a.koltuk(), havuz,
                sureNs / 1_000_000, throughput,
                mb(m.tepeRssKb()), mb(m.vmHwmKb()), m.tepeThread(),
                m.basarili(), m.basarisiz(),
                hata == null ? "OK" : "HATA", hata == null ? "" : hata);
    }

    private static String mb(long kb) {
        return kb < 0 ? "-1" : String.format(Locale.ROOT, "%.1f", kb / 1024.0);
    }

    private static void dokumYaz(List<Istek> istekler) {
        StringBuilder sb = new StringBuilder();
        for (Istek i : istekler) {
            sb.append(i.tip().kod()).append(',')
              .append(i.hedefKoltuk()).append(',')
              .append(i.gecikmeMs()).append('\n');
        }
        System.out.print(sb);
    }

    private static Ayarlar ayristir(String[] args) {
        String model = null;
        int istek = 10_000;
        Integer koltuk = null;
        int havuz = 200;
        long seed = 42;
        boolean bos = false;
        int dokum = -1;

        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--model" -> model = deger(args, ++i);
                case "--istek" -> istek = pozitifTamsayi(args, ++i);
                case "--koltuk" -> koltuk = pozitifTamsayi(args, ++i);
                case "--havuz" -> havuz = pozitifTamsayi(args, ++i);
                case "--seed" -> seed = Long.parseUnsignedLong(deger(args, ++i));
                case "--dokum" -> dokum = pozitifTamsayi(args, ++i);
                case "--bos" -> bos = true;
                default -> throw new IllegalArgumentException("bilinmeyen arguman: " + args[i]);
            }
        }
        if (!bos && dokum < 0) {
            if (model == null) throw new IllegalArgumentException("--model gerekli");
            if (!List.of("java-vt", "java-pt", "java-pool").contains(model)) {
                throw new IllegalArgumentException("bilinmeyen model: " + model);
            }
        }
        int k = koltuk != null ? koltuk : Math.max(1, istek / 2);
        return new Ayarlar(model, istek, k, havuz, seed, bos, dokum);
    }

    private static String deger(String[] args, int i) {
        if (i >= args.length) throw new IllegalArgumentException(args[i - 1] + " icin deger eksik");
        return args[i];
    }

    private static int pozitifTamsayi(String[] args, int i) {
        String s = deger(args, i);
        try {
            int v = Integer.parseInt(s);
            if (v < 1) throw new NumberFormatException();
            return v;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(args[i - 1] + " pozitif tamsayi olmali: " + s);
        }
    }
}
