#!/usr/bin/env bash
# Ölçüm script'i (SPEC §8). Yalnızca Linux'ta çalışır.
#
# Kullanım:  ./scripts/bench.sh
# Ayarlar (ortam değişkeni):
#   RUNS=3                      her ölçümün tekrar sayısı
#   NS="1000 10000 100000 1000000"
#   TIMEOUT=600                 tek koşu için saniye (SPEC §8: 10 dk)
#   MEM_MAX=12G                 her koşu bu bellek sınırıyla ayrı bir cgroup'ta çalışır
#                               (boş bırakılırsa sınırsız). Sınır aşılırsa yalnızca o koşu ölür.
#   SECTIONS="env build bos main kilit havuz jfr loc"   çalıştırılacak bölümler
set -uo pipefail
cd "$(dirname "$0")/.."

if [ "$(uname -s)" != "Linux" ]; then
    echo "bench.sh yalnızca Linux'ta çalışır (/proc, GNU time). Bu sistem: $(uname -s)" >&2
    exit 1
fi

RUNS=${RUNS:-3}
NS=${NS:-"1000 10000 100000 1000000"}
TIMEOUT=${TIMEOUT:-600}
MEM_MAX=${MEM_MAX-12G}
SECTIONS=${SECTIONS:-"env build bos main kilit havuz jfr loc"}

RES=results
mkdir -p "$RES" "$RES/jfr"
LOG="$RES/bench.log"
ERRLOG="$RES/stderr.log"

# JVM bayrakları sabit (SPEC §8.1). -Xlog: HotSpot uyarıları stdout'u bozmasın (SPEC §6).
JAVA_FLAGS=(-Xms512m -Xmx4g -Xlog:disable -Xlog:all=warning:stderr)
JAVA_JAR=java/bilet.jar
CPP_BIN=cpp/bilet

PROGRAM_HEADER="dil,model,istek,koltuk,havuz,kilit,kritik_ms,sure_ms,throughput_rps,cpu_ms,tepe_rss_mb,vm_hwm_mb,tepe_thread,basarili,basarisiz,durum,hata"
TIME_HEADER="zaman_toplam_sn,zaman_user_sn,zaman_sys_sn,zaman_maxrss_kb,ctx_gonullu,ctx_zorunlu"

log() { echo "[$(date '+%H:%M:%S')] $*" | tee -a "$LOG" >&2; }

has_section() { [[ " $SECTIONS " == *" $1 "* ]]; }

# Bellek sınırlı cgroup öneki (SPEC dışı güvenlik önlemi; env.txt'ye yazılır).
limit_prefix() {
    if [ -n "$MEM_MAX" ]; then
        # OOMPolicy=continue: çekirdek OOM'da yalnızca programı SIGKILL'ler (rc=137);
        # varsayılan "stop" tüm scope'a SIGTERM atıp rc=143 ve boş time sütunları bırakıyordu.
        printf '%s\0' systemd-run --scope -q -p "MemoryMax=$MEM_MAX" -p MemorySwapMax=0 -p OOMPolicy=continue --
    fi
}

# Bir modelin komutunu dizi olarak üretir.
program_cmd() {
    local model=$1
    if [[ $model == java-* ]]; then
        printf '%s\0' java "${JAVA_FLAGS[@]}" "${@:2}" -jar "$JAVA_JAR"
    else
        printf '%s\0' "$CPP_BIN"
    fi
}

