#pragma once

#include <cstdint>
#include <limits>

namespace diting::log {

inline int64_t wrapping_add(int64_t left, int64_t right) noexcept {
    return static_cast<int64_t>(static_cast<uint64_t>(left) + static_cast<uint64_t>(right));
}

inline int64_t wrapping_sub(int64_t left, int64_t right) noexcept {
    return static_cast<int64_t>(static_cast<uint64_t>(left) - static_cast<uint64_t>(right));
}

inline int64_t wrapping_mul(int64_t left, int64_t right) noexcept {
    return static_cast<int64_t>(static_cast<uint64_t>(left) * static_cast<uint64_t>(right));
}

inline int64_t saturating_add(int64_t left, int64_t right) noexcept {
    if (right > 0 && left > std::numeric_limits<int64_t>::max() - right) {
        return std::numeric_limits<int64_t>::max();
    }
    if (right < 0 && left < std::numeric_limits<int64_t>::min() - right) {
        return std::numeric_limits<int64_t>::min();
    }
    return left + right;
}

inline int64_t saturating_sub(int64_t left, int64_t right) noexcept {
    if (right < 0 && left > std::numeric_limits<int64_t>::max() + right) {
        return std::numeric_limits<int64_t>::max();
    }
    if (right > 0 && left < std::numeric_limits<int64_t>::min() + right) {
        return std::numeric_limits<int64_t>::min();
    }
    return left - right;
}

inline int64_t saturating_mul(int64_t left, int64_t right) noexcept {
    int64_t result = 0;
    if (__builtin_mul_overflow(left, right, &result)) {
        return ((left > 0) == (right > 0)) ? std::numeric_limits<int64_t>::max()
                                           : std::numeric_limits<int64_t>::min();
    }
    return result;
}

inline uint32_t saturating_add_u32(uint32_t left, uint32_t right) noexcept {
    if (right > std::numeric_limits<uint32_t>::max() - left) {
        return std::numeric_limits<uint32_t>::max();
    }
    return left + right;
}

}  // namespace diting::log
