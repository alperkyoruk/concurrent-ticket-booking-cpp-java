#!/usr/bin/env python3
"""bench.sh çıktılarından özet tablolar ve rapor grafiklerini üretir.

Kullanım:  python3 scripts/analiz.py [results]
Girdi:     results/raw.csv, kilit.csv, havuz.csv, bos.csv, derleme.csv, jfr/*.jfr (isteğe bağlı)
Çıktı:     results/ozet.csv, results/ozet.md, results/grafikler/*.png
Gerekenler: pandas, matplotlib (JFR payları için PATH'te `jfr` aracı)
"""
import json
import re
import shutil
import subprocess
import sys
from collections import Counter
from pathlib import Path

import matplotlib

matplotlib.use("Agg")
import matplotlib.pyplot as plt
import pandas as pd

RES = Path(sys.argv[1] if len(sys.argv) > 1 else "results")
OUT = RES / "grafikler"
OUT.mkdir(parents=True, exist_ok=True)

MODELS = ["java-vt", "java-pt", "java-pool", "cpp-thread", "cpp-pool"]
LABEL = {
    "java-vt": "Java virtual thread",
    "java-pt": "Java platform thread",
    "java-pool": "Java havuz (200)",
    "cpp-thread": "C++ std::thread",
    "cpp-pool": "C++ havuz (200)",
}
COLOR = {
    "java-vt": "#2a7de1",
    "java-pt": "#f07030",
    "java-pool": "#00b08a",
    "cpp-thread": "#f2a900",
    "cpp-pool": "#e87ba8",
}
MARKER = {"java-vt": "o", "java-pt": "s", "java-pool": "D", "cpp-thread": "^", "cpp-pool": "v"}
STYLE = {"java-vt": "-", "java-pt": "-", "java-pool": "-", "cpp-thread": "--", "cpp-pool": "--"}
NS = [1_000, 10_000, 100_000, 1_000_000]

plt.rcParams.update({
    "font.family": "DejaVu Sans",
    "font.size": 11,
    "axes.spines.top": False,
    "axes.spines.right": False,
    "axes.grid": True,
    "grid.color": "#e3e3e3",
    "axes.edgecolor": "#666666",
    "xtick.color": "#555555",
    "ytick.color": "#555555",
    "axes.titleweight": "bold",
    "axes.titlesize": 13,
    "axes.titlelocation": "left",
    "figure.dpi": 150,
    "axes.axisbelow": True,
})


def tr(x, nd=1):
    """Türkçe sayı biçimi: binlik nokta, ondalık virgül."""
    s = f"{x:,.{nd}f}"
    return s.replace(",", "X").replace(".", ",").replace("X", ".")


def nlabel(n):
    return {1_000: "1K", 10_000: "10K", 100_000: "100K", 1_000_000: "1M"}.get(n, str(n))


def kfmt(v, _pos=None):
    if v >= 1_000_000:
        return f"{v / 1_000_000:g}M"
    if v >= 1_000:
        return f"{v / 1_000:g}K"
    return f"{v:g}"


def save(fig, name, note=None):
    if note:
        fig.text(0.01, 0.01, note, fontsize=9, color="#666666", ha="left", va="bottom")
    fig.savefig(OUT / name, dpi=150)
    plt.close(fig)
    print("  grafik:", OUT / name)


def logx(ax):
    ax.set_xscale("log")
    ax.set_xticks(NS)
    ax.set_xticklabels([nlabel(n) for n in NS])
    ax.minorticks_off()
    ax.set_xlabel("Eşzamanlı istek sayısı (N, log ölçek)")


# ---------------------------------------------------------------- ana tur
raw = pd.read_csv(RES / "raw.csv")
ok = raw[raw.durum == "OK"].copy()
ok["cpu_yuzde"] = 100 * ok.cpu_ms / ok.sure_ms

