#pragma once

#include "Request.hpp"

namespace bilet {

class ReservationRequest final : public Request {
public:
    ReservationRequest(int id, int targetSeat, int delayMs);

    bool execute(Venue& venue) const override;
    Type type() const override { return Type::RESERVATION; }
};

} // namespace bilet