# Tek bir koşu: program CSV satırı + GNU time sütunları -> $out dosyasına bir satır.
# Kullanım: run_one <çıktı.csv> <model> <istek> <koltuk> <havuz> <kilit> <kritik_ms> [ek JVM bayrakları...]
run_one() {
    local out=$1 model=$2 n=$3 k=$4 p=$5 lock=$6 crit=$7
    shift 7
    local dil=${model%%-*}
    local tfile
    tfile=$(mktemp)

    local -a prefix cmd
    mapfile -d '' prefix < <(limit_prefix)
    mapfile -d '' cmd < <(program_cmd "$model" "$@")

    local line rc
    line=$("${prefix[@]}" /usr/bin/time -f "%e,%U,%S,%M,%w,%c" -o "$tfile" \
        timeout "$TIMEOUT" "${cmd[@]}" --model "$model" --istek "$n" --koltuk "$k" \
        --havuz "$p" --kilit "$lock" --kritik-ms "$crit" 2>>"$ERRLOG")
    rc=$?
    # JFR, -Xlog:disable'a rağmen "[0.3s][info][jfr,startup] ..." satırlarını stdout'a yazar.
    # JVM unified log satırları '[' ile başlar; CSV satırı hiçbir zaman '[' ile başlamaz.
    line=$(printf '%s\n' "$line" | grep -v '^\[' || true)
    local timecols
    timecols=$(grep -E '^[0-9.]+,' "$tfile" | tail -1)
    timecols=${timecols:-,,,,,}  # time da öldürüldüyse sütun sayısı korunsun
    rm -f "$tfile"

    local havuz_col=0
    [[ $model == *-pool ]] && havuz_col=$p
    local nlines
    nlines=$(printf '%s' "$line" | grep -c '^' || true)

    if [ "$rc" -eq 124 ]; then
        # Süreç öldürüldü: satırı bench.sh yazar (SPEC §8.1).
        echo "$dil,$model,$n,$k,$havuz_col,$lock,$crit,,,,,,,,,HATA,timeout,,,,,," >>"$out"
    elif [ "$nlines" -ne 1 ]; then
        # Program satır yazamadan öldü (ör. bellek sınırında OOM, rc=137).
        local code="surec_oldu:$rc"
        [ "$rc" -eq 137 ] && code="oom_kill"
        echo "$dil,$model,$n,$k,$havuz_col,$lock,$crit,,,,,,,,,HATA,$code,$timecols" >>"$out"
    else
        echo "$line,$timecols" >>"$out"
    fi
    log "  $model N=$n K=$k P=$p kilit=$lock kritik=$crit rc=$rc -> $(tail -1 "$out" | cut -d, -f8,16,17)"
    sleep 1
}

ensure_header() {
    [ -s "$1" ] || echo "$PROGRAM_HEADER,$TIME_HEADER" >"$1"
}

section_env() {
    log "env: makine bilgisi -> $RES/env.txt"
    {
        echo "== tarih"; date -Is
        echo "== uname"; uname -a
        echo "== os"; grep -E '^(PRETTY_NAME|VERSION_ID)=' /etc/os-release
        echo "== sanallastirma"; systemd-detect-virt 2>/dev/null || echo bilinmiyor
        echo "== nproc"; nproc
        echo "== lscpu"; lscpu
        echo "== free -h"; free -h
        echo "== java -version"; java -version 2>&1
        echo "== g++ --version"; g++ --version | head -1
        echo "== JVM bayraklari"; echo "${JAVA_FLAGS[*]}"
        echo "== ulimit -u"; ulimit -u
        echo "== ulimit -s"; ulimit -s
        echo "== kernel.threads-max"; cat /proc/sys/kernel/threads-max
        echo "== kernel.pid_max"; cat /proc/sys/kernel/pid_max
        echo "== vm.max_map_count"; cat /proc/sys/vm/max_map_count
        echo "== vm.overcommit_memory"; cat /proc/sys/vm/overcommit_memory
        echo "== cgroup pids.max"; cat /sys/fs/cgroup/pids.max 2>/dev/null || echo yok
        echo "== bench ayarlari"
        echo "RUNS=$RUNS NS=\"$NS\" TIMEOUT=$TIMEOUT MEM_MAX=${MEM_MAX:-sinirsiz}"
        echo "Her kosu MemoryMax=${MEM_MAX:-sinirsiz} ve MemorySwapMax=0 olan ayri bir systemd scope'ta calisti."
    } >"$RES/env.txt" 2>&1
}

section_build() {
    log "build: temiz derleme x$RUNS -> $RES/derleme.csv"
    echo "dil,kosu,sure_sn" >"$RES/derleme.csv"
    local i t
    for i in $(seq 1 "$RUNS"); do
        t=$( { /usr/bin/time -f "%e" bash -c 'make -C cpp clean >/dev/null && make -C cpp >/dev/null'; } 2>&1 | tail -1)
        echo "cpp,$i,$t" >>"$RES/derleme.csv"
        t=$( { /usr/bin/time -f "%e" bash -c 'rm -rf java/out java/bilet.jar && java/build.sh >/dev/null'; } 2>&1 | tail -1)
        echo "java,$i,$t" >>"$RES/derleme.csv"
        log "  derleme $i: $(tail -2 "$RES/derleme.csv" | tr '\n' ' ')"
    done
}

