#include "RequestGenerator.hpp"
#include "CancellationRequest.hpp"
#include "ReservationRequest.hpp"

namespace bilet {

namespace {

/** SplitMix64; dilin kendi RNG'si yerine elle yazıldı (SPEC §5). */
class SplitMix64 final {
public:
    explicit SplitMix64(std::uint64_t seed) : state_(seed) {}

    std::uint64_t next() {
        state_ += 0x9E3779B97F4A7C15ULL;
        std::uint64_t z = state_;
        z = (z ^ (z >> 30)) * 0xBF58476D1CE4E5B9ULL;
        z = (z ^ (z >> 27)) * 0x94D049BB133111EBULL;
        return z ^ (z >> 31);
    }

private:
    std::uint64_t state_;
};

} // namespace

std::vector<std::unique_ptr<Request>> RequestGenerator::generate(
        int n, int seatCount, std::uint64_t seed) {
    SplitMix64 rng(seed);
    std::vector<std::unique_ptr<Request>> requests;
    requests.reserve(static_cast<std::size_t>(n));
    const auto k = static_cast<std::uint64_t>(seatCount);

    for (int i = 0; i < n; ++i) {
        std::uint64_t r1 = rng.next();
        std::uint64_t r2 = rng.next();
        std::uint64_t r3 = rng.next();

        bool reservation = (r1 % 100) < 90;
        int targetSeat = static_cast<int>(r2 % k);
        int delayMs = 20 + static_cast<int>(r3 % 31);

        if (reservation) {
            requests.push_back(std::make_unique<ReservationRequest>(i, targetSeat, delayMs));
        } else {
            requests.push_back(std::make_unique<CancellationRequest>(i, targetSeat, delayMs));
        }
    }
    return requests;
}

} // namespace bilet
