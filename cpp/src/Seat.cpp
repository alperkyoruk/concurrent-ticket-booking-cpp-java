#include "Seat.hpp"
#include "LockGuard.hpp"

#include <chrono>
#include <thread>

namespace bilet {

Seat::Seat(int number, SeatLock& lock, int criticalMs)
    : number_(number), lock_(&lock), criticalMs_(criticalMs) {}

bool Seat::tryReserve() {
    LockGuard guard(*lock_);
    bool wasSold = sold_;
    simulateCriticalSection();
    if (wasSold) return false;
    sold_ = true;
    return true;
}

bool Seat::tryCancel() {
    LockGuard guard(*lock_);
    bool wasSold = sold_;
    simulateCriticalSection();
    if (!wasSold) return false;
    sold_ = false;
    return true;
}

bool Seat::isSold() const {
    LockGuard guard(*lock_);
    return sold_;
}

void Seat::simulateCriticalSection() const {
    if (criticalMs_ > 0) {
        std::this_thread::sleep_for(std::chrono::milliseconds(criticalMs_));
    }
}

} // namespace bilet
