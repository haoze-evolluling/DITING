#pragma once

#include <algorithm>
#include <bit>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::dns_config::wire {

inline constexpr uint32_t kNone = 0xFFFFFFFFu;

class Writer {
public:
    void u8(uint8_t value) { bytes_.push_back(static_cast<char>(value)); }

    void boolean(bool value) { u8(value ? 1 : 0); }

    void u32(uint32_t value) {
        bytes_.push_back(static_cast<char>(value & 0xFF));
        bytes_.push_back(static_cast<char>((value >> 8) & 0xFF));
        bytes_.push_back(static_cast<char>((value >> 16) & 0xFF));
        bytes_.push_back(static_cast<char>((value >> 24) & 0xFF));
    }

    void i32(int32_t value) { u32(static_cast<uint32_t>(value)); }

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

    void strings(const std::vector<std::string>& values) {
        u32(static_cast<uint32_t>(values.size()));
        for (const auto& value : values) {
            string(value);
        }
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

    std::optional<bool> boolean() {
        const auto value = u8();
        if (!value.has_value()) {
            return std::nullopt;
        }
        return *value != 0;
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

    std::optional<int32_t> i32() {
        const auto raw = u32();
        if (!raw.has_value()) {
            return std::nullopt;
        }
        return std::bit_cast<int32_t>(*raw);
    }

    std::optional<std::string> string() {
        const auto length = u32();
        if (!length.has_value() || *length == kNone) {
            return std::nullopt;
        }
        const auto raw = take(static_cast<size_t>(*length));
        if (!raw.has_value() || !unicode::is_valid_utf8(*raw)) {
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
        if (!raw.has_value() || !unicode::is_valid_utf8(*raw)) {
            return std::nullopt;
        }
        return std::optional<std::string>(std::string(*raw));
    }

    std::optional<std::vector<std::string>> strings() {
        const auto count = u32();
        if (!count.has_value()) {
            return std::nullopt;
        }
        std::vector<std::string> items;
        items.reserve(std::min<uint32_t>(*count, 4096));
        for (uint32_t index = 0; index < *count; ++index) {
            auto item = string();
            if (!item.has_value()) {
                return std::nullopt;
            }
            items.push_back(std::move(*item));
        }
        return items;
    }

private:
    std::optional<std::string_view> take(size_t count) {
        if (count > bytes_.size() - offset_) {
            return std::nullopt;
        }
        const std::string_view slice = bytes_.substr(offset_, count);
        offset_ += count;
        return slice;
    }

    std::string_view bytes_;
    size_t offset_ = 0;
};

}  // namespace diting::dns_config::wire
