# Eşzamanlı Bilet Rezervasyon Sistemi Simülasyonu — C++ vs Java

MTM 4661 Nesneye Yönelik İleri Programlama dersi grup ödevi. Bu dosya, aynı uygulamanın **C++** ve **Java** ile birebir aynı mantıkta yazılması için spesifikasyondur. İki implementasyon da bu dosyaya göre yazılır; bir dilde yapılan her davranış kararı diğerinde de aynı olmalıdır.

## 1. Amaç

Binlerce kullanıcının aynı anda bilet almaya çalıştığı bir etkinlik salonunu simüle etmek ve şu eşzamanlılık modellerini **ölçeklenebilirlik, süre, bellek, işlemci kullanımı ve thread sayısı** açısından karşılaştırmak:

| Kod | Dil | Model |
|---|---|---|
| `java-vt` | Java | Virtual threads (her isteğe bir virtual thread) |
| `java-pt` | Java | Platform thread (her isteğe bir OS thread'i) |
| `java-pool` | Java | Sabit boyutlu platform thread pool |
| `cpp-thread` | C++ | `std::thread` (her isteğe bir OS thread'i) |
| `cpp-pool` | C++ | Sabit boyutlu thread pool (kendi yazdığımız) |

`java-pt` varyantı bilinçli olarak var: Kazancın "Java"dan değil "virtual threads"ten geldiğini göstermek için.

Ana karşılaştırmaya ek olarak küçük bir **kilit deneyi** yapılır (§8.2). Bu deney, kilit granülaritesinin maliyetini ve kilitsiz çalışmanın veri bozulmasına yol açtığını gösterir. Bir dil karşılaştırması değil, bir tasarım gösterimidir.

Ödevin amacı bir dili her alanda üstün ilan etmek değil, **hangi gereksinimde hangi dilin/modelin daha uygun olduğunu** gerekçelendirmektir. Rapor bu çerçevede yazılır (§12).

## 2. Ortam

- İşletim sistemi: **Ölçümler ayrı bir Linux makinede yapılır.** Bellek/thread ölçümü `/proc/self/status` üzerinden yapılır.
- Geliştirme macOS'ta yapılabilir. `/proc` yoksa örnekleyici çökmez, ilgili CSV alanlarına `-1` yazar. macOS'un süreç başına thread limiti Linux'tan çok düşüktür. Bu yüzden `cpp-thread` ve `java-pt` Mac'te `N=10000` gibi küçük değerlerde bile `durum=HATA` verebilir. Bu bir hata değildir; resmî sonuçlar Linux'tan alınır.
- Java: **JDK 25 LTS**. JDK 24 öncesinde `synchronized` virtual thread'i taşıyıcıya sabitliyordu (pinning). Yine de kilitlerde `synchronized` değil **`ReentrantLock`** kullanılacak (`MutexLock` içinde, bkz. §4).
- C++: **C++20**, `g++` 13+ veya `clang++` 17+, `-O2`. Harici kütüphane yok (Boost vb. kullanılmayacak), sadece standart kütüphane + POSIX.
- Build araçları minimum tutulacak. Java için Maven/Gradle **yok**, düz `javac` + `jar` kullanılacak. C++ için tek bir `Makefile`. Amaç, derleme süresi ölçümünün temiz olması.

## 3. Senaryo (dilden bağımsız algoritma)

1. `K` koltuklu bir `Venue` oluşturulur. Koltuk numaraları `0..K-1`.
2. `N` adet istek üretilir. İsteklerin `%90`'ı `ReservationRequest`, `%10`'u `CancellationRequest`. Her isteğin hedef koltuğu ve gecikmesi deterministik RNG'den gelir (bkz. §5).
3. Tüm istekler seçilen modelle **eşzamanlı** çalıştırılır. Her istek:
   1. **Başlangıç kapısında bekler.** Tek, paylaşılan bir kapı vardır (Java: `CountDownLatch(1)`, C++: `std::latch(1)`). Ana thread, **tüm** görevler oluşturulduktan ya da havuza gönderildikten sonra kapıyı bir kez açar. Böylece "binlerce kullanıcı aynı anda" senaryosu gerçekten oluşur: thread-per-request modellerinde N thread'in hepsi aynı anda canlıdır, canlı thread sayısı thread oluşturma hızına bağlı kalmaz. Kapı **beş modelin hepsine aynı şekilde** uygulanır. Pool modellerinde ilk `P` görev işçileri kapıda tutar, kalanlar kuyrukta bekler.
   2. **Veritabanı gecikmesini simüle eder:** `20–50 ms` arası uyur (bloklayan sleep). Bu adım kilit **dışında** yapılır.
   3. Hedef koltuğun kilidini alır.
   4. Koltuğun durumunu okur.
   5. **Kritik bölge gecikmesi:** `--kritik-ms C` > 0 ise, okuma ile yazma arasında `C` ms uyur. Bu, veritabanına yazma işlemini simüle eder. Varsayılan `0`; ana benchmark'ta her zaman `0`.
   6. `ReservationRequest` için koltuk boşsa satar, değilse başarısız sayılır. `CancellationRequest` için koltuk satılmışsa boşaltır, değilse başarısız sayılır.
   7. Kilidi bırakır, sonucu sayaçlara atomik olarak yazar.
4. Tüm istekler bitince doğrulama yapılır (bkz. §7), sonra metrikler yazdırılır.

Kilit granülaritesi: Varsayılan ve ana benchmark'ta **koltuk başına bir kilit** (`--kilit koltuk`). `global` (tüm salon için tek kilit) ve `yok` (kilitsiz) yalnızca kilit deneyinde kullanılır (§8.2).

## 4. Sınıf tasarımı (her iki dilde aynı isimler)

Koddaki tüm tanımlayıcılar (sınıf, metot, alan, değişken) **İngilizce**dir; yorumlar Türkçe kalabilir. Komut satırı bayrakları (`--istek`, `--koltuk`...), CSV sütunları ve hata kodları (§6) programın dış arayüzüdür ve şimdilik Türkçe kalır.

```
Request (soyut)
 ├─ id, targetSeat, delayMs
 ├─ execute(Venue&) -> bool        [soyut / pure virtual]
 ├─ type() -> Type                  [soyut] Type = { RESERVATION('R'), CANCELLATION('I') }
 │    --dokum çıktısı ve doğru sayacın seçimi için kullanılır.
 ├─ ReservationRequest
 └─ CancellationRequest

Seat
 ├─ number, sold (bool), lock (SeatLock referansı; Venue verir), criticalMs
 ├─ tryReserve() -> bool
 └─ tryCancel() -> bool
      Akış: lock → oku → (criticalMs > 0 ise uyu) → yaz → unlock.

SeatLock (arayüz / soyut sınıf)              ← Strategy + Null Object
 ├─ lock(), unlock()
 ├─ MutexLock     ReentrantLock / std::mutex sarar
 └─ NoOpLock      hiçbir şey yapmaz (Null Object); yalnızca --kilit yok
LockGuard       (yalnızca C++) RAII bekçisi: yapıcıda lock(), yıkıcıda
                unlock(). Java aynı işi try/finally ile yapar. Raporda iki
                dilin kaynak yönetimini karşılaştırmak için kullanılır.
                (Java'daki java.util.concurrent.locks.Lock ile çakışmasın
                diye arayüzün adı SeatLock.)

Venue
 ├─ Venue(K, lockMode, criticalMs)
 │    koltuk → her koltuğa ayrı bir MutexLock
 │    global → tüm koltuklar tek bir MutexLock'i paylaşır
 │    yok    → tüm koltuklar tek bir NoOpLock'i paylaşır
 ├─ kilitleri sahiplenir (C++: std::vector<std::unique_ptr<SeatLock>>)
 └─ seats (Java: Seat[], C++: std::vector<Seat>), seat(i)

RequestGenerator
 └─ generate(N, K, seed) -> liste      (deterministik, §5)

RequestRunner (arayüz / soyut sınıf)          ← Strategy deseni
 ├─ run(requests, venue, Metrics&)
 │    Başlangıç kapısı burada yönetilir: görev sarmalayıcısı önce kapıda
 │    bekler, sonra request.execute(venue) çağırır. Request kapıyı bilmez.
 │    ResourceSampler yapıcıdan (constructor) verilir. run bir şey
 │    döndürmez; hata olursa kodu Metrics'e yazılır (bkz. §7).
 │    Akış: try { tüm görevleri oluştur/gönder }
 │          catch (thread/bellek hatası) { hata kodunu kaydet }
 │          finally { try { sample() } finally { kapıyı aç } }
 │          → sonra join / awaitTermination.
 │    Kapı iç içe finally ile açılır: sample() hata fırlatsa bile açılmalı.
 ├─ ThreadPerRequestRunner   (yalnızca Java, soyut; Template Method)
 │    java-vt ve java-pt aynı iskeleti paylaşır, alt sınıflar sadece
 │    Thread.Builder seçer. C++'ta thread-per-request modeli tek olduğu
 │    için karşılığı yoktur.
 │   ├─ JavaVirtualThreadRunner   (java-vt)
 │   └─ JavaPlatformThreadRunner  (java-pt)
 ├─ JavaPoolRunner            (java-pool)
 ├─ CppThreadRunner           (cpp-thread)
 └─ CppPoolRunner             (cpp-pool)

Metrics
 ├─ successfulReservations, successfulCancellations, failed (atomik sayaçlar)
 ├─ error: §6'daki hata kodu, yoksa boş. İlk yazılan kazanır (CAS).
 │  Doluysa Main doğrulamayı atlar ve durum=HATA yazar.
 └─ peakRssKb, vmHwmKb, peakThreads (örnekleyiciden)

ResourceSampler
 ├─ ayrı bir thread'de her 20 ms'de /proc/self/status okur:
 │  VmRSS ve Threads alanlarının maksimumunu tutar; bitişte VmHWM'yi de okur.
 ├─ sample(): RequestRunner kapıyı açmadan hemen önce bunu bir kez çağırır.
 │  Thread tepesi bu andadır; küçük N'de 20 ms'lik periyodun tepeyi
 │  kaçırmasını önler.
 └─ /proc/self/status yoksa (macOS) tüm değerler -1 kalır.

RunnerFactory                         ← Factory
 └─ create(model, poolSize, ResourceSampler) -> RequestRunner
      Model adından doğru RequestRunner'yi üretir; Main somut sınıfları
      bilmez. Bilinmeyen model → geçersiz argüman (§6).

Main
 └─ argüman ayrıştırma, çalıştırma, doğrulama, CSV çıktısı
      CPU zamanını sure_ms ile aynı pencerede ölçer (§6).
```

Tasarım desenleri (raporda bu tabloyla anlatılır):

| Desen | Nerede | Ne işe yarıyor |
|---|---|---|
| Strategy | `RequestRunner` | Eşzamanlılık modeli çalışma anında seçilir |
| Strategy + Null Object | `SeatLock` / `NoOpLock` | Kilit politikası değiştirilebilir; "kilit yok" için `if` yerine boş nesne |
| Template Method | `ThreadPerRequestRunner` (Java) | `java-vt` ve `java-pt` ortak iskeleti paylaşır |
| Factory | `RunnerFactory` | Main somut sınıflardan bağımsız |
| RAII | `LockGuard`, `unique_ptr` (C++) | Kaynak ömrü kapsamla bağlı; Java'da try/finally ve GC |
| Sealed hiyerarşi | `Request` (Java `sealed`, C++ `final` alt sınıflar) | İstek türleri kapalı küme |

Kodlama kuralları:
- C++: `Request` hiyerarşisi `std::unique_ptr<Request>` ile tutulacak. Ham `new/delete` yok, RAII kullanılacak. Sanal yıkıcı zorunlu.
- C++ `Seat` mutex içermez, `SeatLock`'a referans tutar; `std::mutex` taşınamadığı için `MutexLock` nesneleri `Venue`'da `unique_ptr` ile tutulur ve adresleri sabit kalır. `Seat` her zaman bir `LockGuard` ile kilitlenir; çıplak `lock()/unlock()` çağrısı yok.
- Java: `Request` `abstract class`, `RequestRunner` `interface`. Kayıt tipleri için uygun yerde `record` kullanılabilir.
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
- `type = (r1 % 100) < 90 ? Reservation : Cancellation`
- `targetSeat = r2 % K`
- `delayMs = 20 + (r3 % 31)`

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
- `--kilit koltuk|global|yok`: kilit politikası (§3, §4). Varsayılan `koltuk`.
- `--kritik-ms C`: kritik bölge gecikmesi, ms (§3). Sıfır veya pozitif tamsayı, varsayılan `0`.
- `--bos`: hiç istek çalıştırmadan çık; stdout'a hiçbir şey yazmaz. Başlangıç süresi ve boştaki bellek ölçümü için.
- `--dokum M`: ilk `M` isteğin `type,targetSeat,delayMs` değerlerini satır satır yazdırıp çık. İki dilin aynı iş yükünü ürettiğini doğrulamak için. Tam olarak `M` istek üretilir; `K`, `--koltuk` verildiyse odur, verilmediyse `--istek`'ten gelen varsayılandır.
- `--istek`, `--koltuk`, `--havuz`, `--dokum` pozitif tamsayı olmalı. Geçersiz/eksik argüman, bilinmeyen bayrak, bilinmeyen `--model` veya `--kilit` değeri: stderr'e mesaj ve kullanım satırı, **çıkış kodu 2**. Her dil yalnızca kendi modellerini kabul eder (`java-*` / `cpp-*`).

Çıktı: stdout'a **tek satır CSV** (başlıksız):

```
dil,model,istek,koltuk,havuz,kilit,kritik_ms,sure_ms,throughput_rps,cpu_ms,tepe_rss_mb,vm_hwm_mb,tepe_thread,basarili,basarisiz,durum,hata
```

- `dil`: `java` veya `cpp`.
- `kilit`, `kritik_ms`: kullanılan `--kilit` ve `--kritik-ms` değerleri.
- `sure_ms`: sadece istekleri çalıştırma süresi. İstek üretimi ve doğrulama hariçtir; monoton saat kullanılır (`System.nanoTime` / `std::chrono::steady_clock`). **Saat, ilk thread/görev oluşturulmadan hemen önce başlar ve son görev bitip tüm thread'ler join edilince durur.** Yani thread oluşturma maliyeti süreye dahildir. Bu bilinçli bir seçim: saat kapı açıldığında başlasaydı thread-per-request modellerinin hepsi ~50 ms ölçülür, oluşturma maliyeti görünmezdi. Tamsayı.
- `throughput_rps`: `(basarili + basarisiz) / saniye`, yani saniyede tamamlanan istek. Süre yuvarlanmış `sure_ms`'den değil **nanosaniyelik ham süreden** hesaplanır (küçük N'de yuvarlama hatası olmasın); süre 0 ise `0`. Bir ondalık.
- `cpu_ms`: sürecin **toplam CPU zamanı** (user + sys, tüm thread'ler), `sure_ms` ile **aynı pencerede** ölçülen fark. Tamsayı. Java: `((com.sun.management.OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean()).getProcessCpuTime()` (ns; `--release 25` ile derlendiği ve macOS'ta 1 µs çözünürlük verdiği denendi). C++: `clock_gettime(CLOCK_PROCESS_CPUTIME_ID)`. macOS'ta da çalışır, `-1` yazılmaz. JVM'in GC ve JIT thread'lerinin CPU'su **bilerek** dahildir; bu, Java'nın çalışma zamanı maliyetinin bir parçasıdır. CPU yüzdesi (`cpu_ms / sure_ms × 100`, çok çekirdekte 100'ü aşabilir) CSV'de değil `analiz.py`'de hesaplanır.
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
  - `successfulReservations + successfulCancellations + failed == N` (CSV'deki `basarili` = ilk ikisinin toplamı)
  - Satılmış koltuk sayısı == `successfulReservations − successfulCancellations`
  - Sağlanmazsa `durum=HATA, hata=dogrulama`.
- Not: Aynı seed ile bile iki dilin (hatta aynı dilin iki koşusunun) `basarili`/`basarisiz` sayıları farklı çıkabilir, çünkü isteklerin bitiş sırası eşzamanlılığa bağlı. Bu beklenen bir durumdur. Değişmezler ise `--kilit koltuk` ve `--kilit global` ile her koşuda sağlanmalıdır.
- **`--kilit yok`:** Doğrulama aynen yapılır. `HATA,dogrulama` bu modda **beklenen sonuçtur**: kilitsiz okuma-yazma yarışı (race condition) satılan koltuk sayısını bozar ve değişmezler bunu yakalar.
  - `--kritik-ms` ≥ 1 ve az koltukla (örn. `--koltuk 10`) bozulma pratikte kesindir.
  - `--kritik-ms 0` iken okuma ile yazma arası nanosaniyeler sürdüğü için bozulma görülmeyebilir. Bu bir gözlemdir, raporda yorumlanır.
  - **Dil farkı:** Java'da senkronizasyonsuz okuma/yazma tanımlı davranıştır (sadece bayat değer görülebilir). C++'ta ise aynı değişkene eşzamanlı senkronizasyonsuz erişim **tanımsız davranıştır (UB)**; `-O2` ile derleyici erişimleri yeniden sıralayabilir veya birleştirebilir. Yani C++'ta sonuç "temiz bir yanlış sayım" olmak zorunda değildir. Bu, raporun "dil tasarımı" bölümünde ele alınır. `yok` modu C++'ta da bilinçli olarak `bool` ile (atomik olmadan) yazılır, çünkü gösterilmek istenen tam olarak budur.

## 8. Ölçüm düzeni

### 8.1 Ana benchmark

`scripts/bench.sh`:
- `uname -s` `Linux` değilse bir mesaj yazıp çıkar.
- Her `model × N ∈ {1000, 10000, 100000, 1000000}` kombinasyonu için **3 ayrı süreç** çalıştırılır, her satır `results/raw.csv`'ye eklenir. Ana benchmark'ta her zaman `--kilit koltuk --kritik-ms 0`.
- **Süreç düzeyi ölçüm (context switch dahil):** Her koşu GNU time ile sarılır: `/usr/bin/time -f "%e,%U,%S,%M,%w,%c" -o <geçici dosya>`. `bench.sh` bu altı değeri programın CSV satırının **sonuna** ekler; programın kendi çıktısı (§6) değişmez. `raw.csv`'deki ek sütunlar:

  ```
  ...,hata,zaman_toplam_sn,zaman_user_sn,zaman_sys_sn,zaman_maxrss_kb,ctx_gonullu,ctx_zorunlu
  ```

  - `ctx_gonullu` (voluntary): thread'in kendisi bıraktığı için yapılan bağlam değişimi (uyuma, kilit bekleme). `ctx_zorunlu` (involuntary): zamanlayıcının thread'i kesmesi.
  - **Neden program içinde değil:** `/proc/self/status`'taki `voluntary_ctxt_switches` alanları yalnızca **ana thread**'i sayar, bitmiş thread'leri hiç saymaz. Java'da `getrusage` karşılığı yok. GNU time ise `wait4` ile çekirdekten tüm thread'lerin (bitmişler dahil) toplamını alır ve iki dil için aynı yöntemdir.
  - Bu değerler JVM açılışı dahil **tüm süreci** kapsar. `analiz.py`, aynı dilin `--bos` koşularının ortalamasını çıkararak net değeri bulur.
  - `zaman_user_sn + zaman_sys_sn`, programın `cpu_ms`'i için çapraz kontroldür (açılış farkı kadar büyük olmalı).
  - `timeout` satırında bu sütunlar boş kalır.
  - macOS'ta `/usr/bin/time -l` benzer sayıları verir ama sınıflandırması Linux'tan farklıdır; resmî değerler Linux'tan alınır.
- Tahmini toplam süre: Pool modelleri `N=1M`'da koşu başına yaklaşık `1M × 35 ms / 200 ≈ 3 dk` sürer; 3 koşu × 2 model ≈ 18 dk. Ana benchmark 30–45 dk; kilit deneyi (§8.2) ~10 dk, havuz taraması (§8.4) ~2 dk, JFR koşuları (§8.5) ~1 dk eklenir. Toplam ~1 saat.
- Ek ölçümler:
  - **Başlangıç süresi:** `--bos` ile 3 koşu, duvar saati `/usr/bin/time -f "%e %M"` ile.
  - **Boştaki bellek:** aynı `--bos` koşularının max RSS değeri.
  - **Derleme süresi:** temiz build 3 kez (`make clean && time make`, `time javac ... && jar ...`).
  - **Kod satırı:** `cloc java/src cpp/src` (yüklüyse).
- Çalıştırmadan önce makine bilgisini `results/env.txt`'ye yazar: `lscpu`, `free -h`, `uname -a`, `java -version`, `g++ --version`, `ulimit -u`, `ulimit -s`, `/proc/sys/kernel/threads-max`, `/proc/sys/kernel/pid_max`, `/proc/sys/vm/max_map_count`, varsa cgroup `pids.max`. Thread oluşturmanın nerede durduğu rapordaki ana bulgulardan biri; bu limitlerden herhangi biri belirleyici olabilir.
- Java için JVM bayrakları sabit ve script'te açık yazılı: `-Xms512m -Xmx4g -Xlog:disable -Xlog:all=warning:stderr` (son ikisi neden zorunlu: §6). Program çıktısı stdout'tan alınır, stderr ayrı tutulur. GC varsayılan (G1). Bu iş yükü sleep ağırlıklı olduğu için JIT ısınması sonucu belirgin etkilemez. Isınma turu yapılmayacak, raporda gerekçesi belirtilecek.
- Herhangi bir koşu 10 dakikayı geçerse `timeout` ile kesilir. Süreç öldürüldüğü için satırı `bench.sh` kendisi yazar: `dil,model,istek,koltuk,havuz,kilit,kritik_ms` dolu, ölçüm alanları boş, `durum=HATA, hata=timeout`.

### 8.2 Kilit deneyi

`bench.sh` ana benchmark'tan sonra ayrı bir tur çalıştırır, satırlar `results/kilit.csv`'ye yazılır:
- `N = 10000`, `K ∈ {5000, 10}`, `kilit ∈ {koltuk, global, yok}`, `kritik-ms ∈ {0, 1}`, beş model, her biri 3 koşu.
- Beklenti (ölçülünce raporda doğrulanacak):
  - `kritik-ms 1` + `global`: tüm istekler tek kilitte sıraya girer, süre ≈ `N × 1 ms ≈ 10 sn`, **her modelde ve her iki dilde** benzer. Bu yüzden deney bir dil karşılaştırması değil, kilit granülaritesinin gösterimidir.
  - `kritik-ms 1` + `koltuk`: koltuklar paralel ilerler. `K=5000`'de neredeyse ek maliyet yok, `K=10`'da her koltuk ~1000 isteği sırayla işler (≈ 1 sn).
  - `yok`: `kritik-ms 1` ile `HATA,dogrulama`; `kritik-ms 0` ile sonuç gözlemlenir (§7).
  - `kritik-ms 0`: kritik bölge çok kısa olduğu için `koltuk` ile `global` arasında belirgin fark beklenmez. Bu da bir bulgudur: bekleme kilidin dışındayken granülarite önemsizleşir.
- Tahmini süre: ~10 dk (en uzun kısım `global` + `kritik-ms 1`: 5 model × 2 K × 3 koşu × ~10 sn ≈ 5 dk).

### 8.3 Analiz

`scripts/analiz.py` (pandas + matplotlib):
- `raw.csv`'den model ve N bazında 3 koşunun ortalamasını ve standart sapmasını hesaplar, `results/ozet.csv` ve Markdown tablosu üretir. CPU yüzdesini (`cpu_ms / sure_ms × 100`) burada türetir.
- Grafikler (`results/*.png`), x ekseni log ölçekli N:
  1. Süre vs N
  2. Tepe RSS vs N
  3. Tepe thread sayısı vs N
  4. Throughput vs N
  5. CPU zamanı (`cpu_ms`) vs N ve CPU yüzdesi vs N
  6. Net context switch (gönüllü ve zorunlu ayrı, `--bos` taban çizgisi çıkarılmış) vs N
- `HATA` olan noktalar grafikte işaretlenir (örneğin ✕ ile), çizgi orada kesilir.
- **İstek başına bellek:** iki büyük N arasındaki eğim olarak hesaplanır: `(vm_hwm_mb(N₂) − vm_hwm_mb(N₁)) / (N₂ − N₁)`, yalnızca `OK` satırlarıyla (örn. N₁=100000, N₂=1000000; o modelde 1M `HATA` ise elde olan en büyük iki `OK` N). Küçük N'de JVM'in heap boyutlandırması (`-Xms512m`) sonucu domine ettiği için `(tepe − boştaki) / N` kullanılmaz. Değer, istek nesnelerinin kendisini de içerir (bir dil içinde tüm modellerde aynıdır); raporda bu not edilir.
- Başlangıç süresi, boştaki bellek ve derleme süresi için ayrı bir bar grafik.
- Kilit deneyi için bar grafik: `K` başına, x ekseninde `kilit × kritik-ms`, model başına bir çubuk; `HATA,dogrulama` çubukları işaretlenir.
- Havuz taraması (§8.4) ve JFR analizi (§8.5) için grafikler ilgili bölümlerde tanımlıdır.

### 8.4 Havuz boyutu taraması ve Little Yasası

`bench.sh` ayrı bir tur çalıştırır, satırlar `results/havuz.csv`'ye yazılır:
- `model ∈ {java-pool, cpp-pool}`, `N = 10000`, `havuz ∈ {50, 100, 200, 500, 1000, 2000, 5000}`, her biri 3 koşu, varsayılan kilit.
- Tahmini süre: ~2 dk (en uzunu `havuz 50`: ≈ 10000 × 35 ms / 50 ≈ 7 sn).

**Teorik model (Little Yasası, `L = λ · W`):** Sistemde aynı anda en fazla `L = min(P, N)` istek ilerler, her biri ortalama `W̄` kadar meşgul eder. `W̄`, iş yükündeki gecikmelerin ortalamasıdır: `20 + U{0..30}` için `W̄ = 35 ms`. Buradan:
- Teorik throughput: `λ = min(P, N) / W̄` (örn. `P = 200` → ≈ 5714 istek/sn)
- Teorik süre: `P ≪ N` iken `≈ N · W̄ / P`

`analiz.py`:
- Grafik: x ekseni log ölçekli `havuz`, y ekseni throughput; ölçülen noktalar (ort. ± std) ve **teorik doğru** aynı grafikte, iki dil ayrı renkte.
- Teoriden sapmanın raporda yorumlanması beklenir. Olası nedenler: `sleep`'in istenenden biraz uzun sürmesi (macOS'ta 1 ms için ~1,3 ms ölçüldü), thread oluşturma, kuyruk ve zamanlama maliyeti. Büyük `P`'de havuz, thread-per-request modeline yaklaşır; bu da `java-pt` / `cpp-thread` sonuçlarıyla karşılaştırılır.

