#pragma once

#include <stdexcept>
#include <string>

namespace bilet {

/** --kilit değerleri. CLI adları Türkçe (SPEC §6). */
enum class LockMode {
    SEAT,
    GLOBAL,
    NONE
};

inline std::string toCliName(LockMode mode) {
    switch (mode) {
        case LockMode::SEAT:   return "koltuk";
        case LockMode::GLOBAL: return "global";
        case LockMode::NONE:   return "yok";
    }
    return "koltuk";
}

inline LockMode lockModeFromCli(const std::string& name) {
    if (name == "koltuk") return LockMode::SEAT;
    if (name == "global") return LockMode::GLOBAL;
    if (name == "yok")    return LockMode::NONE;
    throw std::invalid_argument("bilinmeyen kilit: " + name);
}

} // namespace bilet
