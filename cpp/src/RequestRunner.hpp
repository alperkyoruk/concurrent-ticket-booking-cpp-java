#pragma once

#include "Metrics.hpp"
#include "Request.hpp"
#include "Venue.hpp"

#include <latch>
#include <memory>
#include <new>
#include <vector>

namespace bilet {

/** Eşzamanlılık modeli (Strategy deseni). Hata olursa kodu Metrics'e yazılır. */
class RequestRunner {
public:
    virtual ~RequestRunner() = default;

    virtual void run(const std::vector<std::unique_ptr<Request>>& requests,
                     Venue& venue,
                     Metrics& metrics) = 0;

protected:
    /**
     * Tek bir isteği çalıştıran yardımcı: önce başlangıç kapısında bekler,
     * sonra isteği çalıştırıp sonucu kaydeder. Request kapıdan habersizdir.
     */
    static void executeTask(const Request& request,
                            Venue& venue,
                            Metrics& metrics,
                            std::latch& gate) {
        gate.wait();
        try {
            bool success = request.execute(venue);
            metrics.record(request.type(), success);
        } catch (const std::bad_alloc&) {
            metrics.recordError("bellek_yetersiz");
        }
    }
};

} // namespace bilet
