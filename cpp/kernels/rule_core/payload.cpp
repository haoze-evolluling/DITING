#include "kernels/rule_core/payload.hpp"

#include "common/unicode.hpp"

namespace diting::rule_core {

Reader::Reader(const std::vector<uint8_t>& data)
    : data_(data.data()), size_(data.size()), offset_(0) {}

Reader::Reader(std::string_view data)
    : data_(reinterpret_cast<const uint8_t*>(data.data())), size_(data.size()), offset_(0) {}

std::optional<const uint8_t*> Reader::take(size_t count) {
    if (count > size_ - offset_) {
        return std::nullopt;
    }
    const uint8_t* slice = data_ + offset_;
    offset_ += count;
    return slice;
}

std::optional<uint8_t> Reader::u8() {
    const auto slice = take(1);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    return (*slice)[0];
}

std::optional<uint32_t> Reader::u32() {
    const auto slice = take(4);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    const uint8_t* bytes = *slice;
    return (static_cast<uint32_t>(bytes[0]) << 24) | (static_cast<uint32_t>(bytes[1]) << 16) |
           (static_cast<uint32_t>(bytes[2]) << 8) | static_cast<uint32_t>(bytes[3]);
}

std::optional<int32_t> Reader::i32() {
    const auto value = u32();
    if (!value.has_value()) {
        return std::nullopt;
    }
    return static_cast<int32_t>(*value);
}

std::optional<int64_t> Reader::i64() {
    const auto slice = take(8);
    if (!slice.has_value()) {
        return std::nullopt;
    }
    const uint8_t* bytes = *slice;
    uint64_t value = 0;
    for (int index = 0; index < 8; ++index) {
        value = (value << 8) | static_cast<uint64_t>(bytes[index]);
    }
    return static_cast<int64_t>(value);
}

std::optional<std::string_view> Reader::blob() {
    const auto length = u32();
    if (!length.has_value()) {
        return std::nullopt;
    }
    const auto slice = take(static_cast<size_t>(*length));
    if (!slice.has_value()) {
        return std::nullopt;
    }
    return std::string_view(reinterpret_cast<const char*>(*slice), *length);
}

std::optional<std::string> Reader::string() {
    const auto value = blob();
    if (!value.has_value()) {
        return std::nullopt;
    }
    if (!unicode::is_valid_utf8(*value)) {
        return std::nullopt;
    }
    return std::string(*value);
}

std::optional<std::optional<std::string>> Reader::optional_string() {
    const auto length = u32();
    if (!length.has_value()) {
        return std::nullopt;
    }
    if (*length == 0xFFFFFFFFu) {
        return std::optional<std::string>(std::nullopt);
    }
    const auto slice = take(static_cast<size_t>(*length));
    if (!slice.has_value()) {
        return std::nullopt;
    }
    const std::string_view text(reinterpret_cast<const char*>(*slice), *length);
    if (!unicode::is_valid_utf8(text)) {
        return std::nullopt;
    }
    return std::optional<std::string>(std::string(text));
}

bool Reader::finish() const {
    return offset_ == size_;
}

bool Reader::is_empty() const {
    return offset_ >= size_;
}

void Writer::u8(uint8_t value) {
    data_.push_back(value);
}

void Writer::u32(uint32_t value) {
    data_.push_back(static_cast<uint8_t>((value >> 24) & 0xFF));
    data_.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    data_.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    data_.push_back(static_cast<uint8_t>(value & 0xFF));
}

void Writer::i32(int32_t value) {
    u32(static_cast<uint32_t>(value));
}

void Writer::i64(int64_t value) {
    const uint64_t raw = static_cast<uint64_t>(value);
    for (int shift = 56; shift >= 0; shift -= 8) {
        data_.push_back(static_cast<uint8_t>((raw >> shift) & 0xFF));
    }
}

void Writer::blob(std::string_view value) {
    u32(static_cast<uint32_t>(value.size()));
    data_.insert(data_.end(), value.begin(), value.end());
}

void Writer::string(std::string_view value) {
    blob(value);
}

const std::vector<uint8_t>& Writer::bytes() const {
    return data_;
}

std::vector<uint8_t> Writer::into_vec() {
    return std::move(data_);
}

}  // namespace diting::rule_core