ozet = (ok.groupby(["model", "istek"])
        .agg(kosu=("sure_ms", "size"),
             sure_ms=("sure_ms", "mean"), sure_std=("sure_ms", "std"),
             throughput=("throughput_rps", "mean"),
             cpu_ms=("cpu_ms", "mean"), cpu_yuzde=("cpu_yuzde", "mean"),
             tepe_rss_mb=("tepe_rss_mb", "mean"), vm_hwm_mb=("vm_hwm_mb", "mean"),
             tepe_thread=("tepe_thread", "max"),
             zaman_toplam_sn=("zaman_toplam_sn", "mean"),
             user_sn=("zaman_user_sn", "mean"), sys_sn=("zaman_sys_sn", "mean"),
             ctx_gonullu=("ctx_gonullu", "mean"), ctx_zorunlu=("ctx_zorunlu", "mean"))
        .reset_index())
hata = (raw[raw.durum != "OK"].groupby(["model", "istek", "hata"]).size()
        .rename("kosu").reset_index())
ozet.to_csv(RES / "ozet.csv", index=False)


def oz(model, n, col):
    r = ozet[(ozet.model == model) & (ozet.istek == n)]
    return None if r.empty else float(r[col].iloc[0])


def failed(model):
    return sorted(hata[hata.model == model].istek.unique())


def oom_marks(ax, yfrac=0.08):
    """OOM ile biten koşular için değer çizilmez; ilgili N'de tek bir notla belirtilir."""
    by_n = {}
    for m in MODELS:
        for n in failed(m):
            by_n.setdefault(n, []).append(LABEL[m])
    for n, names in by_n.items():
        ax.annotate("OOM (12 GB sınırı):\n" + "\n".join(names), xy=(n, yfrac),
                    xycoords=("data", "axes fraction"), xytext=(6, 0), textcoords="offset points",
                    ha="right", va="bottom", fontsize=8.5, color="#b00020",
                    bbox=dict(boxstyle="round,pad=0.3", fc="white", ec="#e0b0b8"))


def line_plot(ax, col, err=None):
    for m in MODELS:
        d = ozet[ozet.model == m].sort_values("istek")
        ax.errorbar(d.istek, d[col], yerr=None if err is None else d[err].fillna(0),
                    color=COLOR[m], marker=MARKER[m], ls=STYLE[m], lw=2.2, ms=7,
                    mec="white", capsize=3, label=LABEL[m])


# Grafik 1: süre
fig, ax = plt.subplots(figsize=(9.8, 5.1))
line_plot(ax, "sure_ms", "sure_std")
logx(ax)
ax.set_yscale("log")
ax.yaxis.set_major_formatter(plt.FuncFormatter(kfmt))
ax.set_ylabel("Toplam süre (ms, log ölçek)")
vt1m, pool1m = oz("java-vt", 1_000_000, "sure_ms"), oz("cpp-pool", 1_000_000, "sure_ms")
ax.set_title(f"Toplam süre: 1M istekte virtual thread {tr(vt1m / 1000)} sn, havuzlar {tr(pool1m / 1000, 0)} sn;\n"
             "OS thread modelleri 1M istekte 12 GB bellek sınırında öldü")
oom_marks(ax)
ax.legend(loc="upper left", bbox_to_anchor=(1.01, 1), frameon=False)
fig.subplots_adjust(left=0.08, right=0.74, top=0.86, bottom=0.17)
save(fig, "1_sure.png", "3 koşu ortalaması, hata çubukları std. OOM = koşu 12 GB cgroup sınırında çekirdek tarafından öldürüldü (değer yok).\n"
     "Java ve C++ havuz çizgileri neredeyse üst üste (ikisi de 200 thread'le aynı teorik sınırda).")

# Grafik 2: throughput
fig, ax = plt.subplots(figsize=(9.8, 4.9))
line_plot(ax, "throughput")
logx(ax)
ax.set_yscale("log")
ax.yaxis.set_major_formatter(plt.FuncFormatter(kfmt))
little = 200 / 0.035
ax.axhline(little, color="#888888", ls=":", lw=1.5)
ax.text(1_000_000, little * 1.1, f"Little Yasası: 200 / 35 ms ≈ {tr(little, 0)} istek/sn", fontsize=9, color="#555555", ha="right")
ax.set_ylabel("Throughput (istek/sn, log ölçek)")
ax.set_title(f"Throughput: virtual thread 1M'de {tr(oz('java-vt', 1_000_000, 'throughput') / 1000, 0)}K istek/sn, "
             "havuzlar Little Yasası sınırında")
