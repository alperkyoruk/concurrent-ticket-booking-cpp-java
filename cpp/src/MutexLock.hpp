#pragma once

#include "SeatLock.hpp"
#include <mutex>

namespace bilet {

/** Gerçek kilit: std::mutex sarar. */
class MutexLock final : public SeatLock {
public:
    MutexLock() = default;
    MutexLock(const MutexLock&) = delete;
    MutexLock& operator=(const MutexLock&) = delete;

    void lock() override { mutex_.lock(); }
    void unlock() override { mutex_.unlock(); }

private:
    std::mutex mutex_;
};

} // namespace bilet
