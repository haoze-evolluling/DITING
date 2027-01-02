#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>

#include "common/json.hpp"

namespace diting::ffi {

std::string make_payload(const char magic[4], uint32_t abi, const json::Value& answer);
std::optional<json::Value> parse_request(const uint8_t* text, size_t len) noexcept;
uint8_t* alloc_bytes(size_t size) noexcept;
void free_bytes(uint8_t* pointer, size_t size) noexcept;
uint8_t* respond(std::optional<std::string> bytes, size_t* out_len) noexcept;

}  // namespace diting::ffi
