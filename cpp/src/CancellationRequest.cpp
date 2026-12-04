#include "CancellationRequest.hpp"
#include "Venue.hpp"

namespace bilet {

CancellationRequest::CancellationRequest(int id, int targetSeat, int delayMs)
    : Request(id, targetSeat, delayMs) {}

bool CancellationRequest::execute(Venue& venue) const {
    simulateDbLatency();
    return venue.seat(targetSeat()).tryCancel();
}

} // namespace bilet