### 8.5 CPU dağılımı analizi (JFR, yalnızca Java)

Amaç: `java-vt`'nin duvar saatinde en hızlı ama CPU'da en pahalı model çıkmasının (macOS ön ölçümü: N=10000'de 131 ms sürede 766 ms CPU; havuz 1,9 sn'de ~400 ms) **nedenini** göstermek.
- `bench.sh` ayrı koşular yapar; bu koşular `raw.csv`'ye **girmez**, çünkü JFR ek yük getirir:
  - `java-vt` ve `java-pool` N=100000, `java-pt` N=10000; her biri 1 koşu.
  - JVM bayraklarına eklenir: `-XX:StartFlightRecording:filename=results/jfr/<model>-<N>.jfr,settings=profile,jdk.ThreadCPULoad#period=100ms`
  - JFR'ın başlangıç mesajları `-Xlog` bayrağı sayesinde stderr'e gider, CSV satırı tek kalır (macOS'ta JDK 25.0.1 ile denendi).
- `analiz.py`: `jfr print --json --events jdk.ThreadCPULoad <dosya>` çıktısını okur, thread adlarındaki sondaki numarayı atarak gruplar ve her grubun CPU payını (%) hesaplar:

  | Grup | Thread adı örüntüsü |
  |---|---|
  | Virtual thread taşıyıcıları | `ForkJoinPool-*-worker-*` |
  | Uyku zamanlayıcısı | `ForkJoinPool-*-delayScheduler` |
  | Havuz işçileri / platform thread'ler | `pool-*-thread-*`, `Thread-*` |
  | JIT derleyici | `C1 CompilerThread*`, `C2 CompilerThread*` |
  | GC | `GC Thread*`, `G1 *` |
  | Diğer | `main`, `JFR *` vb. |

- Grafik: model başına yığılmış (stacked) bar, grup payları.
- `jdk.ThreadCPULoad` örneklenmiş bir yük oranıdır; kesin ms değil **pay** verir. Kesin toplam için `cpu_ms` kullanılır.
- Ön gözlem (macOS, tek koşu, `java-vt` N=100000): CPU'nun ~%82'si taşıyıcı thread'lerde, ~%9'u JIT'te, ~%6'sı uyku zamanlayıcısında; GC ihmal edilebilir. Yani maliyet GC'den değil, virtual thread'lerin bağlanıp ayrılmasından (mount/unmount) ve zamanlamadan geliyor gibi görünüyor. Linux'ta doğrulanacak.
- C++'ta karşılığı yoktur: C++ sürecinde çalışma zamanı thread'i (GC, JIT) olmadığı için CPU'nun tamamı uygulama thread'lerindedir. Bu fark raporda tartışılır.

## 9. Dizin yapısı

Kök dizin `OOPproje/`'dir (git reposu).

```
OOPproje/
├─ SPEC.md
├─ .gitignore           # cpp/bilet, *.o, *.class, java/bilet.jar, java/out/, ödev yönergesi (.docx)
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
├─ results/             # .gitignore'da değil; sonuçlar repoya girecek
│                       # raw.csv, kilit.csv, havuz.csv, ozet.csv, env.txt, *.png, jfr/
└─ rapor/               # rapor taslağı ve diyagramlar (UML, akış)
```

## 10. Kabul kriterleri

- [ ] İki implementasyon da §6'daki arayüzle derlenip çalışıyor.
- [ ] `--istek 1000 --seed 42` ile iki dilde de `durum=OK` ve §7 değişmezleri sağlanıyor.
- [ ] Aynı seed ile iki dilin ürettiği ilk 20 isteğin `(type, targetSeat, delayMs)` değerleri birebir aynı. Bunun için iki dilde de `--dokum 20` bayrağı bu değerleri §5'teki biçimde yazdırıp çıkıyor ve iki çıktının `diff`'i boş.
- [ ] `cpp-thread` ve `java-pt` büyük N'de çökmüyor ve kilitlenmiyor; `durum=HATA` satırı yazıp 0 koduyla çıkıyor.
- [ ] `bench.sh` tek komutla tüm ölçümü yapıp `results/` altına CSV ve `env.txt` yazıyor.
- [ ] `analiz.py` özet tabloyu ve grafikleri üretiyor.
- [ ] Kodda iki dilde de aynı sınıf isimleri ve aynı sorumluluk dağılımı var. İstisnalar: §4'te "yalnızca Java" diye işaretlenen `ThreadPerRequestRunner` ve "yalnızca C++" diye işaretlenen `LockGuard`.
- [ ] `cpu_ms` iki dilde de dolu (macOS dahil) ve `/usr/bin/time`'ın user+sys değeriyle aynı büyüklükte (pencere farkı nedeniyle biraz küçük olabilir).
- [ ] `--istek 1000 --koltuk 10 --kritik-ms 1` ile: `--kilit koltuk` ve `--kilit global` → `durum=OK`; `--kilit yok` → `durum=HATA,hata=dogrulama`. İki dilde de.
- [ ] Main somut `RequestRunner` sınıflarını bilmiyor; seçim `RunnerFactory` üzerinden.
- [ ] `raw.csv` satırlarında GNU time sütunları (§8.1) dolu; `analiz.py` net context switch grafiğini çiziyor.
- [ ] `havuz.csv` üretiliyor ve havuz taraması grafiği teorik Little doğrusunu içeriyor (§8.4).
- [ ] `results/jfr/` altında üç kayıt var ve `analiz.py` CPU dağılımı grafiğini çiziyor (§8.5).

## 11. Yapılmayacaklar

- GUI, ağ, gerçek veritabanı yok.
- C++ tarafında coroutine/fiber/Boost.Asio yok. Bilinçli bir kapsam kararı: "standart kütüphaneyle ne geliyor" karşılaştırılıyor. Raporda C++20 coroutine'lerinin hazır bir zamanlayıcı içermediği tartışılacak.
- Optimizasyon hilesi yok: Her iki dilde de idiomatik, makul kod. Bir dili yapay olarak yavaşlatan veya hızlandıran ayar yapılmayacak. `--kilit global|yok` ve `--kritik-ms` bu kurala aykırı değildir: varsayılan kapalıdır, ana benchmark'ta kullanılmaz ve yalnızca §8.2'deki ayrı deneyde, iki dilde aynı şekilde uygulanır.

## 12. Rapor

Rapor, ödev yönergesinin istediği bölümleri izler. Aşağıdaki tablo her bölümü besleyen proje çıktısını gösterir:

| Rapor bölümü | İçerik | Kaynak |
|---|---|---|
| Giriş | Uygulama ve ikinci dil (Java), seçim gerekçesi (virtual thread'ler JDK 21'de geldi; C++'ın standart kütüphanesinde karşılığı yok) | §1 |
| Giriş: literatür | Benzer karşılaştırmalar (virtual thread benchmark'ları, C10K problemi, thread-per-request ile havuz tartışması); benzer ve farklı yönler | Kaynak taraması |
| Algoritma | Dilden bağımsız anlatım, sözde kod, akış diyagramı (kapı → uyku → kilit → işlem → sayaç) | §3 |
| Tasarım | UML sınıf diyagramı, desen tablosu, iki dilden yan yana kod parçaları | §4 |
| Ölçüm deneyi | Tablolar ve grafikler, 3 koşu ortalaması ve std, makine/derleyici/JDK sürümleri | §8, `results/`, `env.txt` |
| Sonuç | "Hangi durumda hangi dil/model?" sorusuna bulgulara dayalı cevap; çalışmanın katkısı | Tüm bulgular |
| Referanslar | Atıflı kaynaklar, **yapay zekâ araçlarının hangi amaçla ve nasıl kullanıldığı**, GitHub bağlantısı | — |
| Ek | Kodlar veya repo bağlantısı, ek tablolar | — |
| Grup üyelerinin katkıları | Her üyenin katkısı | — |

Kod karşılaştırması için önerilen parçalar (yönerge "birkaç önemli parça" istiyor):
1. `Request` hiyerarşisi: Java `abstract sealed class` ile C++ saf sanal sınıf, sanal yıkıcı, `unique_ptr`.
2. Kilit: Java `try/finally` + `ReentrantLock` ile C++ `LockGuard` (RAII) + `std::mutex`.
3. Thread oluşturma ve hata yakalama: `Thread.ofVirtual()` / `Thread.ofPlatform()` ile `std::thread` ve `std::system_error`; join edilmemiş `std::thread`'in `std::terminate` çağırması.
4. SplitMix64: Java'da işaretsiz tip olmaması (`>>>`, `Long.remainderUnsigned`) ile C++ `uint64_t`.
5. Kilitsiz erişim: Java bellek modeli (tanımlı ama bayat) ile C++ veri yarışı (UB), bkz. §7.

Raporda tartışılacak bulgular (sonuçlar geldikçe doldurulur):
- Thread-per-request modellerinin nerede ve hangi limit yüzünden durduğu (`env.txt`).
- İstek başına bellek: virtual thread ile OS thread karşılaştırması (§8.3).
- CPU zamanı: JVM'in GC/JIT maliyeti ve virtual thread zamanlayıcısının CPU kullanımı; "en hızlı model CPU'da en pahalısı" paradoksunun JFR kırılımıyla açıklanması (§8.5).
- Context switch: OS thread'lerinin çekirdekte, virtual thread'lerin kullanıcı alanında bağlam değiştirmesi; süre farkının nedeni olarak (§8.1).
- Havuz taraması: ölçülen throughput'un Little Yasası'yla tahmin edilmesi ve sapmaların nedeni (§8.4).
- Geliştirme süreci: karşılaşılan dile özgü tuzaklar (HotSpot uyarılarının stdout'a düşmesi, join edilmemiş `std::thread`'in `std::terminate` çağırması, Java'da işaretsiz tip olmaması). Yönergenin "yazılım geliştirme süreçleri" karşılaştırması için.
- Başlangıç süresi, boştaki bellek, derleme süresi: JVM ile native ikili.
- Kilit deneyi: granülarite ve kilitsiz çalışmanın sonuçları.
- C++20 coroutine'lerinin hazır bir zamanlayıcı içermemesi (§11).
