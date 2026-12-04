#pragma once

#include "RequestRunner.hpp"
#include "ResourceSampler.hpp"

#include <memory>
#include <string>
#include <vector>

namespace bilet {

/** Model adından doğru RequestRunner'ı üretir (Factory). Main somut sınıfları bilmez. */
class RunnerFactory final {
public:
    RunnerFactory() = delete;

    static const std::vector<std::string>& models();
    static bool isValidModel(const std::string& model);
    static bool usesPool(const std::string& model);

    static std::unique_ptr<RequestRunner> create(const std::string& model,
                                                 int poolSize,
                                                 ResourceSampler& sampler);
};

} // namespace bilet
