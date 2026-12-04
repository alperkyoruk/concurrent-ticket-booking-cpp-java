#pragma once

namespace bilet {

/**
 * Koltuk kilidi politikası (Strategy).
 */
class SeatLock {
public:
    virtual ~SeatLock() = default;
    virtual void lock() = 0;
    virtual void unlock() = 0;
};

} // namespace bilet
