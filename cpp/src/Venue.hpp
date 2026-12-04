#pragma once

#include "LockMode.hpp"
#include "Seat.hpp"
#include "SeatLock.hpp"

#include <memory>
#include <vector>

namespace bilet {

/** K koltuklu etkinlik salonu. Koltuk numaraları 0..K-1. Kilit düzenini burada kurar. */
class Venue final {
public:
    Venue(int seatCount, LockMode lockMode, int criticalMs);

    Seat& seat(int i) { return seats_[static_cast<std::size_t>(i)]; }
    int seatCount() const { return static_cast<int>(seats_.size()); }
    long long soldSeatCount() const;

private:
    std::vector<std::unique_ptr<SeatLock>> locks_; // MutexLock adresleri sabit kalmalı (SPEC §4)
    std::vector<Seat> seats_;
};

} // namespace bilet