oom_marks(ax, 0.6)
ax.legend(loc="upper left", bbox_to_anchor=(1.01, 1), frameon=False)
fig.subplots_adjust(left=0.08, right=0.74, top=0.9, bottom=0.13)
save(fig, "2_throughput.png")

# Grafik 3: tepe RSS
fig, ax = plt.subplots(figsize=(9.8, 4.9))
line_plot(ax, "tepe_rss_mb")
logx(ax)
ax.set_yscale("log")
ax.set_ylabel("Tepe RSS (MB, log ölçek)")
ax.yaxis.set_major_formatter(plt.FuncFormatter(lambda v, _p: f"{v:g}"))
ax.set_title(f"Tepe bellek: 100K'da Java platform thread {tr(oz('java-pt', 100_000, 'tepe_rss_mb') / 1024)} GB, "
             f"C++ havuzu {tr(oz('cpp-pool', 100_000, 'tepe_rss_mb'))} MB")
oom_marks(ax)
ax.legend(loc="upper left", bbox_to_anchor=(1.01, 1), frameon=False)
fig.subplots_adjust(left=0.08, right=0.74, top=0.9, bottom=0.13)
save(fig, "3_bellek.png")

# Grafik 4: istek başına bellek (VmHWM eğimi, en büyük iki başarılı N)
slopes = {}
for m in MODELS:
    d = ozet[ozet.model == m].sort_values("istek")
    a, b = d.iloc[-2], d.iloc[-1]
    slopes[m] = ((b.vm_hwm_mb - a.vm_hwm_mb) * 1024 / (b.istek - a.istek), nlabel(a.istek), nlabel(b.istek))
fig, ax = plt.subplots(figsize=(8, 3.9))
ys = list(range(len(MODELS)))[::-1]
for y, m in zip(ys, MODELS):
    v, a, b = slopes[m]
    ax.barh(y, v, color=COLOR[m], height=0.6)
    ax.text(v + 0.4, y, f"{tr(v, 2)} KB  ({a}→{b})", va="center", fontsize=10)
ax.set_yticks(ys)
ax.set_yticklabels([LABEL[m] for m in MODELS])
ax.grid(axis="y", visible=False)
ax.set_xlim(0, max(v for v, *_ in slopes.values()) * 1.35)
ax.set_xlabel("Ek istek başına bellek (KB, VmHWM eğimi)")
vt = slopes["java-vt"][0]
fig.suptitle(f"İstek başına bellek: C++ OS thread'i virtual thread'den {tr(slopes['cpp-thread'][0] / vt)}×,\n"
             f"Java platform thread'i {tr(slopes['java-pt'][0] / vt)}× pahalı",
             x=0.01, ha="left", fontweight="bold", fontsize=13)
fig.subplots_adjust(left=0.22, right=0.97, top=0.84, bottom=0.2)
save(fig, "4_istek_basina_bellek.png",
     "Eğim, modelin başarılı olduğu en büyük iki N arasında hesaplandı; istek nesnelerinin kendi belleği de dahildir.")

# Grafik 5: tepe thread
fig, ax = plt.subplots(figsize=(9.8, 5.1))
line_plot(ax, "tepe_thread")
logx(ax)
ax.set_yscale("log")
ax.yaxis.set_major_formatter(plt.FuncFormatter(kfmt))
ax.set_ylabel("Tepe OS thread sayısı (log ölçek)")
ax.set_title(f"Thread sayısı: virtual thread 1M isteği {int(oz('java-vt', 1_000_000, 'tepe_thread'))} OS thread'le taşıdı;\n"
             "OS thread modelleri her istek için bir thread açtı")
oom_marks(ax, 0.45)
ax.legend(loc="upper left", bbox_to_anchor=(1.01, 1), frameon=False)
fig.subplots_adjust(left=0.08, right=0.74, top=0.86, bottom=0.13)
save(fig, "5_thread.png")

