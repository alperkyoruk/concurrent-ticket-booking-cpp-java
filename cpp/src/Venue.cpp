#include "Venue.hpp"
#include "MutexLock.hpp"
#include "NoOpLock.hpp"

namespace bilet {

Venue::Venue(int seatCount, LockMode lockMode, int criticalMs) {
    seats_.reserve(static_cast<std::size_t>(seatCount));

    SeatLock* shared = nullptr;
    if (lockMode == LockMode::GLOBAL) {
        locks_.push_back(std::make_unique<MutexLock>());
        shared = locks_.back().get();
    } else if (lockMode == LockMode::NONE) {
        shared = &NoOpLock::instance();
    } else {
        locks_.reserve(static_cast<std::size_t>(seatCount));
    }

    for (int i = 0; i < seatCount; ++i) {
        SeatLock* lock = shared;
        if (lock == nullptr) {
            locks_.push_back(std::make_unique<MutexLock>());
            lock = locks_.back().get();
        }
        seats_.emplace_back(i, *lock, criticalMs);
    }
}

long long Venue::soldSeatCount() const {
    long long count = 0;
    for (const Seat& s : seats_) {
        if (s.isSold()) ++count;
    }
    return count;
}

} // namespace bilet
