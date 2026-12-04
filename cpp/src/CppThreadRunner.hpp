#pragma once

#include "RequestRunner.hpp"
#include "ResourceSampler.hpp"

namespace bilet {

/** cpp-thread: her isteğe bir std::thread (OS thread'i). Stack boyutu varsayılan bırakılır. */
class CppThreadRunner final : public RequestRunner {
public:
    explicit CppThreadRunner(ResourceSampler& sampler);

    void run(const std::vector<std::unique_ptr<Request>>& requests,
             Venue& venue,
             Metrics& metrics) override;

private:
    ResourceSampler& sampler_;
};

} // namespace bilet
