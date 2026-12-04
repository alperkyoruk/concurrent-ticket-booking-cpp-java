#include "Metrics.hpp"

namespace bilet {

void Metrics::record(Request::Type type, bool success) {
    if (!success) {
        failed_.fetch_add(1, std::memory_order_relaxed);
    } else if (type == Request::Type::RESERVATION) {
        successfulReservations_.fetch_add(1, std::memory_order_relaxed);
    } else {
        successfulCancellations_.fetch_add(1, std::memory_order_relaxed);
    }
}

void Metrics::recordError(const std::string& code) {
    std::lock_guard<std::mutex> lock(errorMutex_);
    if (error_.empty()) {
        error_ = code;
    }
}

void Metrics::setResources(long long peakRssKb, long long vmHwmKb, long long peakThreads) {
    peakRssKb_ = peakRssKb;
    vmHwmKb_ = vmHwmKb;
    peakThreads_ = peakThreads;
}

std::string Metrics::error() const {
    std::lock_guard<std::mutex> lock(errorMutex_);
    return error_;
}

} // namespace bilet
