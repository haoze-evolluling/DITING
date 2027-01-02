#include "kernels/rule_core/ffi.hpp"

#include <cstddef>
#include <cstring>
#include <optional>
#include <string>
#include <string_view>

#include "common/ffi_abi.hpp"
#include "common/unicode.hpp"
#include "kernels/rule_core/document.hpp"

namespace diting::rule_core {
namespace {

void write_u32_le(std::vector<uint8_t>& buffer, uint32_t value) {
    buffer.push_back(static_cast<uint8_t>(value & 0xFF));
    buffer.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    buffer.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    buffer.push_back(static_cast<uint8_t>((value >> 24) & 0xFF));
}

void write_str_le(std::vector<uint8_t>& buffer, std::string_view value) {
    write_u32_le(buffer, static_cast<uint32_t>(value.size()));
    buffer.insert(buffer.end(), value.begin(), value.end());
}

void write_opt_str_le(std::vector<uint8_t>& buffer,
                      const std::optional<std::string>& value) {
    if (value.has_value()) {
        write_str_le(buffer, *value);
    } else {
        write_u32_le(buffer, kNoneLen);
    }
}

void encode_rule(std::vector<uint8_t>& buffer, const ParsedRule& rule) {
    write_str_le(buffer, rule.pattern);
    write_str_le(buffer, rule.raw_line);
    uint8_t flags = 0;
    if (rule.important) {
        flags |= 1;
    }
    if (rule.app_inverted) {
        flags |= 2;
    }
    if (rule.is_wildcard) {
        flags |= 4;
    }
    if (rule.is_regex) {
        flags |= 8;
    }
    buffer.push_back(flags);
    write_opt_str_le(buffer, rule.app_scope);
    write_opt_str_le(buffer, rule.denyallow);
    write_opt_str_le(buffer, rule.dns_type);
}

void encode_rewrite_rule(std::vector<uint8_t>& buffer, const ParsedRewriteRule& rule) {
    write_str_le(buffer, rule.pattern);
    write_str_le(buffer, rule.raw_line);
    write_str_le(buffer, rule.target_type);
    write_str_le(buffer, rule.target_value);
}

void encode_url_rule(std::vector<uint8_t>& buffer, const ParsedUrlRule& rule) {
    write_str_le(buffer, rule.pattern);
    write_str_le(buffer, rule.raw_line);
    uint8_t flags = 0;
    if (rule.is_allow) {
        flags |= 1;
    }
    if (rule.important) {
        flags |= 2;
    }
    buffer.push_back(flags);
    write_opt_str_le(buffer, rule.app_scope);
}

void encode_cosmetic_rule(std::vector<uint8_t>& buffer, const ParsedCosmeticRule& rule) {
    write_str_le(buffer, rule.domain);
    write_str_le(buffer, rule.selector);
    write_str_le(buffer, rule.raw_line);
    buffer.push_back(rule.is_exception ? 1 : 0);
}

void encode_scriptlet_rule(std::vector<uint8_t>& buffer, const ParsedScriptletRule& rule) {
    write_str_le(buffer, rule.domain);
    write_str_le(buffer, rule.name);
    write_str_le(buffer, rule.args_json);
    write_str_le(buffer, rule.raw_line);
    buffer.push_back(rule.is_exception ? 1 : 0);
}

void encode_removeparam_rule(std::vector<uint8_t>& buffer,
                             const ParsedRemoveParamRule& rule) {
    write_str_le(buffer, rule.pattern);
    write_str_le(buffer, rule.param);
    write_str_le(buffer, rule.raw_line);
}

void encode_ip_rule(std::vector<uint8_t>& buffer, const ParsedIpRule& rule) {
    write_str_le(buffer, rule.cidr);
    write_str_le(buffer, rule.raw_line);
    buffer.push_back(rule.is_allow ? 1 : 0);
}

}  // namespace

std::vector<uint8_t> encode_rules(const CategorizedRules& rules) {
    std::vector<uint8_t> buffer;
    buffer.reserve(64 + rules.size() * 48);
    write_u32_le(buffer, 0x31435244u);
    write_u32_le(buffer, kAbiVersion);
    for (const uint32_t counter : {
             rules.total_lines,
             rules.duplicate_count,
             rules.invalid_count,
             rules.unsupported_count,
             rules.ignored_count,
             rules.badfiltered_count,
             static_cast<uint32_t>(rules.block_rules.size()),
             static_cast<uint32_t>(rules.allow_rules.size()),
             static_cast<uint32_t>(rules.rewrite_rules.size()),
             static_cast<uint32_t>(rules.url_block_rules.size()),
             static_cast<uint32_t>(rules.url_allow_rules.size()),
             static_cast<uint32_t>(rules.cosmetic_rules.size()),
             static_cast<uint32_t>(rules.scriptlet_rules.size()),
             static_cast<uint32_t>(rules.removeparam_rules.size()),
             static_cast<uint32_t>(rules.ip_rules.size()),
         }) {
        write_u32_le(buffer, counter);
    }
    for (const auto& rule : rules.block_rules) {
        encode_rule(buffer, rule);
    }
    for (const auto& rule : rules.allow_rules) {
        encode_rule(buffer, rule);
    }
    for (const auto& rule : rules.rewrite_rules) {
        encode_rewrite_rule(buffer, rule);
    }
    for (const auto& rule : rules.url_block_rules) {
        encode_url_rule(buffer, rule);
    }
    for (const auto& rule : rules.url_allow_rules) {
        encode_url_rule(buffer, rule);
    }
    for (const auto& rule : rules.cosmetic_rules) {
        encode_cosmetic_rule(buffer, rule);
    }
    for (const auto& rule : rules.scriptlet_rules) {
        encode_scriptlet_rule(buffer, rule);
    }
    for (const auto& rule : rules.removeparam_rules) {
        encode_removeparam_rule(buffer, rule);
    }
    for (const auto& rule : rules.ip_rules) {
        encode_ip_rule(buffer, rule);
    }
    return buffer;
}

}  // namespace diting::rule_core

extern "C" uint32_t diting_rule_core_abi_version() {
    return diting::rule_core::kAbiVersion;
}

extern "C" uint8_t* diting_rule_core_alloc(size_t size) {
    try {
        return diting::ffi::alloc_bytes(size);
    } catch (...) {
        return nullptr;
    }
}

extern "C" uint8_t* diting_rule_core_parse(const uint8_t* text, size_t len, size_t* out_len) {
    if (out_len == nullptr) {
        return nullptr;
    }
    *out_len = 0;
    try {
        std::string_view input;
        if (text != nullptr && len > 0) {
            input = std::string_view(reinterpret_cast<const char*>(text), len);
        }
        if (!diting::unicode::is_valid_utf8(input)) {
            return nullptr;
        }
        const auto encoded = diting::rule_core::encode_rules(diting::rule_core::parse_document(input));
        const std::string body(reinterpret_cast<const char*>(encoded.data()), encoded.size());
        return diting::ffi::respond(std::optional<std::string>(body), out_len);
    } catch (...) {
        *out_len = 0;
        return nullptr;
    }
}

extern "C" void diting_rule_core_free(uint8_t* pointer, size_t len) {
    try {
        diting::ffi::free_bytes(pointer, len);
    } catch (...) {
    }
}
