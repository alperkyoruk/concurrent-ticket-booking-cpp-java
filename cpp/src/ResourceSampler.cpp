#include "ResourceSampler.hpp"

#include <chrono>
#include <ctime>
#include <fstream>
#include <sstream>
#include <string>

namespace bilet {

namespace {
constexpr const char* STATUS_PATH = "/proc/self/status";
constexpr auto PERIOD = std::chrono::milliseconds(20);
} // namespace

ResourceSampler::ResourceSampler() {
    std::ifstream probe(STATUS_PATH);
    supported_ = probe.good();
}

ResourceSampler::~ResourceSampler() {
    if (thread_.joinable()) {
        {
            std::lock_guard<std::mutex> lock(mutex_);
            running_ = false;
        }
        cv_.notify_all();
        thread_.join();
    }
}

void ResourceSampler::start() {
    if (!supported_) return;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        running_ = true;
    }
    thread_ = std::thread([this]() {
        std::unique_lock<std::mutex> lock(mutex_);
        while (running_) {
            lock.unlock();
            sample();
            lock.lock();
            if (!running_) break;
            cv_.wait_for(lock, PERIOD, [this]() { return !running_; });
        }
    });
}

void ResourceSampler::sample() {
    if (!supported_) return;
    std::ifstream file(STATUS_PATH);
    if (!file.is_open()) return;

    std::string line;
    while (std::getline(file, line)) {
        if (line.rfind("VmRSS:", 0) == 0) {
            updateMax(peakRssKb_, parseStatusValue(line));
        } else if (line.rfind("Threads:", 0) == 0) {
            updateMax(peakThreads_, parseStatusValue(line));
        }
    }
}

void ResourceSampler::stop(Metrics& metrics) {
    if (!supported_) return;
    {
        std::lock_guard<std::mutex> lock(mutex_);
        running_ = false;
    }
    cv_.notify_all();
    if (thread_.joinable()) {
        thread_.join();
    }
    sample();

    long long vmHwmKb = -1;
    std::ifstream file(STATUS_PATH);
    std::string line;
    while (std::getline(file, line)) {
        if (line.rfind("VmHWM:", 0) == 0) {
            vmHwmKb = parseStatusValue(line);
            break;
        }
    }
    metrics.setResources(peakRssKb_.load(), vmHwmKb, peakThreads_.load());
}

long long ResourceSampler::processCpuTimeNs() {
    struct timespec ts {};
    if (clock_gettime(CLOCK_PROCESS_CPUTIME_ID, &ts) != 0) {
        return 0;
    }
    return static_cast<long long>(ts.tv_sec) * 1'000'000'000LL
         + static_cast<long long>(ts.tv_nsec);
}

void ResourceSampler::updateMax(std::atomic<long long>& target, long long value) {
    long long current = target.load(std::memory_order_relaxed);
    while (value > current &&
           !target.compare_exchange_weak(current, value, std::memory_order_relaxed)) {
    }
}

long long ResourceSampler::parseStatusValue(const std::string& line) {
    // "VmRSS:\t  12345 kB" -> 12345
    std::istringstream iss(line);
    std::string label;
    long long value = -1;
    iss >> label >> value;
    return value;
}

} // namespace bilet