# Grafik 6: CPU
fig, (a1, a2) = plt.subplots(1, 2, figsize=(10.9, 5.0))
line_plot(a1, "cpu_ms")
logx(a1)
a1.set_yscale("log")
a1.yaxis.set_major_formatter(plt.FuncFormatter(kfmt))
a1.set_ylabel("CPU zamanı (ms, user+sys, log ölçek)")
a1.set_title("Toplam CPU zamanı")
oom_marks(a1)
line_plot(a2, "cpu_yuzde")
logx(a2)
a2.set_ylabel("CPU kullanımı (%, 8 çekirdek = %800)")
a2.set_title("Ortalama CPU kullanımı (cpu_ms / sure_ms)")
h, l = a1.get_legend_handles_labels()
fig.legend(h, l, loc="lower center", ncol=3, frameon=False)
fig.suptitle(f"CPU: 1M istekte virtual thread {tr(oz('java-vt', 1_000_000, 'cpu_ms') / 1000, 0)} sn CPU harcadı, "
             f"C++ havuzu {tr(oz('cpp-pool', 1_000_000, 'cpu_ms') / 1000, 0)} sn",
             x=0.01, ha="left", fontweight="bold", fontsize=13)
fig.subplots_adjust(left=0.08, right=0.98, top=0.85, bottom=0.27, wspace=0.28)
save(fig, "6_cpu.png")

# Grafik 7: başlangıç, boştaki bellek, derleme
bos = pd.read_csv(RES / "bos.csv")
der = pd.read_csv(RES / "derleme.csv")
bas_path = RES / "baslangic.csv"  # ns çözünürlüklü başlangıç ölçümü (varsa)
bas = pd.read_csv(bas_path) if bas_path.exists() else None
fig, axs = plt.subplots(1, 3, figsize=(10.9, 3.9))
panels = []
if bas is not None:
    panels.append(("Başlangıç süresi\n(--bos, duvar saati)", "ms", bas.assign(v=bas.sure_ms)))
else:
    panels.append(("Başlangıç süresi\n(--bos, duvar saati)", "ms", bos.assign(v=bos.sure_sn * 1000)))
panels.append(("Boştaki bellek\n(--bos, max RSS)", "MB", bos.assign(v=bos.maxrss_kb / 1024)))
panels.append(("Temiz derleme süresi\n(make / javac + jar)", "sn", der.assign(v=der.sure_sn)))
summary7 = {}
for ax, (title, unit, d) in zip(axs, panels):
    g = d.groupby("dil").v.agg(["mean", "std"]).reindex(["cpp", "java"])
    summary7[title.split("\n")[0]] = g
    ax.bar(["C++", "Java"], g["mean"], yerr=g["std"].fillna(0), color="#2a7de1", width=0.55,
           capsize=4, error_kw={"ecolor": "#666666"})
    for i, v in enumerate(g["mean"]):
        ax.text(i, v + g["mean"].max() * 0.04, f"{tr(v, 1 if v >= 1 else 2)} {unit}", ha="center",
                fontweight="bold", fontsize=11)
    ax.set_ylim(0, g["mean"].max() * 1.3)
    ax.set_title(title, fontsize=12)
    ax.set_ylabel(unit)
    ax.grid(axis="x", visible=False)
s = {k: v["mean"] for k, v in summary7.items()}
b, m_, d_ = s["Başlangıç süresi"], s["Boştaki bellek"], s["Temiz derleme süresi"]
fig.suptitle(f"C++ {tr(b['java'] / b['cpp'], 0)}× hızlı başlıyor, boşta {tr(m_['java'] / m_['cpp'], 0)}× az bellek kullanıyor; "
             f"derlemede Java {tr(d_['cpp'] / d_['java'], 0)}× hızlı",
             x=0.01, ha="left", fontweight="bold", fontsize=13)
fig.subplots_adjust(left=0.06, right=0.99, top=0.76, bottom=0.08, wspace=0.35)
save(fig, "7_baslangic_derleme.png")

# ---------------------------------------------------------------- kilit deneyi
kil = pd.read_csv(RES / "kilit.csv")
kg = (kil.groupby(["koltuk", "kritik_ms", "kilit", "model"])
      .agg(sure_ms=("sure_ms", "mean"), hata=("durum", lambda s: int((s != "OK").sum())),
           kosu=("durum", "size")).reset_index())
