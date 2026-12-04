#pragma once

#include "RequestRunner.hpp"
#include "ResourceSampler.hpp"

namespace bilet {

/** cpp-pool: sabit boyutlu thread havuzu (kendi yazdığımız). */
class CppPoolRunner final : public RequestRunner {
public:
    CppPoolRunner(ResourceSampler& sampler, int poolSize);

    void run(const std::vector<std::unique_ptr<Request>>& requests,
             Venue& venue,
             Metrics& metrics) override;

private:
    ResourceSampler& sampler_;
    int poolSize_;
};

} // namespace bilet
