#include "kernels/rule_core/search_ffi.hpp"

#include <optional>
#include <string>
#include <string_view>

#include "common/ffi_abi.hpp"
#include "common/handle_registry.hpp"
#include "common/unicode.hpp"
#include "kernels/rule_core/ffi.hpp"

namespace diting::rule_core {
namespace {

constexpr uint32_t kBuildMagic = 0x31535244u;
constexpr uint32_t kResultMagic = 0x31515244u;
constexpr size_t kMinRowBytes = 8;

class LittleReader {
  public:
    explicit LittleReader(std::string_view bytes) : bytes_(bytes) {}

    std::optional<uint32_t> u32() {
        if (offset_ + 4 > bytes_.size()) {
            return std::nullopt;
        }
        const auto byte = [&](size_t index) -> uint32_t {
            return static_cast<uint8_t>(bytes_[offset_ + index]);
        };
        const uint32_t value =
            byte(0) | (byte(1) << 8) | (byte(2) << 16) | (byte(3) << 24);
        offset_ += 4;
        return value;
    }

    std::optional<std::string_view> required_str() {
        const auto length = u32();
        if (!length.has_value() || *length == kNoneLen) {
            return std::nullopt;
        }
        return text(*length);
    }

    std::optional<std::optional<std::string_view>> optional_str() {
        const auto length = u32();
        if (!length.has_value()) {
            return std::nullopt;
        }
        if (*length == kNoneLen) {
            return std::optional<std::string_view>(std::nullopt);
        }
        const auto value = text(*length);
        if (!value.has_value()) {
            return std::nullopt;
        }
        return std::optional<std::string_view>(*value);
    }

  private:
    std::optional<std::string_view> text(size_t length) {
        if (length > bytes_.size() - offset_) {
            return std::nullopt;
        }
        const std::string_view value = bytes_.substr(offset_, length);
        offset_ += length;
        if (!unicode::is_valid_utf8(value)) {
            return std::nullopt;
        }
        return value;
    }

    std::string_view bytes_;
    size_t offset_ = 0;
};

void write_u32_le(std::vector<uint8_t>& buffer, uint32_t value) {
    buffer.push_back(static_cast<uint8_t>(value & 0xFF));
    buffer.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    buffer.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    buffer.push_back(static_cast<uint8_t>((value >> 24) & 0xFF));
}

diting::HandleRegistry<RuleSearchIndex>& index_registry() {
    static diting::HandleRegistry<RuleSearchIndex> registry;
    return registry;
}

std::string_view input_view(const uint8_t* pointer, size_t len) {
    if (pointer == nullptr || len == 0) {
        return {};
    }
    return std::string_view(reinterpret_cast<const char*>(pointer), len);
}

}  // namespace

std::optional<RuleSearchIndex> decode_build_payload(std::string_view payload) {
    LittleReader reader(payload);
    const auto magic = reader.u32();
    const auto version = reader.u32();
    if (!magic.has_value() || !version.has_value() || *magic != kBuildMagic ||
        *version != kSearchAbiVersion) {
        return std::nullopt;
    }
    const auto row_count = reader.u32();
    if (!row_count.has_value()) {
        return std::nullopt;
    }
    const size_t rows = static_cast<size_t>(*row_count);
    if (rows > payload.size() / kMinRowBytes) {
        return std::nullopt;
    }
    RuleSearchIndex index;
    for (size_t row = 0; row < rows; ++row) {
        const auto pattern = reader.required_str();
        if (!pattern.has_value()) {
            return std::nullopt;
        }
        const auto target = reader.optional_str();
        if (!target.has_value()) {
            return std::nullopt;
        }
        index.push(*pattern, *target);
    }
    return index;
}

std::vector<uint8_t> encode_hits(const std::vector<uint32_t>& hits) {
    std::vector<uint8_t> buffer;
    buffer.reserve(12 + hits.size() * 4);
    write_u32_le(buffer, kResultMagic);
    write_u32_le(buffer, kSearchAbiVersion);
    write_u32_le(buffer, static_cast<uint32_t>(hits.size()));
    for (const uint32_t hit : hits) {
        write_u32_le(buffer, hit);
    }
    return buffer;
}

uint64_t register_search_index(RuleSearchIndex index) {
    return index_registry().insert(std::move(index));
}

bool unregister_search_index(uint64_t handle) {
    return index_registry().remove(handle) != nullptr;
}

}  // namespace diting::rule_core

extern "C" uint32_t diting_rule_core_search_abi_version() {
    return diting::rule_core::kSearchAbiVersion;
}

extern "C" uint64_t diting_rule_core_search_build(const uint8_t* payload, size_t len) {
    try {
        const auto index =
            diting::rule_core::decode_build_payload(diting::rule_core::input_view(payload, len));
        if (!index.has_value()) {
            return 0;
        }
        const uint64_t handle = diting::rule_core::register_search_index(*index);
        return handle != 0 ? handle : 0;
    } catch (...) {
        return 0;
    }
}

extern "C" uint8_t* diting_rule_core_search_query(uint64_t handle, const uint8_t* needle,
                                                  size_t needle_len, size_t* out_len) {
    if (out_len == nullptr) {
        return nullptr;
    }
    *out_len = 0;
    try {
        const std::string_view query = diting::rule_core::input_view(needle, needle_len);
        if (!diting::unicode::is_valid_utf8(query)) {
            return nullptr;
        }
        auto index = diting::rule_core::index_registry().get(handle);
        if (!index) {
            return nullptr;
        }
        const auto encoded = diting::rule_core::encode_hits(index->matching(query));
        const std::string body(reinterpret_cast<const char*>(encoded.data()), encoded.size());
        return diting::ffi::respond(std::optional<std::string>(body), out_len);
    } catch (...) {
        *out_len = 0;
        return nullptr;
    }
}

extern "C" uint32_t diting_rule_core_search_free_index(uint64_t handle) {
    try {
        return diting::rule_core::unregister_search_index(handle) ? 1u : 0u;
    } catch (...) {
        return 0;
    }
}