kg.to_csv(RES / "kilit_ozet.csv", index=False)
LOCKS = ["koltuk", "global", "yok"]
LOCK_LABEL = {"koltuk": "koltuk başına kilit", "global": "tek global kilit", "yok": "kilit yok"}
LOCK_COLOR = {"koltuk": "#2a7de1", "global": "#f07030", "yok": "#bbbbbb"}
fig, axs = plt.subplots(1, 2, figsize=(10.9, 4.6), sharey=True)
for ax, (k, c) in zip(axs, [(5000, 0), (5000, 1)]):
    w = 0.26
    for j, lock in enumerate(LOCKS):
        d = kg[(kg.koltuk == k) & (kg.kritik_ms == c) & (kg.kilit == lock)].set_index("model").reindex(MODELS)
        xs = [i + (j - 1) * w for i in range(len(MODELS))]
        bars = ax.bar(xs, d.sure_ms, w, color=LOCK_COLOR[lock], label=LOCK_LABEL[lock])
        for x, bar_h, e, n in zip(xs, d.sure_ms, d.hata, d.kosu):
            if e:
                ax.text(x, bar_h * 1.15, f"HATA\n{e}/{n}", ha="center", fontsize=7, color="#b00020", fontweight="bold")
    ax.set_yscale("log")
    ax.yaxis.set_major_formatter(plt.FuncFormatter(kfmt))
    ax.set_xticks(range(len(MODELS)))
    ax.set_xticklabels([LABEL[m].replace(" thread", "\nthread").replace(" havuz", "\nhavuz").replace(" std::", "\nstd::")
                        for m in MODELS], fontsize=9)
    ax.grid(axis="x", visible=False)
    ax.set_title(f"Kritik bölge {c} ms (N=10K, K={k})", fontsize=12)
axs[0].set_ylabel("Süre (ms, log ölçek)")
h, l = axs[0].get_legend_handles_labels()
fig.legend(h, l, loc="lower center", ncol=3, frameon=False, bbox_to_anchor=(0.5, 0.06))
gl = kg[(kg.koltuk == 5000) & (kg.kritik_ms == 1) & (kg.kilit == "global")].sure_ms
fig.suptitle(f"Kilit: kritik bölge 1 ms olunca tek global kilit her modeli {tr(gl.min() / 1000)}–{tr(gl.max() / 1000)} sn'ye seriler",
             x=0.01, ha="left", fontweight="bold", fontsize=13)
fig.subplots_adjust(left=0.08, right=0.99, top=0.85, bottom=0.3, wspace=0.08)
save(fig, "8_kilit.png", "HATA = doğrulama başarısız (satılan koltuk sayısı tutmadı); kırmızı etiket hatalı koşu sayısını gösterir.")

# ---------------------------------------------------------------- havuz taraması
hv = pd.read_csv(RES / "havuz.csv")
hg = (hv.groupby(["model", "havuz"])
      .agg(sure_ms=("sure_ms", "mean"), sure_std=("sure_ms", "std"),
           throughput=("throughput_rps", "mean"), cpu_ms=("cpu_ms", "mean"),
           tepe_thread=("tepe_thread", "max"), tepe_rss_mb=("tepe_rss_mb", "mean"))
      .reset_index())
hg.to_csv(RES / "havuz_ozet.csv", index=False)
fig, ax = plt.subplots(figsize=(9.8, 4.9))
ps = sorted(hg.havuz.unique())
ax.plot(ps, [p / 0.035 for p in ps], color="#888888", ls=":", lw=1.8, label="Little Yasası: λ = P / 35 ms")
for m in ["java-pool", "cpp-pool"]:
    d = hg[hg.model == m].sort_values("havuz")
    ax.plot(d.havuz, d.throughput, color=COLOR[m], marker=MARKER[m], ls=STYLE[m], lw=2.2, ms=7, mec="white", label=LABEL[m].replace(" (200)", ""))
ax.set_xscale("log")
ax.set_yscale("log")
ax.set_xticks(ps)
ax.set_xticklabels([str(p) for p in ps])
ax.minorticks_off()
ax.yaxis.set_major_formatter(plt.FuncFormatter(kfmt))
ax.set_xlabel("Havuz boyutu (P, log ölçek)")
ax.set_ylabel("Throughput (istek/sn, log ölçek)")
jp = hg[(hg.model == "java-pool")].set_index("havuz").throughput
cp = hg[(hg.model == "cpp-pool")].set_index("havuz").throughput
ax.set_title(f"Havuz taraması (N=10K): P≤500'de iki dil teoriyle örtüşüyor;\n"
             f"P=5000'de C++ {tr(cp[5000] / 1000)}K, Java {tr(jp[5000] / 1000)}K istek/sn")
