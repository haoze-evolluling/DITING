#pragma once

#include <cstdint>
#include <cstring>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/unicode.hpp"

namespace diting::agent::wire {

constexpr uint32_t kNone = 0xFFFFFFFFu;

class Writer {
public:
    void u8(uint8_t value) { bytes_.push_back(value); }

    void u32(uint32_t value) {
        bytes_.push_back(static_cast<char>(value & 0xFF));
        bytes_.push_back(static_cast<char>((value >> 8) & 0xFF));
        bytes_.push_back(static_cast<char>((value >> 16) & 0xFF));
        bytes_.push_back(static_cast<char>((value >> 24) & 0xFF));
    }

    void f64(double value) {
        uint64_t bits = 0;
        std::memcpy(&bits, &value, sizeof(bits));
        for (int index = 0; index < 8; ++index) {
            bytes_.push_back(static_cast<char>((bits >> (index * 8)) & 0xFF));
        }
    }

    void string(std::string_view value) {
        u32(static_cast<uint32_t>(value.size()));
        bytes_.append(value);
    }

    void opt_string(const std::optional<std::string>& value) {
        if (!value.has_value()) {
            u32(kNone);
            return;
        }
        string(*value);
    }

    std::string finish() { return std::move(bytes_); }

private:
    std::string bytes_;
};

class Reader {
public:
    explicit Reader(std::string_view bytes) : bytes_(bytes) {}

    std::optional<uint8_t> u8() {
        const auto raw = take(1);
        if (!raw.has_value()) {
            return std::nullopt;
        }
        return static_cast<uint8_t>((*raw)[0]);
    }

    std::optional<uint32_t> u32() {
        const auto raw = take(4);
        if (!raw.has_value()) {
            return std::nullopt;
        }
        const auto byte = [&](size_t index) {
            return static_cast<uint32_t>(static_cast<uint8_t>((*raw)[index]));
        };
        return byte(0) | (byte(1) << 8) | (byte(2) << 16) | (byte(3) << 24);
    }

    std::optional<double> f64() {
        const auto raw = take(8);
        if (!raw.has_value()) {
            return std::nullopt;
        }
        uint64_t bits = 0;
        for (int index = 0; index < 8; ++index) {
            bits |= static_cast<uint64_t>(static_cast<uint8_t>((*raw)[index]))
                    << (index * 8);
        }
        double value = 0.0;
        std::memcpy(&value, &bits, sizeof(value));
        return value;
    }

    std::optional<std::string> string() {
        const auto length_value = u32();
        if (!length_value.has_value()) {
            return std::nullopt;
        }
        if (*length_value == kNone) {
            return std::nullopt;
        }
        const auto raw = take(static_cast<size_t>(*length_value));
        if (!raw.has_value()) {
            return std::nullopt;
        }
        if (!unicode::is_valid_utf8(*raw)) {
            return std::nullopt;
        }
        return std::string(*raw);
    }

    std::optional<std::optional<std::string>> opt_string() {
        const auto length = u32();
        if (!length.has_value()) {
            return std::nullopt;
        }
        if (*length == kNone) {
            return std::optional<std::string>(std::nullopt);
        }
        const auto raw = take(static_cast<size_t>(*length));
        if (!raw.has_value()) {
            return std::nullopt;
        }
        if (!unicode::is_valid_utf8(*raw)) {
            return std::nullopt;
        }
        return std::optional<std::string>(std::string(*raw));
    }

private:
    std::optional<std::string_view> take(size_t count) {
        if (count > bytes_.size() - offset_) {
            return std::nullopt;
        }
        const std::string_view slice = std::string_view(bytes_).substr(offset_, count);
        offset_ += count;
        return slice;
    }

    std::string bytes_;
    size_t offset_ = 0;
};

}  // namespace diting::agent::wire
