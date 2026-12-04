#include "Request.hpp"

#include <chrono>
#include <thread>

namespace bilet {

Request::Request(int id, int targetSeat, int delayMs)
    : id_(id), targetSeat_(targetSeat), delayMs_(delayMs) {}

void Request::simulateDbLatency() const {
    std::this_thread::sleep_for(std::chrono::milliseconds(delayMs_));
}

} // namespace bilet