section_bos() {
    log "bos: baslangic suresi ve bostaki bellek x$RUNS -> $RES/bos.csv"
    echo "dil,kosu,sure_sn,maxrss_kb,ctx_gonullu,ctx_zorunlu" >"$RES/bos.csv"
    local i t
    for i in $(seq 1 "$RUNS"); do
        t=$( { /usr/bin/time -f "%e,%M,%w,%c" java "${JAVA_FLAGS[@]}" -jar "$JAVA_JAR" --bos; } 2>&1 | tail -1)
        echo "java,$i,$t" >>"$RES/bos.csv"
        t=$( { /usr/bin/time -f "%e,%M,%w,%c" "$CPP_BIN" --bos; } 2>&1 | tail -1)
        echo "cpp,$i,$t" >>"$RES/bos.csv"
    done
    # GNU time'ın %e çözünürlüğü 10 ms; C++ açılışı bunun altında kaldığı için
    # başlangıç süresi ayrıca ns çözünürlükle 20 koşu ölçülür (ilk 2 koşu ısınma, atılır).
    log "bos: baslangic suresi (ns cozunurluk, 20 kosu) -> $RES/baslangic.csv"
    python3 - "$RES/baslangic.csv" "$JAVA_JAR" "$CPP_BIN" "${JAVA_FLAGS[@]}" <<'PY'
import subprocess, sys, time
out, jar, cpp, flags = sys.argv[1], sys.argv[2], sys.argv[3], sys.argv[4:]
cmds = {"java": ["java", *flags, "-jar", jar, "--bos"], "cpp": [cpp, "--bos"]}
with open(out, "w") as f:
    f.write("dil,kosu,sure_ms\n")
    for i in range(22):
        for dil, cmd in cmds.items():
            t = time.perf_counter_ns()
            subprocess.run(cmd, stdout=subprocess.DEVNULL, check=True)
            if i >= 2:
                f.write(f"{dil},{i - 1},{(time.perf_counter_ns() - t) / 1e6:.2f}\n")
PY
}

MODELS="java-vt java-pt java-pool cpp-thread cpp-pool"

section_main() {
    log "main: model x N x $RUNS -> $RES/raw.csv"
    ensure_header "$RES/raw.csv"
    local r n m
    # Koşular iç içe sıralanır (önce tüm modellerin 1. koşusu): zamanla değişen
    # arka plan yükü tek bir modele yığılmasın.
    for r in $(seq 1 "$RUNS"); do
        for n in $NS; do
            for m in $MODELS; do
                run_one "$RES/raw.csv" "$m" "$n" $(( n / 2 > 0 ? n / 2 : 1 )) 200 koltuk 0
            done
        done
    done
}

section_kilit() {
    log "kilit: N=10000, K x kilit x kritik x model x $RUNS -> $RES/kilit.csv"
    ensure_header "$RES/kilit.csv"
    local r k lock c m
    for r in $(seq 1 "$RUNS"); do
        for k in 5000 10; do
            for c in 0 1; do
                for lock in koltuk global yok; do
                    for m in $MODELS; do
                        run_one "$RES/kilit.csv" "$m" 10000 "$k" 200 "$lock" "$c"
                    done
                done
            done
        done
    done
}

section_havuz() {
    log "havuz: N=10000, havuz taramasi x $RUNS -> $RES/havuz.csv"
    ensure_header "$RES/havuz.csv"
    local r p m
    for r in $(seq 1 "$RUNS"); do
        for p in 50 100 200 500 1000 2000 5000; do
            for m in java-pool cpp-pool; do
                run_one "$RES/havuz.csv" "$m" 10000 5000 "$p" koltuk 0
            done
        done
    done
}

section_jfr() {
    log "jfr: CPU dagilimi kayitlari -> $RES/jfr/ (raw.csv'ye girmez)"
    ensure_header "$RES/jfr/jfr.csv"
    local spec model n
    for spec in "java-vt 100000" "java-pool 100000" "java-pt 10000"; do
        read -r model n <<<"$spec"
        rm -f "$RES/jfr/$model-$n.jfr"
        run_one "$RES/jfr/jfr.csv" "$model" "$n" $(( n / 2 )) 200 koltuk 0 \
            "-XX:StartFlightRecording:filename=$RES/jfr/$model-$n.jfr,settings=profile,jdk.ThreadCPULoad#period=100ms"
    done
}

section_loc() {
    log "loc: kod satiri -> $RES/cloc.txt"
    if command -v cloc >/dev/null; then
        cloc java/src cpp/src >"$RES/cloc.txt" 2>&1
    else
        echo "cloc yuklu degil" >"$RES/cloc.txt"
    fi
}

log "bench basladi: SECTIONS=\"$SECTIONS\" RUNS=$RUNS NS=\"$NS\" MEM_MAX=${MEM_MAX:-sinirsiz}"
has_section env && section_env
# Ölçümler her zaman güncel derlemeyle yapılır.
if has_section build; then
    section_build
else
    make -C cpp >/dev/null && java/build.sh >/dev/null
fi
for s in bos main kilit havuz jfr loc; do
    has_section "$s" && "section_$s"
done
log "bench bitti"
