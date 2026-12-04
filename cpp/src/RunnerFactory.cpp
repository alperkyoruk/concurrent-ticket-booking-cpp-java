#include "RunnerFactory.hpp"
#include "CppPoolRunner.hpp"
#include "CppThreadRunner.hpp"

#include <algorithm>
#include <stdexcept>

namespace bilet {

const std::vector<std::string>& RunnerFactory::models() {
    static const std::vector<std::string> list = {"cpp-thread", "cpp-pool"};
    return list;
}

bool RunnerFactory::isValidModel(const std::string& model) {
    const auto& m = models();
    return std::find(m.begin(), m.end(), model) != m.end();
}

bool RunnerFactory::usesPool(const std::string& model) {
    return model == "cpp-pool";
}

std::unique_ptr<RequestRunner> RunnerFactory::create(const std::string& model,
                                                     int poolSize,
                                                     ResourceSampler& sampler) {
    if (model == "cpp-thread") {
        return std::make_unique<CppThreadRunner>(sampler);
    }
    if (model == "cpp-pool") {
        return std::make_unique<CppPoolRunner>(sampler, poolSize);
    }
    throw std::invalid_argument("bilinmeyen model: " + model);
}

} // namespace bilet
