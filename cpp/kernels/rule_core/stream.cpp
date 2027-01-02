#include "kernels/rule_core/stream.hpp"

#include <mutex>
#include <utility>

#include "common/ffi_abi.hpp"
#include "common/handle_registry.hpp"
#include "common/unicode.hpp"
#include "kernels/rule_core/document.hpp"
#include "kernels/rule_core/ffi.hpp"
#include "kernels/rule_core/keys.hpp"

namespace diting::rule_core {
namespace {

std::pair<std::unordered_set<std::string>, PlainAncestors> scan_plain_blocks(
    std::string_view text) {
    std::unordered_set<std::string> keys;
    std::vector<std::pair<bool, std::string>> plain_rules;
    size_t start = 0;
    while (true) {
        const size_t newline = text.find('\n', start);
        const std::string_view line =
            newline == std::string_view::npos ? text.substr(start)
                                              : text.substr(start, newline - start);
        const CategorizedLine classified = parse_categorized_line(line);
        for (const auto& key : classified.badfilter_keys) {
            keys.insert(key);
        }
        for (const auto& rule : classified.block_rules) {
            if (is_plain_domain_rule(rule)) {
                plain_rules.emplace_back(rule.important, rule.pattern);
            }
        }
        if (newline == std::string_view::npos) {
            break;
        }
        start = newline + 1;
    }
    PlainAncestors ancestors;
    for (const auto& [important, pattern] : plain_rules) {
        const std::string key = rule_key("block", pattern, important, std::nullopt, false,
                                         std::nullopt, false, std::nullopt);
        if (keys.find(key) == keys.end()) {
            ancestors.insert_owned_pattern(important, pattern);
        }
    }
    return {std::move(keys), std::move(ancestors)};
}

class StreamSlot {
  public:
    StreamSlot(std::string text, size_t chunk_lines)
        : stream_(std::move(text), chunk_lines) {}

    template <typename Fn>
    auto with(Fn&& fn) {
        std::lock_guard<std::mutex> lock(mutex_);
        return fn(stream_);
    }

