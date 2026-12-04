#pragma once

#include "Request.hpp"

namespace bilet {

class CancellationRequest final : public Request {
public:
    CancellationRequest(int id, int targetSeat, int delayMs);

    bool execute(Venue& venue) const override;
    Type type() const override { return Type::CANCELLATION; }
};

} // namespace bilet
