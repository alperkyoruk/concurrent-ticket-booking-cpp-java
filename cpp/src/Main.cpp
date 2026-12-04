#include "LockMode.hpp"
#include "Metrics.hpp"
#include "Request.hpp"
#include "RequestGenerator.hpp"
#include "RequestRunner.hpp"
#include "ResourceSampler.hpp"
#include "RunnerFactory.hpp"
#include "Venue.hpp"

#include <algorithm>
#include <chrono>
#include <cstdint>
#include <iomanip>
#include <iostream>
#include <locale>
#include <sstream>
#include <stdexcept>
#include <string>
#include <vector>

namespace {

using namespace bilet;

struct Options {
    std::string model;
    int requests = 10'000;
    int seats = -1;
    int poolSize = 200;
    std::uint64_t seed = 42;
    LockMode lockMode = LockMode::SEAT;
    int criticalMs = 0;
    bool idle = false;
    int dump = -1;
};

std::string requireValue(int argc, char* argv[], int& i) {
    if (i + 1 >= argc) {
        throw std::invalid_argument(std::string(argv[i]) + " icin deger eksik");
    }
    return argv[++i];
}

int parseNonNegativeInt(int argc, char* argv[], int& i) {
    std::string flag = argv[i];
    std::string s = requireValue(argc, argv, i);
    try {
        std::size_t pos = 0;
        int v = std::stoi(s, &pos);
        if (pos != s.size() || v < 0) {
            throw std::invalid_argument("");
        }
        return v;
    } catch (const std::exception&) {
        throw std::invalid_argument(flag + " gecersiz tamsayi: " + s);
    }
}

int parsePositiveInt(int argc, char* argv[], int& i) {
    std::string flag = argv[i];
    int v = parseNonNegativeInt(argc, argv, i);
    if (v < 1) {
        throw std::invalid_argument(flag + " pozitif tamsayi olmali: " + std::to_string(v));
    }
    return v;
}

std::uint64_t parseUnsignedLong(int argc, char* argv[], int& i) {
    std::string flag = argv[i];
    std::string s = requireValue(argc, argv, i);
    if (s.empty() || s[0] == '-') {
        throw std::invalid_argument(flag + " gecersiz isaretsiz tamsayi: " + s);
    }
    try {
        std::size_t pos = 0;
        std::uint64_t v = std::stoull(s, &pos);
        if (pos != s.size()) {
            throw std::invalid_argument("");
        }
        return v;
    } catch (const std::exception&) {
        throw std::invalid_argument(flag + " gecersiz isaretsiz tamsayi: " + s);
    }
}

Options parseArgs(int argc, char* argv[]) {
    Options o;
    for (int i = 1; i < argc; ++i) {
        std::string arg = argv[i];
        if (arg == "--model") {
            o.model = requireValue(argc, argv, i);
        } else if (arg == "--istek") {
            o.requests = parsePositiveInt(argc, argv, i);
        } else if (arg == "--koltuk") {
            o.seats = parsePositiveInt(argc, argv, i);
        } else if (arg == "--havuz") {
            o.poolSize = parsePositiveInt(argc, argv, i);
        } else if (arg == "--seed") {
            o.seed = parseUnsignedLong(argc, argv, i);
        } else if (arg == "--kilit") {
            o.lockMode = lockModeFromCli(requireValue(argc, argv, i));
        } else if (arg == "--kritik-ms") {
            o.criticalMs = parseNonNegativeInt(argc, argv, i);
        } else if (arg == "--dokum") {
            o.dump = parsePositiveInt(argc, argv, i);
        } else if (arg == "--bos") {
            o.idle = true;
        } else {
            throw std::invalid_argument("bilinmeyen arguman: " + arg);
        }
    }

    if (!o.idle && o.dump < 0) {
        if (o.model.empty()) {
            throw std::invalid_argument("--model gerekli");
        }
        if (!RunnerFactory::isValidModel(o.model)) {
            throw std::invalid_argument("bilinmeyen model: " + o.model);
        }
    }

    if (o.seats < 0) {
        o.seats = std::max(1, o.requests / 2);
    }
    return o;
}

void printDump(const std::vector<std::unique_ptr<Request>>& requests) {
    std::ostringstream oss;
    oss.imbue(std::locale::classic());
    for (const auto& r : requests) {
        oss << Request::typeCode(r->type()) << ','
            << r->targetSeat() << ','
            << r->delayMs() << '\n';
    }
    std::cout << oss.str();
}

/** SPEC §7 değişmezleri. */
bool validate(const Metrics& m, const Venue& venue, int n) {
    bool totalsMatch = m.completed() == n;
    bool seatsMatch =
        venue.soldSeatCount() == m.successfulReservations() - m.successfulCancellations();
    return totalsMatch && seatsMatch;
}

std::string formatMb(long long kb) {
    if (kb < 0) return "-1";
    std::ostringstream oss;
    oss.imbue(std::locale::classic());
    oss << std::fixed << std::setprecision(1) << (static_cast<double>(kb) / 1024.0);
    return oss.str();
}

std::string csvLine(const Options& o,
                    long long durationNs,
                    long long cpuNs,
                    const Metrics& m,
                    const std::string& error) {
    double seconds = static_cast<double>(durationNs) / 1e9;
    double throughput = seconds > 0.0 ? static_cast<double>(m.completed()) / seconds : 0.0;
    int poolSize = RunnerFactory::usesPool(o.model) ? o.poolSize : 0;

    std::ostringstream oss;
    oss.imbue(std::locale::classic());
    oss << "cpp,"
        << o.model << ','
        << o.requests << ','
        << o.seats << ','
        << poolSize << ','
        << toCliName(o.lockMode) << ','
        << o.criticalMs << ','
        << (durationNs / 1'000'000) << ','
        << std::fixed << std::setprecision(1) << throughput << ','
        << (cpuNs / 1'000'000) << ','
        << formatMb(m.peakRssKb()) << ','
        << formatMb(m.vmHwmKb()) << ','
        << m.peakThreads() << ','
        << m.successful() << ','
        << m.failed() << ','
        << (error.empty() ? "OK" : "HATA") << ','
        << error;
    return oss.str();
}

} // namespace