  private:
    std::mutex mutex_;
    StreamParse stream_;
};

diting::HandleRegistry<StreamSlot>& stream_registry() {
    static diting::HandleRegistry<StreamSlot> registry;
    return registry;
}

}  // namespace

StreamParse::StreamParse(std::string text, size_t chunk_lines)
    : text_(std::move(text)), chunk_lines_(chunk_lines == 0 ? 1 : chunk_lines) {
    auto [keys, ancestors] = scan_plain_blocks(text_);
    badfilter_keys_ = std::move(keys);
    plain_ancestors_ = std::move(ancestors);
}

std::optional<std::pair<size_t, size_t>> StreamParse::take_line() {
    const size_t length = text_.size();
    if (cursor_ > length) {
        return std::nullopt;
    }
    const size_t start = cursor_;
    const size_t newline = text_.find('\n', start);
    if (newline != std::string::npos) {
        cursor_ = newline + 1;
        return std::make_pair(start, newline);
    }
    cursor_ = length + 1;
    return std::make_pair(start, length);
}

std::optional<CategorizedRules> StreamParse::next_rules() {
    if (done_) {
        return std::nullopt;
    }
    CategorizedRules result;
    std::unordered_set<std::string> seen_block;
    std::unordered_set<std::string> seen_allow;
    std::unordered_set<std::string> seen_rewrite;
    std::unordered_set<std::string> seen_url_block;
    std::unordered_set<std::string> seen_url_allow;
    std::unordered_set<std::string> seen_cosmetic;
    std::unordered_set<std::string> seen_scriptlet;
    std::unordered_set<std::string> seen_removeparam;
    std::unordered_set<std::string> seen_ip;

    size_t lines_in_chunk = 0;
    bool parsed_any = false;
    while (lines_in_chunk < chunk_lines_) {
        const auto range = take_line();
        if (!range.has_value()) {
            done_ = true;
            break;
        }
        parsed_any = true;
        ++lines_in_chunk;
        ++result.total_lines;
        CategorizedLine classified = parse_categorized_line(
            std::string_view(text_).substr(range->first, range->second - range->first));
        result.invalid_count += classified.invalid_count;
        result.unsupported_count += classified.unsupported_count;
        result.ignored_count += classified.ignored_count;

        for (auto& rule : classified.block_rules) {
            const std::string key = block_key_of(rule);
            if (badfilter_keys_.find(key) != badfilter_keys_.end()) {
                ++result.badfiltered_count;
                continue;
            }
            if (!seen_block.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            if (plain_ancestors_.covers(rule)) {
                ++result.duplicate_count;
                continue;
            }
            result.block_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.allow_rules) {
            const std::string key = allow_key_of(rule);
            if (badfilter_keys_.find(key) != badfilter_keys_.end()) {
                ++result.badfiltered_count;
                continue;
            }
            if (!seen_allow.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.allow_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.rewrite_rules) {
            const std::string key = rewrite_key_of(rule);
            if (badfilter_keys_.find(key) != badfilter_keys_.end()) {
                ++result.badfiltered_count;
                continue;
            }
            if (!seen_rewrite.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.rewrite_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.url_block_rules) {
            std::optional<std::string_view> scope;
            if (rule.app_scope.has_value()) {
                scope = *rule.app_scope;
            }
            const std::string key = url_key("url_block", rule.pattern, scope);
            if (!seen_url_block.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.url_block_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.url_allow_rules) {
            std::optional<std::string_view> scope;
            if (rule.app_scope.has_value()) {
                scope = *rule.app_scope;
            }
            const std::string key = url_key("url_allow", rule.pattern, scope);
            if (!seen_url_allow.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.url_allow_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.cosmetic_rules) {
            const std::string key = cosmetic_key(rule.domain, rule.selector, rule.is_exception);
            if (!seen_cosmetic.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.cosmetic_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.scriptlet_rules) {
            const std::string key =
                scriptlet_key(rule.domain, rule.name, rule.args_json, rule.is_exception);
            if (!seen_scriptlet.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.scriptlet_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.removeparam_rules) {
            const std::string key = removeparam_key(rule.pattern, rule.param);
            if (!seen_removeparam.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.removeparam_rules.push_back(std::move(rule));
        }
        for (auto& rule : classified.ip_rules) {
            const std::string key = ip_key(rule.cidr, rule.is_allow);
            if (badfilter_keys_.find(key) != badfilter_keys_.end()) {
                ++result.badfiltered_count;
                continue;
            }
            if (!seen_ip.insert(key).second) {
                ++result.duplicate_count;
                continue;
            }
            result.ip_rules.push_back(std::move(rule));
        }
    }
    if (!parsed_any) {
        return std::nullopt;
    }
    return result;
}

std::optional<std::vector<uint8_t>> StreamParse::next_chunk() {
    const auto rules = next_rules();
    if (!rules.has_value()) {
        return std::nullopt;
    }
    return encode_rules(*rules);
}

}  // namespace diting::rule_core

extern "C" uint64_t diting_rule_core_stream_begin(const uint8_t* text, size_t len,
                                                  size_t chunk_lines) {
    try {
        std::string_view input;
        if (text != nullptr && len > 0) {
            input = std::string_view(reinterpret_cast<const char*>(text), len);
        }
        if (!diting::unicode::is_valid_utf8(input)) {
            return 0;
        }
        return diting::rule_core::stream_registry().emplace(std::string(input), chunk_lines);
    } catch (...) {
        return 0;
    }
}

extern "C" uint8_t* diting_rule_core_stream_next(uint64_t handle, size_t* out_len) {
    if (out_len == nullptr) {
        return nullptr;
    }
    *out_len = 0;
    try {
        auto slot = diting::rule_core::stream_registry().get(handle);
        if (!slot) {
            return nullptr;
        }
        const auto bytes = slot->with([](diting::rule_core::StreamParse& stream) {
            return stream.next_chunk();
        });
        if (!bytes.has_value()) {
            return nullptr;
        }
        const std::string body(reinterpret_cast<const char*>(bytes->data()), bytes->size());
        return diting::ffi::respond(std::optional<std::string>(body), out_len);
    } catch (...) {
        *out_len = 0;
        return nullptr;
    }
}

extern "C" void diting_rule_core_stream_free(uint64_t handle) {
    try {
        diting::rule_core::stream_registry().remove(handle);
    } catch (...) {
    }
}
