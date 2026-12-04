#pragma once

#include "SeatLock.hpp"

namespace bilet {

/** Tek bir koltuk. Kilidi Venue verir: kendi kilidi, paylaşılan kilit ya da hiç. */
class Seat final {
public:
    Seat(int number, SeatLock& lock, int criticalMs);

    bool tryReserve();
    bool tryCancel();
    bool isSold() const;

    int number() const { return number_; }

private:
    /** Okuma ile yazma arası: veritabanına yazmayı simüle eder (SPEC §3). */
    void simulateCriticalSection() const;

    int number_;
    SeatLock* lock_;
    int criticalMs_;
    bool sold_ = false; // --kilit yok dışında yalnızca kilit tutulurken değişir (SPEC §7)
};

} // namespace bilet
