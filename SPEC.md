# Eşzamanlı Bilet Rezervasyon Sistemi Simülasyonu — C++ vs Java

MTM 4661 Nesneye Yönelik İleri Programlama dersi grup ödevi. Bu dosya, aynı uygulamanın **C++** ve **Java** ile birebir aynı mantıkta yazılması için spesifikasyondur. İki implementasyon da bu dosyaya göre yazılır; bir dilde yapılan her davranış kararı diğerinde de aynı olmalıdır.

## 1. Amaç

Binlerce kullanıcının aynı anda bilet almaya çalıştığı bir etkinlik salonunu simüle etmek ve şu eşzamanlılık modellerini **ölçeklenebilirlik, süre, bellek ve thread sayısı** açısından karşılaştırmak:

| Kod | Dil | Model |
|---|---|---|
| `java-vt` | Java | Virtual threads (her isteğe bir virtual thread) |
| `java-pt` | Java | Platform thread (her isteğe bir OS thread'i) |
| `java-pool` | Java | Sabit boyutlu platform thread pool |
| `cpp-thread` | C++ | `std::thread` (her isteğe bir OS thread'i) |
| `cpp-pool` | C++ | Sabit boyutlu thread pool (kendi yazdığımız) |

`java-pt` varyantı bilinçli olarak var: Kazancın "Java"dan değil "virtual threads"ten geldiğini göstermek için.

## 2. Ortam

- İşletim sistemi: **Ölçümler ayrı bir Linux makinede yapılır.** Bellek/thread ölçümü `/proc/self/status` üzerinden yapılır.
- Geliştirme macOS'ta yapılabilir. `/proc` yoksa örnekleyici çökmez, ilgili CSV alanlarına `-1` yazar. macOS'un süreç başına thread limiti Linux'tan çok düşüktür. Bu yüzden `cpp-thread` ve `java-pt` Mac'te `N=10000` gibi küçük değerlerde bile `durum=HATA` verebilir. Bu bir hata değildir; resmî sonuçlar Linux'tan alınır.
- Java: **JDK 25 LTS**. JDK 24 öncesinde `synchronized` virtual thread'i taşıyıcıya sabitliyordu (pinning). Yine de kilitlerde `synchronized` değil **`ReentrantLock`** kullanılacak.
- C++: **C++20**, `g++` 13+ veya `clang++` 17+, `-O2`. Harici kütüphane yok (Boost vb. kullanılmayacak), sadece standart kütüphane + POSIX.
- Build araçları minimum tutulacak. Java için Maven/Gradle **yok**, düz `javac` + `jar` kullanılacak. C++ için tek bir `Makefile`. Amaç, derleme süresi ölçümünün temiz olması.

## 3. Senaryo (dilden bağımsız algoritma)

1. `K` koltuklu bir `Salon` oluşturulur. Koltuk numaraları `0..K-1`.
2. `N` adet istek üretilir. İsteklerin `%90`'ı `RezervasyonIstegi`, `%10`'u `IptalIstegi`. Her isteğin hedef koltuğu ve gecikmesi deterministik RNG'den gelir (bkz. §5).
3. Tüm istekler seçilen modelle **eşzamanlı** çalıştırılır. Her istek:
   1. **Başlangıç kapısında bekler.** Tek, paylaşılan bir kapı vardır (Java: `CountDownLatch(1)`, C++: `std::latch(1)`). Ana thread, **tüm** görevler oluşturulduktan ya da havuza gönderildikten sonra kapıyı bir kez açar. Böylece "binlerce kullanıcı aynı anda" senaryosu gerçekten oluşur: thread-per-request modellerinde N thread'in hepsi aynı anda canlıdır, canlı thread sayısı thread oluşturma hızına bağlı kalmaz. Kapı **beş modelin hepsine aynı şekilde** uygulanır. Pool modellerinde ilk `P` görev işçileri kapıda tutar, kalanlar kuyrukta bekler.
   2. **Veritabanı gecikmesini simüle eder:** `20–50 ms` arası uyur (bloklayan sleep). Bu adım kilit **dışında** yapılır.
   3. Hedef koltuğun kilidini alır.
   4. `RezervasyonIstegi` için koltuk boşsa satar, değilse başarısız sayılır. `IptalIstegi` için koltuk satılmışsa boşaltır, değilse başarısız sayılır.
   5. Kilidi bırakır, sonucu sayaçlara atomik olarak yazar.
4. Tüm istekler bitince doğrulama yapılır (bkz. §7), sonra metrikler yazdırılır.

Kilit granülaritesi: **koltuk başına bir kilit**. Global kilit kullanılmayacak.

## 4. Sınıf tasarımı (her iki dilde aynı isimler)

```
Istek (soyut)
 ├─ id, hedefKoltuk, gecikmeMs
 ├─ calistir(Salon&) -> bool        [soyut / pure virtual]
 ├─ tip() -> Tip                    [soyut] Tip = { REZERVASYON('R'), IPTAL('I') }
 │    --dokum çıktısı ve doğru sayacın seçimi için kullanılır.
 ├─ RezervasyonIstegi
 └─ IptalIstegi

Koltuk
 ├─ numara, satildi (bool), kilit (ReentrantLock / std::mutex)
 ├─ satmayiDene() -> bool
 └─ iptalEtmeyiDene() -> bool

Salon
 └─ koltuklar (Java: Koltuk[], C++: std::vector<Koltuk>), koltuk(i)

IstekUretici
 └─ uret(N, K, seed) -> liste      (deterministik, §5)

Calistirici (arayüz / soyut sınıf)          ← Strategy deseni
 ├─ calistir(istekler, salon, Metrikler&)
 │    Başlangıç kapısı burada yönetilir: görev sarmalayıcısı önce kapıda
 │    bekler, sonra istek.calistir(salon) çağırır. Istek kapıyı bilmez.
 │    KaynakOrnekleyici yapıcıdan (constructor) verilir. calistir bir şey
 │    döndürmez; hata olursa kodu Metrikler'e yazılır (bkz. §7).
 │    Akış: try { tüm görevleri oluştur/gönder }
 │          catch (thread/bellek hatası) { hata kodunu kaydet }
 │          finally { try { ornekle() } finally { kapıyı aç } }
 │          → sonra join / awaitTermination.
 │    Kapı iç içe finally ile açılır: ornekle() hata fırlatsa bile açılmalı.
 ├─ ThreadBasinaIstekCalistirici   (yalnızca Java, soyut; Template Method)
 │    java-vt ve java-pt aynı iskeleti paylaşır, alt sınıflar sadece
 │    Thread.Builder seçer. C++'ta thread-per-request modeli tek olduğu
 │    için karşılığı yoktur.
 │   ├─ JavaVirtualThreadCalistirici   (java-vt)
 │   └─ JavaPlatformThreadCalistirici  (java-pt)
 ├─ JavaPoolCalistirici            (java-pool)
 ├─ CppThreadCalistirici           (cpp-thread)
 └─ CppPoolCalistirici             (cpp-pool)

Metrikler
 ├─ basariliRezervasyon, basariliIptal, basarisiz (atomik sayaçlar)
 ├─ hata: §6'daki hata kodu, yoksa boş. İlk yazılan kazanır (CAS).
 │  Doluysa Main doğrulamayı atlar ve durum=HATA yazar.
 └─ tepeRssKb, vmHwmKb, tepeThread (örnekleyiciden)

KaynakOrnekleyici
 ├─ ayrı bir thread'de her 20 ms'de /proc/self/status okur:
 │  VmRSS ve Threads alanlarının maksimumunu tutar; bitişte VmHWM'yi de okur.
 ├─ ornekle(): Calistirici kapıyı açmadan hemen önce bunu bir kez çağırır.
 │  Thread tepesi bu andadır; küçük N'de 20 ms'lik periyodun tepeyi
 │  kaçırmasını önler.
 └─ /proc/self/status yoksa (macOS) tüm değerler -1 kalır.

Main
 └─ argüman ayrıştırma, çalıştırma, doğrulama, CSV çıktısı
```

Kodlama kuralları:
- C++: `Istek` hiyerarşisi `std::unique_ptr<Istek>` ile tutulacak. Ham `new/delete` yok, RAII kullanılacak. Sanal yıkıcı zorunlu.
- C++ `Koltuk` taşınamaz (mutex içerir). `vector<Koltuk>`'u `K` boyutla bir kerede oluşturun veya `unique_ptr<Koltuk[]>` kullanın.
- Java: `Istek` `abstract class`, `Calistirici` `interface`. Kayıt tipleri için uygun yerde `record` kullanılabilir.
- Her iki dilde de idiomatik, okunabilir kod. Rapora kod parçası konacağı için sınıflar kısa ve net olmalı.

## 5. Deterministik iş yükü (iki dilde birebir aynı)

İki implementasyon aynı istek dizisini üretmeli. Bunun için **SplitMix64** iki dilde de elle yazılacak (dilin kendi RNG'si kullanılmayacak):

```
state += 0x9E3779B97F4A7C15
z = state
z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9
z = (z ^ (z >>> 27)) * 0x94D049BB133111EB
return z ^ (z >>> 31)
```

Tek bir RNG akışı vardır: `state` başlangıçta `seed` değerine eşitlenir (seed varsayılan `42`). İstekler `i = 0..N-1` sırasıyla üretilir. Her istek için bu akıştan sırayla üç değer çekilir ve `state` bir sonraki isteğe devreder; istek başına yeniden seed atılmaz. `i`'nci istek için:
- `id = i`
- `tip = (r1 % 100) < 90 ? Rezervasyon : Iptal`
- `hedefKoltuk = r2 % K`
- `gecikmeMs = 20 + (r3 % 31)`

Java'da `>>>` ve `long` taşması, C++'ta `uint64_t` kullanılmalı. Mod alırken Java'da `Long.remainderUnsigned` kullanılmalı.

`--dokum M` çıktı biçimi, satır başına bir istek, boşluksuz: `R,1234,37` (`R` = Rezervasyon, `I` = Iptal). İki dilin çıktısı byte byte aynı olmalı; kabul testi düz bir `diff`'tir.

## 6. Komut satırı arayüzü (iki dilde aynı)

```
java -Xms512m -Xmx4g -Xlog:disable -Xlog:all=warning:stderr -jar bilet.jar \
                     --model java-vt   --istek 10000 --koltuk 5000 --havuz 200 --seed 42
./bilet              --model cpp-pool  --istek 10000 --koltuk 5000 --havuz 200 --seed 42
```

**`-Xlog:disable -Xlog:all=warning:stderr` zorunludur.** HotSpot, thread oluşturamadığında (`pthread_create failed (EAGAIN)`) uyarılarını varsayılan olarak **stdout'a** yazar; bu da tek satırlık CSV'yi bozar. Bayrak bu uyarıları stderr'e yönlendirir. Program içinden düzeltilemez, `bench.sh` ve README bu komutu kullanmalı.

- `--istek N`: istek sayısı. Varsayılan 10000.
- `--koltuk K`: koltuk sayısı. Varsayılan `max(1, N/2)` (`N=1`'de sıfıra bölmeyi önler).
- `--havuz P`: pool varyantlarında thread sayısı. Varsayılan 200. Diğer varyantlarda yok sayılır ve CSV'nin `havuz` alanına `0` yazılır.
- `--seed S`: varsayılan 42. İşaretsiz 64-bit olarak okunur (Java: `Long.parseUnsignedLong`, C++: `std::stoull`).
- `--bos`: hiç istek çalıştırmadan çık; stdout'a hiçbir şey yazmaz. Başlangıç süresi ve boştaki bellek ölçümü için.
- `--dokum M`: ilk `M` isteğin `tip,hedefKoltuk,gecikmeMs` değerlerini satır satır yazdırıp çık. İki dilin aynı iş yükünü ürettiğini doğrulamak için. Tam olarak `M` istek üretilir; `K`, `--koltuk` verildiyse odur, verilmediyse `--istek`'ten gelen varsayılandır.
- `--istek`, `--koltuk`, `--havuz`, `--dokum` pozitif tamsayı olmalı. Geçersiz/eksik argüman, bilinmeyen bayrak veya bilinmeyen `--model`: stderr'e mesaj ve kullanım satırı, **çıkış kodu 2**. Her dil yalnızca kendi modellerini kabul eder (`java-*` / `cpp-*`).

Çıktı: stdout'a **tek satır CSV** (başlıksız):

```
dil,model,istek,koltuk,havuz,sure_ms,throughput_rps,tepe_rss_mb,vm_hwm_mb,tepe_thread,basarili,basarisiz,durum,hata
```

- `dil`: `java` veya `cpp`.
- `sure_ms`: sadece istekleri çalıştırma süresi. İstek üretimi ve doğrulama hariçtir; monoton saat kullanılır (`System.nanoTime` / `std::chrono::steady_clock`). **Saat, ilk thread/görev oluşturulmadan hemen önce başlar ve son görev bitip tüm thread'ler join edilince durur.** Yani thread oluşturma maliyeti süreye dahildir. Bu bilinçli bir seçim: saat kapı açıldığında başlasaydı thread-per-request modellerinin hepsi ~50 ms ölçülür, oluşturma maliyeti görünmezdi. Tamsayı.
- `throughput_rps`: `(basarili + basarisiz) / saniye`, yani saniyede tamamlanan istek. Süre yuvarlanmış `sure_ms`'den değil **nanosaniyelik ham süreden** hesaplanır (küçük N'de yuvarlama hatası olmasın); süre 0 ise `0`. Bir ondalık.
- `tepe_rss_mb`, `vm_hwm_mb`: KB / 1024, bir ondalık. `/proc` yoksa `-1`.
- `tepe_thread`: tamsayı. `/proc` yoksa `-1`.
- Ondalık ayracı her iki dilde de `.` (locale'den bağımsız).
- `durum`: `OK` veya `HATA`.
- `hata`: `OK` satırında boş. Virgül içeremez; sabit sözlükten biri kullanılır:
  - `thread_olusturulamadi:<k>`: `k` = başarıyla başlatılabilen thread sayısı
  - `bellek_yetersiz`: thread oluşturma dışındaki `OutOfMemoryError` / `std::bad_alloc`
  - `dogrulama`: §7 değişmezleri sağlanmadı
  - `timeout`: bu satırı program değil `bench.sh` yazar (bkz. §8)
- `HATA` satırında ölçülebilen alanlar o ana kadarki değerlerle doldurulur. `sure_ms`, tüm oluşturulan thread'lerin join edildiği ana kadardır; `basarili`/`basarisiz` tamamlanan isteklerdir. `timeout` satırında ölçüm alanları boş bırakılır.

## 7. Hata ve doğrulama davranışı

- **Kaynak sınırı:** Başlangıç kapısı yüzünden N thread aynı anda canlıdır. `cpp-thread` ve `java-pt` büyük `N`'de thread oluşturamayabilir (`std::system_error` / `OutOfMemoryError: unable to create native thread`). Bu bir **sonuçtur, hata değil**. Program şu sırayla davranmalı:
  1. Hatayı yakala.
  2. **Kapıyı aç.** Açılmazsa oluşturulmuş thread'ler sonsuza kadar bekler ve join kilitlenir.
  3. O ana kadar oluşturulan thread'leri join et.
  4. `durum=HATA, hata=thread_olusturulamadi:<k>` satırını yaz.
  5. **0 çıkış koduyla** bit.

  C++'ta `try` bloğu oluşturma döngüsünün tamamını sarmalı ve `std::thread`'ler yakalama bloğu dışındaki bir `vector`'da tutulmalı. Join edilmemiş bir `std::thread`'in yıkıcısı `std::terminate` çağırır.

  Thread stack boyutu **değiştirilmeyecek** (varsayılan davranış ölçülüyor).
- **Bellek sınırı:** Kapı nedeniyle `java-vt` `N=1M`'da 1M park etmiş virtual thread'i aynı anda tutar. macOS'ta (JDK 25, arm64) `-Xmx4g` ile sığdı: 9,6 sn, tepe RSS ~1,37 GB. Linux'ta henüz **doğrulanmadı**, ilk koşuda kontrol edilecek. Görev sarmalayıcısı da kendi içinde `OutOfMemoryError` yakalar; aksi halde bir virtual thread sessizce ölür ve koşu yanlışlıkla `dogrulama` hatası gibi görünür. Koşu sırasında oluşan herhangi bir `OutOfMemoryError` (veya C++'ta `std::bad_alloc`) da yakalanır ve aynı akışla (kapıyı aç, join et) `durum=HATA, hata=bellek_yetersiz` yazılır.
- **Doğrulama** (`durum=OK` ise zorunlu):
  - `basariliRezervasyon + basariliIptal + basarisiz == N` (CSV'deki `basarili` = ilk ikisinin toplamı)
  - Satılmış koltuk sayısı == `basariliRezervasyon − basariliIptal`
  - Sağlanmazsa `durum=HATA, hata=dogrulama`.
- Not: Aynı seed ile bile iki dilin (hatta aynı dilin iki koşusunun) `basarili`/`basarisiz` sayıları farklı çıkabilir, çünkü isteklerin bitiş sırası eşzamanlılığa bağlı. Bu beklenen bir durumdur. Değişmezler ise her koşuda sağlanmalıdır.

## 8. Ölçüm düzeni

`scripts/bench.sh`:
- `uname -s` `Linux` değilse bir mesaj yazıp çıkar.
- Her `model × N ∈ {1000, 10000, 100000, 1000000}` kombinasyonu için **3 ayrı süreç** çalıştırılır, her satır `results/raw.csv`'ye eklenir.
- Tahmini toplam süre: Pool modelleri `N=1M`'da koşu başına yaklaşık `1M × 35 ms / 200 ≈ 3 dk` sürer; 3 koşu × 2 model ≈ 18 dk. Tüm bench'in 30–45 dakika sürmesi beklenir.
- Ek ölçümler:
  - **Başlangıç süresi:** `--bos` ile 3 koşu, duvar saati `/usr/bin/time -f "%e %M"` ile.
  - **Boştaki bellek:** aynı `--bos` koşularının max RSS değeri.
  - **Derleme süresi:** temiz build 3 kez (`make clean && time make`, `time javac ... && jar ...`).
  - **Kod satırı:** `cloc java/src cpp/src` (yüklüyse).
- Çalıştırmadan önce makine bilgisini `results/env.txt`'ye yazar: `lscpu`, `free -h`, `uname -a`, `java -version`, `g++ --version`, `ulimit -u`, `ulimit -s`, `/proc/sys/kernel/threads-max`, `/proc/sys/kernel/pid_max`, `/proc/sys/vm/max_map_count`, varsa cgroup `pids.max`. Thread oluşturmanın nerede durduğu rapordaki ana bulgulardan biri; bu limitlerden herhangi biri belirleyici olabilir.
- Java için JVM bayrakları sabit ve script'te açık yazılı: `-Xms512m -Xmx4g -Xlog:disable -Xlog:all=warning:stderr` (son ikisi neden zorunlu: §6). Program çıktısı stdout'tan alınır, stderr ayrı tutulur. GC varsayılan (G1). Bu iş yükü sleep ağırlıklı olduğu için JIT ısınması sonucu belirgin etkilemez. Isınma turu yapılmayacak, raporda gerekçesi belirtilecek.
- Herhangi bir koşu 10 dakikayı geçerse `timeout` ile kesilir. Süreç öldürüldüğü için satırı `bench.sh` kendisi yazar: `dil,model,istek,koltuk,havuz` dolu, ölçüm alanları boş, `durum=HATA, hata=timeout`.

`scripts/analiz.py` (pandas + matplotlib):
- `raw.csv`'den model ve N bazında 3 koşunun ortalamasını ve standart sapmasını hesaplar, `results/ozet.csv` ve Markdown tablosu üretir.
- Grafikler (`results/*.png`), x ekseni log ölçekli N:
  1. Süre vs N
  2. Tepe RSS vs N
  3. Tepe thread sayısı vs N
  4. Throughput vs N
- `HATA` olan noktalar grafikte işaretlenir (örneğin ✕ ile), çizgi orada kesilir.
- Başlangıç süresi, boştaki bellek ve derleme süresi için ayrı bir bar grafik.

## 9. Dizin yapısı

Kök dizin `OOPproje/`'dir (git reposu).

```
OOPproje/
├─ SPEC.md
├─ .gitignore           # cpp/bilet, *.o, *.class, java/bilet.jar, java/out/
├─ README.md            # nasıl derlenir, nasıl çalıştırılır
├─ java/
│  ├─ src/...           # paket: tr.edu.ytu.bilet
│  └─ build.sh          # javac + jar → java/bilet.jar
├─ cpp/
│  ├─ src/...           # .hpp/.cpp ayrımı ile
│  └─ Makefile          # → cpp/bilet
├─ scripts/
│  ├─ bench.sh
│  └─ analiz.py
└─ results/             # .gitignore'da değil; sonuçlar repoya girecek
```

## 10. Kabul kriterleri

- [ ] İki implementasyon da §6'daki arayüzle derlenip çalışıyor.
- [ ] `--istek 1000 --seed 42` ile iki dilde de `durum=OK` ve §7 değişmezleri sağlanıyor.
- [ ] Aynı seed ile iki dilin ürettiği ilk 20 isteğin `(tip, hedefKoltuk, gecikmeMs)` değerleri birebir aynı. Bunun için iki dilde de `--dokum 20` bayrağı bu değerleri §5'teki biçimde yazdırıp çıkıyor ve iki çıktının `diff`'i boş.
- [ ] `cpp-thread` ve `java-pt` büyük N'de çökmüyor ve kilitlenmiyor; `durum=HATA` satırı yazıp 0 koduyla çıkıyor.
- [ ] `bench.sh` tek komutla tüm ölçümü yapıp `results/` altına CSV ve `env.txt` yazıyor.
- [ ] `analiz.py` özet tabloyu ve grafikleri üretiyor.
- [ ] Kodda iki dilde de aynı sınıf isimleri ve aynı sorumluluk dağılımı var. İstisna: §4'te "yalnızca Java" diye işaretlenen `ThreadBasinaIstekCalistirici`.

## 11. Yapılmayacaklar

- GUI, ağ, gerçek veritabanı yok.
- C++ tarafında coroutine/fiber/Boost.Asio yok. Bilinçli bir kapsam kararı: "standart kütüphaneyle ne geliyor" karşılaştırılıyor. Raporda C++20 coroutine'lerinin hazır bir zamanlayıcı içermediği tartışılacak.
- Optimizasyon hilesi yok: Her iki dilde de idiomatik, makul kod. Bir dili yapay olarak yavaşlatan veya hızlandıran ayar yapılmayacak.
