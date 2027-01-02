#include "kernels/rule_core/snapshot_payload.hpp"

#include <algorithm>
#include <string>
#include <utility>
#include <vector>

namespace diting::rule_core::snapshot_payload {
namespace {

constexpr uint32_t kNullText = 0xFFFFFFFFu;

bool is_cont(uint8_t byte) {
    return (byte & 0xC0) == 0x80;
}

std::string lossy_utf8(std::string_view bytes) {
    std::string out;
    out.reserve(bytes.size());
    size_t index = 0;
    while (index < bytes.size()) {
        const uint8_t lead = static_cast<uint8_t>(bytes[index]);
        if (lead < 0x80) {
            out.push_back(static_cast<char>(lead));
            ++index;
            continue;
        }
        size_t expected = 0;
        uint8_t second_min = 0x80;
        uint8_t second_max = 0xBF;
        if (lead >= 0xC2 && lead <= 0xDF) {
            expected = 2;
        } else if (lead == 0xE0) {
            expected = 3;
            second_min = 0xA0;
        } else if ((lead >= 0xE1 && lead <= 0xEC) || (lead >= 0xEE && lead <= 0xEF)) {
            expected = 3;
        } else if (lead == 0xED) {
            expected = 3;
            second_max = 0x9F;
        } else if (lead == 0xF0) {
            expected = 4;
            second_min = 0x90;
        } else if (lead >= 0xF1 && lead <= 0xF3) {
            expected = 4;
        } else if (lead == 0xF4) {
            expected = 4;
            second_max = 0x8F;
        } else {
            out += "\xEF\xBF\xBD";
            ++index;
            continue;
        }
        size_t valid_prefix = 1;
        bool complete = true;
        for (size_t extra = 1; extra < expected; ++extra) {
            if (index + extra >= bytes.size()) {
                complete = false;
                break;
            }
            const uint8_t byte = static_cast<uint8_t>(bytes[index + extra]);
            if (extra == 1) {
                if (byte < second_min || byte > second_max) {
                    complete = false;
                    break;
                }
            } else if (!is_cont(byte)) {
                complete = false;
                break;
            }
            ++valid_prefix;
        }
        if (complete && valid_prefix == expected) {
            out.append(bytes.substr(index, expected));
            index += expected;
        } else {
            out += "\xEF\xBF\xBD";
            index += valid_prefix;
        }
    }
    return out;
}

class Reader {
  public:
    explicit Reader(std::string_view payload) : payload_(payload), position_(1) {}

    std::optional<uint8_t> u8() {
        if (position_ >= payload_.size()) {
            return std::nullopt;
        }
        return static_cast<uint8_t>(payload_[position_++]);
    }

    std::optional<uint32_t> u32() {
        if (payload_.size() - position_ < 4) {
            return std::nullopt;
        }
        const auto byte = [&](size_t offset) -> uint32_t {
            return static_cast<uint8_t>(payload_[position_ + offset]);
        };
        const uint32_t value = byte(0) | (byte(1) << 8) | (byte(2) << 16) | (byte(3) << 24);
        position_ += 4;
        return value;
    }

    std::optional<std::string> text() {
        const auto length = u32();
        if (!length.has_value()) {
            return std::nullopt;
        }
        const size_t size = static_cast<size_t>(*length);
        if (size > payload_.size() - position_) {
            return std::nullopt;
        }
        const std::string value = lossy_utf8(payload_.substr(position_, size));
        position_ += size;
        return value;
    }

    std::optional<std::optional<std::string>> optional_text() {
        const auto length = u32();
        if (!length.has_value()) {
            return std::nullopt;
        }
        if (*length == kNullText) {
            return std::optional<std::string>(std::nullopt);
        }
        const size_t size = static_cast<size_t>(*length);
        if (size > payload_.size() - position_) {
            return std::nullopt;
        }
        const std::string value = lossy_utf8(payload_.substr(position_, size));
        position_ += size;
        return std::optional<std::string>(std::move(value));
    }

    std::optional<std::vector<SnapshotRow>> rows() {
        const auto count_value = u32();
        if (!count_value.has_value()) {
            return std::nullopt;
        }
        const size_t count = static_cast<size_t>(*count_value);
        if (count > payload_.size()) {
            return std::nullopt;
        }
        std::vector<SnapshotRow> rows;
        rows.reserve(std::min<size_t>(count, 4096));
        for (size_t index = 0; index < count; ++index) {
            auto row = read_row();
            if (!row.has_value()) {
                return std::nullopt;
            }
            rows.push_back(std::move(*row));
        }
        return rows;
    }

    bool finished() const {
        return position_ == payload_.size();
    }