int main(int argc, char* argv[]) {
    Options o;
    try {
        o = parseArgs(argc, argv);
    } catch (const std::exception& e) {
        std::cerr << "hata: " << e.what() << '\n';
        std::cerr << "kullanim: ./bilet --model cpp-thread|cpp-pool"
                  << " [--istek N] [--koltuk K] [--havuz P] [--seed S]"
                  << " [--kilit koltuk|global|yok] [--kritik-ms C] [--bos] [--dokum M]\n";
        return 2;
    }

    if (o.idle) return 0;

    if (o.dump >= 0) {
        printDump(RequestGenerator::generate(o.dump, o.seats, o.seed));
        return 0;
    }

    Venue venue(o.seats, o.lockMode, o.criticalMs);
    auto requests = RequestGenerator::generate(o.requests, o.seats, o.seed);
    Metrics metrics;
    ResourceSampler sampler;
    auto runner = RunnerFactory::create(o.model, o.poolSize, sampler);

    sampler.start();
    long long cpu0 = ResourceSampler::processCpuTimeNs();
    auto t0 = std::chrono::steady_clock::now();
    runner->run(requests, venue, metrics);
    long long durationNs = std::chrono::duration_cast<std::chrono::nanoseconds>(
                               std::chrono::steady_clock::now() - t0)
                               .count();
    long long cpuNs = ResourceSampler::processCpuTimeNs() - cpu0;
    sampler.stop(metrics);

    std::string error = metrics.error();
    if (error.empty() && !validate(metrics, venue, o.requests)) {
        error = "dogrulama";
    }
    std::cout << csvLine(o, durationNs, cpuNs, metrics, error) << '\n';
    return 0;
}
