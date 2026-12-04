#pragma once

#include "SeatLock.hpp"

namespace bilet {

/** Null Object: hiçbir şey yapmaz. Yalnızca kilit deneyindeki --kilit yok için. */
class NoOpLock final : public SeatLock {
public:
    static NoOpLock& instance() {
        static NoOpLock inst;
        return inst;
    }

    NoOpLock(const NoOpLock&) = delete;
    NoOpLock& operator=(const NoOpLock&) = delete;

    void lock() override {}
    void unlock() override {}

private:
    NoOpLock() = default;
};

} // namespace bilet