  private:
    std::optional<SnapshotRow> read_row() {
        const auto pattern = text();
        if (!pattern.has_value()) {
            return std::nullopt;
        }
        const auto source = text();
        if (!source.has_value()) {
            return std::nullopt;
        }
        const auto flags = u8();
        if (!flags.has_value()) {
            return std::nullopt;
        }
        const auto app_scope = optional_text();
        if (!app_scope.has_value()) {
            return std::nullopt;
        }
        const auto denyallow = optional_text();
        if (!denyallow.has_value()) {
            return std::nullopt;
        }
        const auto dns_type = optional_text();
        if (!dns_type.has_value()) {
            return std::nullopt;
        }
        SnapshotRow row;
        row.pattern = *pattern;
        row.source = *source;
        row.important = (*flags & 1) != 0;
        row.app_scope = *app_scope;
        row.app_inverted = (*flags & 2) != 0;
        row.is_wildcard = (*flags & 4) != 0;
        row.denyallow = *denyallow;
        row.is_regex = (*flags & 8) != 0;
        row.dns_type = *dns_type;
        return row;
    }

    std::string_view payload_;
    size_t position_;
};

}  // namespace

std::optional<SnapshotInput> decode(std::string_view payload) {
    if (payload.empty() || static_cast<uint8_t>(payload[0]) != kLayoutVersion) {
        return std::nullopt;
    }
    Reader reader(payload);
    const auto flags = reader.u8();
    if (!flags.has_value()) {
        return std::nullopt;
    }
    const auto block_trie = reader.optional_text();
    if (!block_trie.has_value()) {
        return std::nullopt;
    }
    const auto important_block = reader.optional_text();
    if (!important_block.has_value()) {
        return std::nullopt;
    }
    const auto allow_trie = reader.optional_text();
    if (!allow_trie.has_value()) {
        return std::nullopt;
    }
    const auto important_allow = reader.optional_text();
    if (!important_allow.has_value()) {
        return std::nullopt;
    }
    const auto allowlist_count_value = reader.u32();
    if (!allowlist_count_value.has_value()) {
        return std::nullopt;
    }
    const size_t allowlist_count = static_cast<size_t>(*allowlist_count_value);
    if (allowlist_count > payload.size()) {
        return std::nullopt;
    }
    std::vector<std::pair<std::string, std::vector<std::string>>> app_allowlist;
    app_allowlist.reserve(std::min<size_t>(allowlist_count, 1024));
    for (size_t index = 0; index < allowlist_count; ++index) {
        const auto package = reader.text();
        if (!package.has_value()) {
            return std::nullopt;
        }
        const auto domain_count_value = reader.u32();
        if (!domain_count_value.has_value()) {
            return std::nullopt;
        }
        const size_t domain_count = static_cast<size_t>(*domain_count_value);
        if (domain_count > payload.size()) {
            return std::nullopt;
        }
        std::vector<std::string> domains;
        domains.reserve(std::min<size_t>(domain_count, 1024));
        for (size_t domain = 0; domain < domain_count; ++domain) {
            const auto value = reader.text();
            if (!value.has_value()) {
                return std::nullopt;
            }
            domains.push_back(*value);
        }
        app_allowlist.emplace_back(*package, std::move(domains));
    }
    const auto block_custom = reader.rows();
    if (!block_custom.has_value()) {
        return std::nullopt;
    }
    const auto block_subscription = reader.rows();
    if (!block_subscription.has_value()) {
        return std::nullopt;
    }
    const auto allow_custom = reader.rows();
    if (!allow_custom.has_value()) {
        return std::nullopt;
    }
    const auto allow_subscription = reader.rows();
    if (!allow_subscription.has_value()) {
        return std::nullopt;
    }
    if (!reader.finished()) {
        return std::nullopt;
    }
    SnapshotInput input;
    const uint8_t raw_flags = *flags;
    input.filter_enabled = (raw_flags & 16) != 0;
    input.trie_paths = {*block_trie, *important_block, *allow_trie, *important_allow};
    input.app_allowlist = std::move(app_allowlist);
    input.block.index_usable = (raw_flags & 1) != 0;
    input.block.important_usable = (raw_flags & 2) != 0;
    input.block.custom = std::move(*block_custom);
    input.block.subscription = std::move(*block_subscription);
    input.allow.index_usable = (raw_flags & 4) != 0;
    input.allow.important_usable = (raw_flags & 8) != 0;
    input.allow.custom = std::move(*allow_custom);
    input.allow.subscription = std::move(*allow_subscription);
    return input;
}

}  // namespace diting::rule_core::snapshot_payload
