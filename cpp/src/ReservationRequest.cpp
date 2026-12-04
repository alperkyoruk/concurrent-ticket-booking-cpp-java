#include "ReservationRequest.hpp"
#include "Venue.hpp"

namespace bilet {

ReservationRequest::ReservationRequest(int id, int targetSeat, int delayMs)
    : Request(id, targetSeat, delayMs) {}

bool ReservationRequest::execute(Venue& venue) const {
    simulateDbLatency();
    return venue.seat(targetSeat()).tryReserve();
}

} // namespace bilet
