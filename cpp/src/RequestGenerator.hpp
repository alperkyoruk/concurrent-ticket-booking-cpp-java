#pragma once

#include "Request.hpp"

#include <cstdint>
#include <memory>
#include <vector>

namespace bilet {

/** Deterministik iş yükü üretir. Java tarafıyla birebir aynı diziyi verir (SPEC §5). */
class RequestGenerator final {
public:
    RequestGenerator() = delete;

    static std::vector<std::unique_ptr<Request>> generate(int n, int seatCount, std::uint64_t seed);
};

} // namespace bilet
