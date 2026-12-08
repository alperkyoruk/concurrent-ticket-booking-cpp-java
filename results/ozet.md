# Ölçüm özeti (3 koşu ortalaması)

## Ana tur

| Model | N | Süre (ms) | Throughput | CPU (ms) | CPU % | Tepe RSS (MB) | Tepe thread |
|---|---|---|---|---|---|---|---|
| java-vt | 1K | 87 ± 5 | 11.484 | 287 | 331 | 54,5 | 31 |
| java-vt | 10K | 155 ± 5 | 64.506 | 950 | 614 | 81,4 | 31 |
| java-vt | 100K | 1.111 ± 233 | 92.470 | 5.667 | 515 | 209,1 | 38 |
| java-vt | 1M | 15.597 ± 689 | 64.197 | 66.957 | 429 | 1.356,3 | 39 |
| java-pt | 1K | 160 ± 5 | 6.250 | 433 | 271 | 114,3 | 1026 |
| java-pt | 10K | 1.974 ± 39 | 5.066 | 4.350 | 220 | 636,3 | 10026 |
| java-pt | 100K | 69.235 ± 1.347 | 1.445 | 117.870 | 170 | 5.420,6 | 100026 |
| java-pt | 1M | HATA: oom_kill | | | | | |
| java-pool | 1K | 241 ± 3 | 4.135 | 247 | 102 | 63,3 | 226 |
| java-pool | 10K | 1.824 ± 1 | 5.480 | 837 | 46 | 70,4 | 228 |
| java-pool | 100K | 17.656 ± 2 | 5.664 | 5.330 | 30 | 131,7 | 228 |
| java-pool | 1M | 175.978 ± 14 | 5.683 | 40.600 | 23 | 400,3 | 228 |
| cpp-thread | 1K | 101 ± 4 | 9.827 | 129 | 127 | 11,0 | 1002 |
| cpp-thread | 10K | 469 ± 16 | 21.309 | 1.050 | 224 | 85,8 | 10002 |
| cpp-thread | 100K | 4.487 ± 190 | 22.312 | 11.723 | 262 | 833,7 | 100002 |
| cpp-thread | 1M | HATA: oom_kill | | | | | |
| cpp-pool | 1K | 220 ± 4 | 4.535 | 59 | 27 | 4,6 | 202 |
| cpp-pool | 10K | 1.793 ± 1 | 5.576 | 308 | 17 | 5,6 | 202 |
| cpp-pool | 100K | 17.600 ± 2 | 5.682 | 2.585 | 15 | 14,1 | 202 |
| cpp-pool | 1M | 175.516 ± 6 | 5.697 | 26.181 | 15 | 96,9 | 202 |

## Kilit deneyi (N=10K, süre ms)

| K | kritik_ms | kilit | java-vt | java-pt | java-pool | cpp-thread | cpp-pool |
|---|---|---|---|---|---|---|---|
| 10 | 0 | global | 158 | 1.972 | 1.824 | 479 | 1.794 |
| 10 | 0 | koltuk | 162 | 2.031 | 1.822 | 470 | 1.794 |
| 10 | 0 | yok | 160 | 1.936 | 1.819 | 479 | 1.793 |
| 10 | 1 | global | 12.204 | 12.803 | 11.679 | 11.640 | 11.520 |
| 10 | 1 | koltuk | 1.271 | 2.468 | 1.914 | 1.519 | 1.887 |
| 10 | 1 | yok | 170 | 1.957 | 1.871 | 485 | 1.847 |
| 5000 | 0 | global | 152 | 2.094 | 1.821 | 478 | 1.795 |
| 5000 | 0 | koltuk | 160 | 1.943 | 1.819 | 476 | 1.792 |
| 5000 | 0 | yok | 163 | 1.979 | 1.818 | 474 | 1.792 |
| 5000 | 1 | global | 12.166 | 12.825 | 11.690 | 11.519 | 11.390 |
| 5000 | 1 | koltuk | 164 | 1.969 | 1.875 | 483 | 1.847 |
| 5000 | 1 | yok | 162 | 1.934 | 1.870 | 497 | 1.844 |


## Havuz taraması (N=10K)

- cpp-pool P=50: 7.050 ms, 1.418 istek/sn, CPU 380 ms
- cpp-pool P=100: 3.542 ms, 2.823 istek/sn, CPU 333 ms
- cpp-pool P=200: 1.794 ms, 5.574 istek/sn, CPU 293 ms
- cpp-pool P=500: 757 ms, 13.208 istek/sn, CPU 269 ms
- cpp-pool P=1000: 430 ms, 23.230 istek/sn, CPU 325 ms
- cpp-pool P=2000: 305 ms, 32.695 istek/sn, CPU 455 ms
- cpp-pool P=5000: 321 ms, 31.126 istek/sn, CPU 646 ms
- java-pool P=50: 7.069 ms, 1.415 istek/sn, CPU 1.183 ms
- java-pool P=100: 3.565 ms, 2.805 istek/sn, CPU 987 ms
- java-pool P=200: 1.822 ms, 5.486 istek/sn, CPU 857 ms
- java-pool P=500: 797 ms, 12.539 istek/sn, CPU 817 ms
- java-pool P=1000: 490 ms, 20.388 istek/sn, CPU 913 ms
- java-pool P=2000: 434 ms, 23.033 istek/sn, CPU 1.093 ms
- java-pool P=5000: 944 ms, 10.589 istek/sn, CPU 2.353 ms

## JFR CPU payları (jdk.ThreadCPULoad)

- java-pool-100000: Havuz işçileri %67,6
- java-pool-100000: JIT derleyici %21,7
- java-pool-100000: Diğer (örnekleyici, JFR, GC, servis) %8,7
- java-pool-100000: main (thread oluşturma) %2,0
- java-pt-10000: main (thread oluşturma) %48,0
- java-pt-10000: JIT derleyici %25,2
- java-pt-10000: Diğer (örnekleyici, JFR, GC, servis) %22,1
- java-pt-10000: İstek thread'leri %4,7
- java-vt-100000: Taşıyıcı thread'ler (ForkJoinPool) %71,7
- java-vt-100000: JIT derleyici %16,7
- java-vt-100000: Uyku zamanlayıcısı (delayScheduler) %6,4
- java-vt-100000: main (thread oluşturma) %4,3
- java-vt-100000: Diğer (örnekleyici, JFR, GC, servis) %0,8