ax.legend(loc="upper left", frameon=False)
fig.subplots_adjust(left=0.09, right=0.97, top=0.86, bottom=0.13)
save(fig, "9_havuz.png")

# ---------------------------------------------------------------- JFR CPU payları
jfr_rows = []
if shutil.which("jfr"):
    def group(name):
        if name.startswith("ForkJoinPool") and "delayScheduler" in name:
            return "Uyku zamanlayıcısı (delayScheduler)"
        if name.startswith("ForkJoinPool"):
            return "Taşıyıcı thread'ler (ForkJoinPool)"
        if name.startswith("pool-"):
            return "Havuz işçileri"
        if re.fullmatch(r"Thread-\d+", name):
            return "İstek thread'leri"
        if "CompilerThread" in name:
            return "JIT derleyici"
        if name == "main":
            return "main (thread oluşturma)"
        return "Diğer (örnekleyici, JFR, GC, servis)"

    for f in sorted((RES / "jfr").glob("*.jfr")):
        out = subprocess.run(["jfr", "print", "--json", "--events", "jdk.ThreadCPULoad", str(f)],
                             capture_output=True, text=True, check=True).stdout
        c = Counter()
        for e in json.loads(out)["recording"]["events"]:
            v = e["values"]
            t = v.get("eventThread") or {}
            c[group(t.get("javaName") or t.get("osName") or "?")] += v["user"] + v["system"]
        tot = sum(c.values())
        for g, x in c.most_common():
            jfr_rows.append({"kayit": f.stem, "grup": g, "pay_yuzde": round(100 * x / tot, 1)})
    pd.DataFrame(jfr_rows).to_csv(RES / "jfr" / "jfr_paylar.csv", index=False)

# ---------------------------------------------------------------- Markdown özet
with open(RES / "ozet.md", "w") as fh:
    fh.write("# Ölçüm özeti (3 koşu ortalaması)\n\n## Ana tur\n\n")
    fh.write("| Model | N | Süre (ms) | Throughput | CPU (ms) | CPU % | Tepe RSS (MB) | Tepe thread |\n|---|---|---|---|---|---|---|---|\n")
    for m in MODELS:
        for n in NS:
            r = ozet[(ozet.model == m) & (ozet.istek == n)]
            if r.empty:
                hh = hata[(hata.model == m) & (hata.istek == n)]
                fh.write(f"| {m} | {nlabel(n)} | HATA: {', '.join(hh.hata)} | | | | | |\n")
                continue
            r = r.iloc[0]
            fh.write(f"| {m} | {nlabel(n)} | {tr(r.sure_ms, 0)} ± {tr(r.sure_std, 0)} | {tr(r.throughput, 0)} | "
                     f"{tr(r.cpu_ms, 0)} | {tr(r.cpu_yuzde, 0)} | {tr(r.tepe_rss_mb)} | {int(r.tepe_thread)} |\n")
    fh.write("\n## Kilit deneyi (N=10K, süre ms)\n\n")
    pv = kg.pivot_table(index=["koltuk", "kritik_ms", "kilit"], columns="model", values="sure_ms")[MODELS]
    fh.write("| K | kritik_ms | kilit | " + " | ".join(MODELS) + " |\n|" + "---|" * (3 + len(MODELS)) + "\n")
    for (k, c, lock), r in pv.iterrows():
        fh.write(f"| {k} | {c} | {lock} | " + " | ".join(tr(v, 0) for v in r) + " |\n")
    fh.write("\n\n## Havuz taraması (N=10K)\n\n")
    for _, r in hg.iterrows():
        fh.write(f"- {r.model} P={r.havuz}: {tr(r.sure_ms, 0)} ms, {tr(r.throughput, 0)} istek/sn, CPU {tr(r.cpu_ms, 0)} ms\n")
    if jfr_rows:
        fh.write("\n## JFR CPU payları (jdk.ThreadCPULoad)\n\n")
        for r in jfr_rows:
            fh.write(f"- {r['kayit']}: {r['grup']} %{tr(r['pay_yuzde'])}\n")
print("ozet:", RES / "ozet.csv", RES / "ozet.md")
