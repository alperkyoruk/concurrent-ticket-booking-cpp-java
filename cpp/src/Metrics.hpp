#pragma once

#include "Request.hpp"

#include <atomic>
#include <mutex>
#include <string>

namespace bilet {

/** Koşu sonuçları. Sayaçlar istek thread'lerinden eşzamanlı yazılır. */
class Metrics final {
public:
    void record(Request::Type type, bool success);

    /** İlk yazılan hata kodu kazanır. */
    void recordError(const std::string& code);

    void setResources(long long peakRssKb, long long vmHwmKb, long long peakThreads);

    long long successfulReservations() const { return successfulReservations_.load(); }
    long long successfulCancellations() const { return successfulCancellations_.load(); }
    long long successful() const { return successfulReservations() + successfulCancellations(); }
    long long failed() const { return failed_.load(); }
    long long completed() const { return successful() + failed(); }

    std::string error() const;
    long long peakRssKb() const { return peakRssKb_; }
    long long vmHwmKb() const { return vmHwmKb_; }
    long long peakThreads() const { return peakThreads_; }

private:
    std::atomic<long long> successfulReservations_{0};
    std::atomic<long long> successfulCancellations_{0};
    std::atomic<long long> failed_{0};

    mutable std::mutex errorMutex_;
    std::string error_;

    long long peakRssKb_ = -1;
    long long vmHwmKb_ = -1;
    long long peakThreads_ = -1;
};

} // namespace bilet
