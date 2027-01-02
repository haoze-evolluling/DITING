#include "common/ffi_abi.hpp"

#include <cstdlib>
#include <cstring>
#include <string_view>

namespace diting::ffi {

std::string make_payload(const char magic[4], uint32_t abi, const json::Value& answer) {
    const std::string body = json::dump(answer);
    std::string payload;
    payload.reserve(8 + body.size());
    payload.append(magic, 4);
    payload.push_back(static_cast<char>(abi & 0xFF));
    payload.push_back(static_cast<char>((abi >> 8) & 0xFF));
    payload.push_back(static_cast<char>((abi >> 16) & 0xFF));
    payload.push_back(static_cast<char>((abi >> 24) & 0xFF));
    payload.append(body);
    return payload;
}

std::optional<json::Value> parse_request(const uint8_t* text, size_t len) noexcept {
    if (text == nullptr || len == 0) {
        return std::nullopt;
    }
    return json::parse(std::string_view(reinterpret_cast<const char*>(text), len));
}

uint8_t* alloc_bytes(size_t size) noexcept {
    if (size == 0) {
        return nullptr;
    }
    return static_cast<uint8_t*>(std::calloc(size, 1));
}

void free_bytes(uint8_t* pointer, size_t size) noexcept {
    (void)size;
    if (pointer == nullptr) {
        return;
    }
    std::free(pointer);
}

uint8_t* respond(std::optional<std::string> bytes, size_t* out_len) noexcept {
    if (out_len == nullptr) {
        return nullptr;
    }
    if (!bytes.has_value()) {
        *out_len = 0;
        return nullptr;
    }
    const size_t length = bytes->size();
    if (length == 0) {
        *out_len = 0;
        return nullptr;
    }
    auto* pointer = static_cast<uint8_t*>(std::malloc(length));
    if (pointer == nullptr) {
        *out_len = 0;
        return nullptr;
    }
    std::memcpy(pointer, bytes->data(), length);
    *out_len = length;
    return pointer;
}

}  // namespace diting::ffi
