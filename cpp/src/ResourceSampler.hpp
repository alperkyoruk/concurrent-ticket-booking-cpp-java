#pragma once

#include "Metrics.hpp"

#include <atomic>
#include <condition_variable>
#include <mutex>
#include <thread>

namespace bilet {

/**
 * Ayrı bir thread'de her 20 ms'de /proc/self/status okur ve
 * VmRSS ile Threads alanlarının tepesini tutar. /proc yoksa (macOS) değerler -1 kalır.
 */
class ResourceSampler final {
public:
    ResourceSampler();
    ~ResourceSampler();

    ResourceSampler(const ResourceSampler&) = delete;
    ResourceSampler& operator=(const ResourceSampler&) = delete;

    void start();

    /** Tek bir örnek alır. Örnekleyici thread'inden ve RequestRunner'dan çağrılabilir. */
    void sample();

    /** Örneklemeyi durdurur, son bir örnek alır ve sonuçları metriklere yazar. */
    void stop(Metrics& metrics);

    /**
     * Sürecin toplam CPU zamanı (user + sys, tüm thread'ler), ns.
     * macOS'ta da çalışır. Main bunu sure_ms ile aynı pencerede fark olarak ölçer.
     */
    static long long processCpuTimeNs();

private:
    static void updateMax(std::atomic<long long>& target, long long value);
    static long long parseStatusValue(const std::string& line);

    bool supported_ = false;
    std::atomic<long long> peakRssKb_{-1};
    std::atomic<long long> peakThreads_{-1};

    std::mutex mutex_;
    std::condition_variable cv_;
    bool running_ = false;
    std::thread thread_;
};

} // namespace bilet
