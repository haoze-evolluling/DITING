#include "kernels/probe/payload.hpp"

#include <bit>
#include <cstring>

#include "common/unicode.hpp"

namespace diting::probe {

Reader::Reader(const std::vector<uint8_t>& data)
    : data_(data.data()), length_(data.size()) {}

Reader::Reader(const uint8_t* data, size_t length)
    : data_(data), length_(length) {}

bool Reader::take(size_t count, size_t& offset) {
    if (count > length_ - offset_) {
        return false;
    }
    offset = offset_ + count;
    return true;
}

std::optional<uint8_t> Reader::u8() {
    if (offset_ >= length_) {
        return std::nullopt;
    }
    return data_[offset_++];
}

std::optional<uint16_t> Reader::u16() {
    if (length_ - offset_ < 2) {
        return std::nullopt;
    }
    const uint16_t value = static_cast<uint16_t>(
        (static_cast<uint16_t>(data_[offset_]) << 8) | data_[offset_ + 1]);
    offset_ += 2;
    return value;
}

std::optional<uint32_t> Reader::u32() {
    if (length_ - offset_ < 4) {
        return std::nullopt;
    }
    const uint32_t value = (static_cast<uint32_t>(data_[offset_]) << 24) |
                           (static_cast<uint32_t>(data_[offset_ + 1]) << 16) |
                           (static_cast<uint32_t>(data_[offset_ + 2]) << 8) |
                           static_cast<uint32_t>(data_[offset_ + 3]);
    offset_ += 4;
    return value;
}

std::optional<int32_t> Reader::i32() {
    const auto value = u32();
    if (!value.has_value()) {
        return std::nullopt;
    }
    return static_cast<int32_t>(*value);
}

std::optional<int64_t> Reader::i64() {
    if (length_ - offset_ < 8) {
        return std::nullopt;
    }
    uint64_t value = 0;
    for (size_t index = 0; index < 8; ++index) {
        value = (value << 8) | data_[offset_ + index];
    }
    offset_ += 8;
    return static_cast<int64_t>(value);
}

std::optional<double> Reader::f64() {
    if (length_ - offset_ < 8) {
        return std::nullopt;
    }
    uint64_t bits = 0;
    for (size_t index = 0; index < 8; ++index) {
        bits = (bits << 8) | data_[offset_ + index];
    }
    offset_ += 8;
    return std::bit_cast<double>(bits);
}

std::optional<std::string_view> Reader::bytes(size_t count) {
    size_t next = 0;
    if (!take(count, next)) {
        return std::nullopt;
    }
    const size_t start = offset_;
    offset_ = next;
    return std::string_view(reinterpret_cast<const char*>(data_ + start), count);
}

std::optional<std::string> Reader::string() {
    const auto length = u32();
    if (!length.has_value()) {
        return std::nullopt;
    }
    const auto raw = bytes(static_cast<size_t>(*length));
    if (!raw.has_value()) {
        return std::nullopt;
    }
    if (!diting::unicode::is_valid_utf8(*raw)) {
        return std::nullopt;
    }
    return std::string(*raw);
}

bool Reader::finish() const {
    return offset_ == length_;
}

void Writer::u8(uint8_t value) {
    data_.push_back(value);
}

void Writer::u16(uint16_t value) {
    data_.push_back(static_cast<uint8_t>(value >> 8));
    data_.push_back(static_cast<uint8_t>(value & 0xFF));
}

void Writer::u32(uint32_t value) {
    data_.push_back(static_cast<uint8_t>(value >> 24));
    data_.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    data_.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    data_.push_back(static_cast<uint8_t>(value & 0xFF));
}

void Writer::i32(int32_t value) {
    u32(static_cast<uint32_t>(value));
}

void Writer::i64(int64_t value) {
    const uint64_t bits = static_cast<uint64_t>(value);
    for (int shift = 56; shift >= 0; shift -= 8) {
        data_.push_back(static_cast<uint8_t>((bits >> shift) & 0xFF));
    }
}

void Writer::f64(double value) {
    const uint64_t bits = std::bit_cast<uint64_t>(value);
    for (int shift = 56; shift >= 0; shift -= 8) {
        data_.push_back(static_cast<uint8_t>((bits >> shift) & 0xFF));
    }
}

void Writer::bytes(const uint8_t* data, size_t length) {
    if (length > 0) {
        data_.insert(data_.end(), data, data + length);
    }
}

void Writer::string(std::string_view value) {
    u32(static_cast<uint32_t>(value.size()));
    bytes(reinterpret_cast<const uint8_t*>(value.data()), value.size());
}

std::vector<uint8_t> Writer::take() {
    return std::move(data_);
}

}  // namespace diting::probe
