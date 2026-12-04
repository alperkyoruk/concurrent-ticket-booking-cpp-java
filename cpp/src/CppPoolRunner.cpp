#include "CppPoolRunner.hpp"

#include <condition_variable>
#include <latch>
#include <mutex>
#include <new>
#include <queue>
#include <string>
#include <system_error>
#include <thread>
#include <vector>

namespace bilet {

CppPoolRunner::CppPoolRunner(ResourceSampler& sampler, int poolSize)
    : sampler_(sampler), poolSize_(poolSize) {}

void CppPoolRunner::run(const std::vector<std::unique_ptr<Request>>& requests,
                        Venue& venue,
                        Metrics& metrics) {
    std::latch gate(1);
    std::vector<std::thread> workers;
    std::queue<const Request*> tasks;
    std::mutex queueMutex;
    std::condition_variable cv;
    bool stop = false;

    try {
        workers.reserve(static_cast<std::size_t>(poolSize_));
        for (int i = 0; i < poolSize_; ++i) {
            workers.emplace_back([&]() {
                while (true) {
                    const Request* req = nullptr;
                    {
                        std::unique_lock<std::mutex> lock(queueMutex);
                        cv.wait(lock, [&]() { return stop || !tasks.empty(); });
                        if (stop && tasks.empty()) return;
                        req = tasks.front();
                        tasks.pop();
                    }
                    executeTask(*req, venue, metrics, gate);
                }
            });
        }

        if (!workers.empty()) {
            std::lock_guard<std::mutex> lock(queueMutex);
            for (const auto& request : requests) {
                tasks.push(request.get());
            }
        }
        cv.notify_all();
    } catch (const std::system_error&) {
        metrics.recordError("thread_olusturulamadi:" + std::to_string(workers.size()));
    } catch (const std::bad_alloc&) {
        metrics.recordError("bellek_yetersiz");
    }

    try {
        sampler_.sample();
    } catch (...) {
    }
    gate.count_down(); // kapı açılmadan işçiler ilerleyemez

    {
        std::lock_guard<std::mutex> lock(queueMutex);
        stop = true;
    }
    cv.notify_all();

    for (auto& w : workers) {
        if (w.joinable()) {
            w.join();
        }
    }
}

} // namespace bilet
