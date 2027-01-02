#include "kernels/rule_core/dtri.hpp"

#include <algorithm>
#include <map>
#include <string>
#include <tuple>
#include <unordered_map>
#include <utility>

#include "common/unicode.hpp"
#include "kernels/rule_core/hierarchy.hpp"
#include "kernels/rule_core/payload.hpp"

namespace diting::rule_core::dtri {
namespace {

constexpr size_t kHeaderInts = 9;
constexpr size_t kNodeSize = 12;
constexpr size_t kEdgeSize = 12;
constexpr size_t kBloomHashes = 7;
constexpr uint64_t kFnvPrime = 1099511628211ULL;
constexpr uint64_t kFnvOffset = 0xCBF29CE484222325ULL;

bool is_set(const std::optional<std::string_view>& value) {
    return value.has_value() && !value->empty();
}

bool is_skipped(const Rule& rule) {
    return rule.is_wildcard || rule.pattern.find('*') != std::string_view::npos ||
           is_set(rule.app_scope) || rule.app_inverted || rule.is_regex ||
           is_set(rule.denyallow) || is_set(rule.dns_type);
}

bool is_ascii(std::string_view value) {
    for (const char ch : value) {
        if (static_cast<unsigned char>(ch) >= 0x80) {
            return false;
        }
    }
    return true;
}

std::string lowercase(std::string_view pattern) {
    if (!is_ascii(pattern)) {
        return unicode::to_lower(pattern);
    }
    bool has_upper = false;
    for (const char ch : pattern) {
        if (ch >= 'A' && ch <= 'Z') {
            has_upper = true;
            break;
        }
    }
    if (!has_upper) {
        return std::string(pattern);
    }
    return unicode::ascii_lower(pattern);
}

std::string normalized_pattern(std::string_view pattern) {
    std::string value = lowercase(pattern);
    while (!value.empty() && value.back() == '.') {
        value.pop_back();
    }
    return value;
}

struct LabelRef {
    uint32_t start = 0;
    uint32_t length = 0;
    uint32_t child = 0;
};

struct Node {
    std::vector<LabelRef> children;
    std::optional<std::string_view> source;
    std::optional<std::pair<uint32_t, uint32_t>> pattern;
};

std::string_view label_of(const LabelRef& ref, const std::string& labels) {
    return std::string_view(labels).substr(ref.start, ref.length);
}

std::vector<LabelRef> sorted_children(const Node& node, const std::string& labels) {
    std::vector<LabelRef> children = node.children;
    std::stable_sort(children.begin(), children.end(), [&](const LabelRef& left,
                                                           const LabelRef& right) {
        return unicode::compare_utf16(label_of(left, labels), label_of(right, labels)) < 0;
    });
    return children;
}

void assign_order(size_t node_index, const std::vector<Node>& nodes, const std::string& labels,
                  std::vector<size_t>& order, std::vector<size_t>& node_indices) {
    node_indices[node_index] = order.size();
    order.push_back(node_index);
    for (const auto& child : sorted_children(nodes[node_index], labels)) {
        assign_order(child.child, nodes, labels, order, node_indices);
    }
}

std::pair<int64_t, int64_t> hashes(std::string_view value) {
    uint64_t h1 = kFnvOffset;
    uint64_t h2 = h1;
    size_t pos = 0;
    while (pos < value.size()) {
        char32_t cp = 0;
        unicode::decode_next(value, pos, cp);
        auto feed = [&](uint16_t unit) {
            const uint64_t byte = static_cast<uint64_t>(unit & 0xff);
            h1 = (h1 ^ byte) * kFnvPrime;
            h2 = h2 * kFnvPrime ^ byte;
        };
        if (cp <= 0xFFFF) {
            feed(static_cast<uint16_t>(cp));
        } else {
            const char32_t adjusted = cp - 0x10000;
            feed(static_cast<uint16_t>(0xD800 + (adjusted >> 10)));
            feed(static_cast<uint16_t>(0xDC00 + (adjusted & 0x3FF)));
        }
    }
    return {static_cast<int64_t>(h1), static_cast<int64_t>(h2 | 1)};
}

void add_bloom(std::vector<uint8_t>& bloom, size_t bits, std::string_view value) {
    const auto [h1, h2] = hashes(value);
    for (size_t index = 0; index < kBloomHashes; ++index) {
        const uint64_t product = static_cast<uint64_t>(static_cast<int64_t>(index)) *
                                 static_cast<uint64_t>(h2);
        const uint64_t sum = static_cast<uint64_t>(h1) + product;
        int64_t remainder = static_cast<int64_t>(sum) % static_cast<int64_t>(bits);
        if (remainder < 0) {
            remainder += static_cast<int64_t>(bits);
        }
        const size_t bit = static_cast<size_t>(remainder);
        bloom[bit / 8] |= static_cast<uint8_t>(1u << (bit % 8));
    }
}

uint32_t read_be_u32(std::string_view data, size_t offset) {
    return (static_cast<uint32_t>(static_cast<uint8_t>(data[offset])) << 24) |
           (static_cast<uint32_t>(static_cast<uint8_t>(data[offset + 1])) << 16) |
           (static_cast<uint32_t>(static_cast<uint8_t>(data[offset + 2])) << 8) |
           static_cast<uint32_t>(static_cast<uint8_t>(data[offset + 3]));
}

void write_u32(std::vector<uint8_t>& out, uint32_t value) {
    out.push_back(static_cast<uint8_t>((value >> 24) & 0xFF));
    out.push_back(static_cast<uint8_t>((value >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((value >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(value & 0xFF));
}

struct OwnedRule {
    std::string pattern;
    std::string source;
    uint8_t flags = 0;
    std::optional<std::string> app_scope;
    std::optional<std::string> denyallow;
    std::optional<std::string> dns_type;
};

std::optional<std::vector<uint8_t>> compile_packed_with(std::string_view payload,
                                                        bool dedupe_hierarchy) {
    Reader reader(payload);
    const auto count_value = reader.u32();
    if (!count_value.has_value()) {
        return std::nullopt;
    }
    const size_t count = static_cast<size_t>(*count_value);
    if (count > payload.size()) {
        return std::nullopt;
    }
    std::vector<OwnedRule> owned;
    owned.reserve(count);
    for (size_t index = 0; index < count; ++index) {
        const auto pattern = reader.string();
        if (!pattern.has_value()) {
            return std::nullopt;
        }
        const auto source = reader.string();
        if (!source.has_value()) {
            return std::nullopt;
        }
        const auto flags = reader.u8();
        if (!flags.has_value()) {
            return std::nullopt;
        }
        const auto app_scope = reader.optional_string();
        if (!app_scope.has_value()) {
            return std::nullopt;
        }
        const auto denyallow = reader.optional_string();
        if (!denyallow.has_value()) {
            return std::nullopt;
        }
        const auto dns_type = reader.optional_string();
        if (!dns_type.has_value()) {
            return std::nullopt;
        }
        OwnedRule rule;
        rule.pattern = *pattern;
        rule.source = *source;
        rule.flags = *flags;
        rule.app_scope = *app_scope;
        rule.denyallow = *denyallow;
        rule.dns_type = *dns_type;
        owned.push_back(std::move(rule));
    }
    if (!reader.is_empty()) {
        return std::nullopt;
    }
    auto make_view = [](const OwnedRule& rule) {
        Rule view;
        view.pattern = rule.pattern;
        view.source = rule.source;
        if (rule.app_scope.has_value()) {
            view.app_scope = std::string_view(*rule.app_scope);
        }
        view.app_inverted = (rule.flags & 0b10) != 0;
        view.is_wildcard = (rule.flags & 0b1) != 0;
        if (rule.denyallow.has_value()) {
            view.denyallow = std::string_view(*rule.denyallow);
        }
        view.is_regex = (rule.flags & 0b100) != 0;
        if (rule.dns_type.has_value()) {
            view.dns_type = std::string_view(*rule.dns_type);
        }
        return view;
    };
    std::vector<Rule> rules;
    rules.reserve(owned.size());
    for (const auto& rule : owned) {
        rules.push_back(make_view(rule));
    }
    if (!dedupe_hierarchy) {
        return compile(rules);
    }
    std::unordered_map<std::string, bool> patterns;
    for (const auto& rule : rules) {
        if (is_plain(rule)) {
            patterns.emplace(normalized_pattern(rule.pattern), true);
        }
    }
    std::vector<Rule> filtered;
    filtered.reserve(rules.size());
    for (const auto& rule : rules) {
        if (!is_plain(rule)) {
            filtered.push_back(rule);
            continue;
        }
        const std::string pattern = normalized_pattern(rule.pattern);
        const bool covered = has_strict_ancestor(pattern, [&](std::string_view candidate) {
            return patterns.find(std::string(candidate)) != patterns.end();
        });
        if (!covered) {
            filtered.push_back(rule);
        }
    }
    return compile(filtered);
}

}  // namespace

bool is_plain(const Rule& rule) {
    return !is_skipped(rule);
}

Validation validate_header(std::string_view header, uint64_t file_length) {
    if (file_length < kHeaderSize || header.size() < kHeaderSize) {
        return Validation{ValidationKind::Header, 0};
    }
    const uint32_t magic = read_be_u32(header, 0);
    if (magic != kMagic) {
        return Validation{ValidationKind::Header, 0};
    }
    const uint32_t version = read_be_u32(header, 4);
    if (version != kVersion) {
        return Validation{ValidationKind::Version, 0};
    }
    const int32_t nodes = static_cast<int32_t>(read_be_u32(header, 8));
    const int32_t edges = static_cast<int32_t>(read_be_u32(header, 12));
    const int32_t sources = static_cast<int32_t>(read_be_u32(header, 16));
    const int32_t bloom_bits = static_cast<int32_t>(read_be_u32(header, 20));
    const int32_t bloom_bytes = static_cast<int32_t>(read_be_u32(header, 24));
    const int32_t labels_bytes = static_cast<int32_t>(read_be_u32(header, 28));
    const int32_t sources_bytes = static_cast<int32_t>(read_be_u32(header, 32));
    if (nodes <= 0 || edges < 0 || sources < 0 || bloom_bits <= 0) {
        return Validation{ValidationKind::Counts, 0};
    }
    const int64_t expected = static_cast<int64_t>(kHeaderSize) +
                             static_cast<int64_t>(bloom_bytes) +
                             static_cast<int64_t>(nodes) * static_cast<int64_t>(kNodeSize) +
                             static_cast<int64_t>(edges) * static_cast<int64_t>(kEdgeSize) +
                             static_cast<int64_t>(labels_bytes) +
                             static_cast<int64_t>(sources_bytes);
    if (expected < 0 || static_cast<uint64_t>(expected) != file_length) {
        return Validation{ValidationKind::Sections,
                          expected < 0 ? 0u : static_cast<uint64_t>(expected)};
    }
    return Validation{ValidationKind::Ok, 0};
}

std::vector<uint8_t> compile(const std::vector<Rule>& rules) {
    std::vector<Node> nodes(1);
    std::string labels;
    std::unordered_map<std::string, std::pair<uint32_t, uint32_t>> label_spans;
    std::map<std::tuple<uint32_t, uint32_t, uint32_t>, uint32_t> edges;
    std::string patterns;
    std::vector<std::string_view> sources;
    size_t rule_count = 0;

    auto intern = [&](std::string_view label) -> std::pair<uint32_t, uint32_t> {
        const auto found = label_spans.find(std::string(label));
        if (found != label_spans.end()) {
            return found->second;
        }
        const uint32_t start = static_cast<uint32_t>(labels.size());
        labels.append(label);
        const std::pair<uint32_t, uint32_t> span{
            start, static_cast<uint32_t>(label.size())};
        label_spans.emplace(std::string(label), span);
        return span;
    };

    for (const auto& rule : rules) {
        if (is_skipped(rule)) {
            continue;
        }
        const std::string lowered = lowercase(rule.pattern);
        std::string_view pattern = lowered;
        while (!pattern.empty() && pattern.back() == '.') {
            pattern.remove_suffix(1);
        }
        const uint32_t pattern_start = static_cast<uint32_t>(patterns.size());
        patterns.append(pattern);
        const uint32_t pattern_end = static_cast<uint32_t>(patterns.size());

        size_t node = 0;
        size_t end = pattern.size();
        while (end > 0) {
            const size_t dot = pattern.substr(0, end).rfind('.');
            const size_t start = dot == std::string_view::npos ? 0 : dot + 1;
            const auto span = intern(pattern.substr(start, end - start));
            const auto key = std::make_tuple(static_cast<uint32_t>(node), span.first, span.second);
            const auto found = edges.find(key);
            if (found != edges.end()) {
                node = found->second;
            } else {
                const uint32_t child = static_cast<uint32_t>(nodes.size());
                nodes.emplace_back();
                edges.emplace(key, child);
                nodes[node].children.push_back(LabelRef{span.first, span.second, child});
                node = child;
            }
            end = dot == std::string_view::npos ? 0 : dot;
        }
        bool keep_existing = false;
        if (nodes[node].source.has_value()) {
            keep_existing = unicode::compare_utf16(rule.source, *nodes[node].source) >= 0;
        }
        if (!keep_existing) {
            nodes[node].source = rule.source;
        }
        nodes[node].pattern = std::make_pair(pattern_start, pattern_end);
        sources.push_back(rule.source);
        ++rule_count;
    }

    std::vector<std::string_view> source_names = sources;
    std::stable_sort(source_names.begin(), source_names.end(),
                     [](std::string_view left, std::string_view right) {
                         return unicode::compare_utf16(left, right) < 0;
                     });
    source_names.erase(std::unique(source_names.begin(), source_names.end()), source_names.end());
    std::unordered_map<std::string, uint32_t> source_ids;
    for (size_t index = 0; index < source_names.size(); ++index) {
        source_ids.emplace(std::string(source_names[index]), static_cast<uint32_t>(index));
    }

    std::vector<size_t> order;
    order.reserve(nodes.size());
    std::vector<size_t> node_indices(nodes.size(), static_cast<size_t>(-1));
    assign_order(0, nodes, labels, order, node_indices);

    std::vector<uint8_t> out_labels;
    out_labels.reserve(labels.size());
    std::vector<std::tuple<uint32_t, uint32_t, uint32_t>> flat_edges;
    std::vector<std::tuple<int32_t, uint32_t, uint32_t>> flat_nodes;
    flat_nodes.reserve(nodes.size());
    for (const size_t node : order) {
        const uint32_t first_edge = static_cast<uint32_t>(flat_edges.size());
        for (const auto& child : sorted_children(nodes[node], labels)) {
            const uint32_t offset = static_cast<uint32_t>(out_labels.size());
            const std::string_view label = label_of(child, labels);
            out_labels.insert(out_labels.end(), label.begin(), label.end());
            flat_edges.emplace_back(offset, static_cast<uint32_t>(label.size()),
                                    static_cast<uint32_t>(node_indices[child.child]));
        }
        const int32_t source = nodes[node].source.has_value()
                                   ? static_cast<int32_t>(source_ids.at(
                                         std::string(*nodes[node].source)))
                                   : -1;
        flat_nodes.emplace_back(source, first_edge,
                                static_cast<uint32_t>(flat_edges.size() - first_edge));
    }

    const size_t bloom_bits = std::max(rule_count * 10, size_t{64});
    const size_t bloom_bytes = (bloom_bits + 7) / 8;
    std::vector<uint8_t> bloom(bloom_bytes, 0);
    for (const size_t node : order) {
        if (nodes[node].pattern.has_value()) {
            const auto [start, end] = *nodes[node].pattern;
            add_bloom(bloom, bloom_bits, std::string_view(patterns).substr(start, end - start));
        }
    }

    size_t source_bytes = 0;
    for (const auto name : source_names) {
        source_bytes += 4 + name.size();
    }
    std::vector<uint8_t> out;
    out.reserve(kHeaderInts * 4 + bloom.size() + flat_nodes.size() * kNodeSize +
                flat_edges.size() * kEdgeSize + out_labels.size() + source_bytes);
    for (const uint32_t value : {kMagic, kVersion, static_cast<uint32_t>(flat_nodes.size()),
                                 static_cast<uint32_t>(flat_edges.size()),
                                 static_cast<uint32_t>(source_names.size()),
                                 static_cast<uint32_t>(bloom_bits),
                                 static_cast<uint32_t>(bloom_bytes),
                                 static_cast<uint32_t>(out_labels.size()),
                                 static_cast<uint32_t>(source_bytes)}) {
        write_u32(out, value);
    }
    out.insert(out.end(), bloom.begin(), bloom.end());
    for (const auto& [source, first_edge, edge_count] : flat_nodes) {
        write_u32(out, static_cast<uint32_t>(source));
        write_u32(out, first_edge);
        write_u32(out, edge_count);
    }
    for (const auto& [label_offset, label_length, child] : flat_edges) {
        write_u32(out, label_offset);
        write_u32(out, label_length);
        write_u32(out, child);
    }
    out.insert(out.end(), out_labels.begin(), out_labels.end());
    for (const auto name : source_names) {
        write_u32(out, static_cast<uint32_t>(name.size()));
        out.insert(out.end(), name.begin(), name.end());
    }
    return out;
}

std::optional<std::vector<uint8_t>> compile_packed(std::string_view payload) {
    return compile_packed_with(payload, false);
}

std::optional<std::vector<uint8_t>> compile_packed_deduped(std::string_view payload) {
    return compile_packed_with(payload, true);
}

}  // namespace diting::rule_core::dtri
