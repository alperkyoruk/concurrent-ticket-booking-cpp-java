#include "CppThreadRunner.hpp"

#include <latch>
#include <new>
#include <string>
#include <system_error>
#include <thread>
#include <vector>

namespace bilet {

CppThreadRunner::CppThreadRunner(ResourceSampler& sampler)
    : sampler_(sampler) {}

void CppThreadRunner::run(const std::vector<std::unique_ptr<Request>>& requests,
                          Venue& venue,
                          Metrics& metrics) {
    std::latch gate(1);
    std::vector<std::thread> threads; // try dışında tutulur; yoksa yıkıcı std::terminate çağırır

    try {
        threads.reserve(requests.size());
        for (const auto& request : requests) {
            threads.emplace_back([&request, &venue, &metrics, &gate]() {
                executeTask(*request, venue, metrics, gate);
            });
        }
    } catch (const std::system_error&) {
        metrics.recordError("thread_olusturulamadi:" + std::to_string(threads.size()));
    } catch (const std::bad_alloc&) {
        metrics.recordError("bellek_yetersiz");
    }

    try {
        sampler_.sample(); // tepe: tüm thread'ler kapıda bekliyor
    } catch (...) {
    }
    gate.count_down(); // ne olursa olsun açılmalı, yoksa join kilitlenir

    for (auto& t : threads) {
        if (t.joinable()) {
            t.join();
        }
    }
}

} // namespace bilet
