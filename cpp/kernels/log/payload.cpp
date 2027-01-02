#include "kernels/log/payload.hpp"

#include <cstring>

#include "common/unicode.hpp"

namespace diting::log {
namespace {

uint32_t read_be32(const char* data) noexcept {
    return (static_cast<uint32_t>(static_cast<uint8_t>(data[0])) << 24) |
           (static_cast<uint32_t>(static_cast<uint8_t>(data[1])) << 16) |
           (static_cast<uint32_t>(static_cast<uint8_t>(data[2])) << 8) |
           static_cast<uint32_t>(static_cast<uint8_t>(data[3]));
}

uint64_t read_be64(const char* data) noexcept {
    uint64_t value = 0;
    for (int index = 0; index < 8; ++index) {
        value = (value << 8) | static_cast<uint8_t>(data[index]);
    }
    return value;
}

void append_be32(std::vector<uint8_t>& out, uint32_t value) {
    out.push_back(static_cast<uint8_t>(value >> 24));
    out.push_back(static_cast<uint8_t>(value >> 16));
    out.push_back(static_cast<uint8_t>(value >> 8));
    out.push_back(static_cast<uint8_t>(value));
}

void append_be64(std::vector<uint8_t>& out, uint64_t value) {
    for (int shift = 56; shift >= 0; shift -= 8) {
        out.push_back(static_cast<uint8_t>(value >> shift));
    }
}

}  // namespace

std::optional<std::string_view> Reader::take(size_t count) noexcept {
    if (count > data_.size() - offset_) {
        return std::nullopt;
    }
    const std::string_view slice = data_.substr(offset_, count);
    offset_ += count;
    return slice;
}

std::optional<uint8_t> Reader::u8() noexcept {
    const auto slice = take(1);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    return static_cast<uint8_t>((*slice)[0]);
}

std::optional<uint16_t> Reader::u16() noexcept {
    const auto slice = take(2);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    const auto* bytes = slice->data();
    return static_cast<uint16_t>((static_cast<uint16_t>(static_cast<uint8_t>(bytes[0])) << 8) |
                                 static_cast<uint8_t>(bytes[1]));
}

std::optional<uint32_t> Reader::u32() noexcept {
    const auto slice = take(4);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    return read_be32(slice->data());
}

std::optional<int32_t> Reader::i32() noexcept {
    const auto value = u32();
    if (!value.has_value()) {
        return std::nullopt;
    }
    return static_cast<int32_t>(*value);
}

std::optional<int64_t> Reader::i64() noexcept {
    const auto slice = take(8);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    return static_cast<int64_t>(read_be64(slice->data()));
}

std::optional<double> Reader::f64() noexcept {
    const auto bits = i64();
    if (!bits.has_value()) {
        return std::nullopt;
    }
    double value = 0.0;
    const uint64_t raw = static_cast<uint64_t>(*bits);
    std::memcpy(&value, &raw, sizeof(value));
    return value;
}

std::optional<std::string_view> Reader::bytes(size_t count) noexcept { return take(count); }

std::optional<std::string_view> Reader::blob() noexcept {
    const auto length = u32();
    if (!length.has_value()) {
        return std::nullopt;
    }
    return take(static_cast<size_t>(*length));
}

std::optional<std::string> Reader::string() {
    const auto raw = blob();
    if (!raw.has_value()) {
        return std::nullopt;
    }
    if (!unicode::is_valid_utf8(*raw)) {
        return std::nullopt;
    }
    return std::string(*raw);
}

std::optional<std::string_view> Reader::text() noexcept {
    const auto raw = blob();
    if (!raw.has_value()) {
        return std::nullopt;
    }
    if (!unicode::is_valid_utf8(*raw)) {
        return std::nullopt;
    }
    return raw;
}

std::string_view Reader::rest() noexcept {
    const std::string_view remaining = data_.substr(offset_);
    offset_ = data_.size();
    return remaining;
}

void Writer::u8(uint8_t value) { data_.push_back(value); }

void Writer::u16(uint16_t value) {
    data_.push_back(static_cast<uint8_t>(value >> 8));
    data_.push_back(static_cast<uint8_t>(value));
}

void Writer::u32(uint32_t value) { append_be32(data_, value); }

void Writer::i32(int32_t value) { append_be32(data_, static_cast<uint32_t>(value)); }

void Writer::i64(int64_t value) { append_be64(data_, static_cast<uint64_t>(value)); }

void Writer::f64(double value) {
    uint64_t raw = 0;
    std::memcpy(&raw, &value, sizeof(raw));
    append_be64(data_, raw);
}

void Writer::bytes(std::string_view value) {
    data_.insert(data_.end(), value.begin(), value.end());
}

void Writer::blob(std::string_view value) {
    u32(static_cast<uint32_t>(value.size()));
    bytes(value);
}

void Writer::string(std::string_view value) { blob(value); }

}  // namespace diting::log
