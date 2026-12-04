#pragma once

#include "SeatLock.hpp"

namespace bilet {

/**
 * RAII kilit bekçisi (yalnızca C++): yapıcıda lock(), yıkıcıda unlock().
 * Java aynı işi try/finally ile yapar (SPEC §4).
 */
class LockGuard final {
public:
    explicit LockGuard(SeatLock& lock) : lock_(lock) {
        lock_.lock();
    }

    ~LockGuard() {
        lock_.unlock();
    }

    LockGuard(const LockGuard&) = delete;
    LockGuard& operator=(const LockGuard&) = delete;

private:
    SeatLock& lock_;
};

} // namespace bilet
