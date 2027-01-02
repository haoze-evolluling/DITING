#include "kernels/rule_core/jni_payload.hpp"

#include <algorithm>
#include <string>
#include <tuple>
#include <utility>
#include <vector>

#include "kernels/rule_core/dtri.hpp"
#include "kernels/rule_core/index_layout.hpp"
#include "kernels/rule_core/payload.hpp"
#include "kernels/rule_core/snapshot_plan.hpp"

namespace diting::rule_core::jni_payload {
namespace {

std::optional<snapshot_plan::Half> read_half(Reader& reader) {
    const auto normal_tag = reader.u8();
    if (!normal_tag.has_value()) {
        return std::nullopt;
    }
    const auto normal = snapshot_plan::outcome_from_tag(*normal_tag);
    if (!normal.has_value()) {
        return std::nullopt;
    }
    const auto important_tag = reader.u8();
    if (!important_tag.has_value()) {
        return std::nullopt;
    }
    const auto important = snapshot_plan::outcome_from_tag(*important_tag);
    if (!important.has_value()) {
        return std::nullopt;
    }
    return snapshot_plan::Half(*normal, *important);
}

std::optional<std::vector<std::pair<std::string, std::vector<std::string>>>> read_packages(
    Reader& reader) {
    const auto count_value = reader.u32();
    if (!count_value.has_value()) {
        return std::nullopt;
    }
    const size_t count = static_cast<size_t>(*count_value);
    std::vector<std::pair<std::string, std::vector<std::string>>> packages;
    packages.reserve(std::min<size_t>(count, 4096));
    for (size_t index = 0; index < count; ++index) {
        const auto package = reader.string();
        if (!package.has_value()) {
            return std::nullopt;
        }
        const auto domain_count_value = reader.u32();
        if (!domain_count_value.has_value()) {
            return std::nullopt;
        }
        const size_t domain_count = static_cast<size_t>(*domain_count_value);
        std::vector<std::string> domains;
        domains.reserve(std::min<size_t>(domain_count, 4096));
        for (size_t domain = 0; domain < domain_count; ++domain) {
            const auto value = reader.string();
            if (!value.has_value()) {
                return std::nullopt;
            }
            domains.push_back(*value);
        }
        packages.emplace_back(*package, std::move(domains));
    }
    return packages;
}

void write_packages(
    Writer& writer,
    const std::vector<std::pair<std::string, std::vector<std::string>>>& packages) {
    writer.u32(static_cast<uint32_t>(packages.size()));
    for (const auto& [package, domains] : packages) {
        writer.string(package);
        writer.u32(static_cast<uint32_t>(domains.size()));
        for (const auto& domain : domains) {
            writer.string(domain);
        }
    }
}

}  // namespace

std::optional<std::vector<uint8_t>> layout_paths(uint8_t dataset) {
    const auto layout = index_layout::layout(dataset);
    if (!layout.has_value()) {
        return std::nullopt;
    }
    Writer writer;
    for (const auto path : {layout->root, layout->domain, layout->hosts, layout->block,
                            layout->block_important, layout->allow, layout->allow_important}) {
        writer.string(path);
    }
    return writer.into_vec();
}

std::optional<std::vector<uint8_t>> dtri_validate(std::string_view payload) {
    Reader reader(payload);
    const auto header = reader.blob();
    const auto file_length = reader.i64();
    if (!header.has_value() || !file_length.has_value() || !reader.finish()) {
        return std::nullopt;
    }
    const uint64_t length = *file_length < 0 ? 0u : static_cast<uint64_t>(*file_length);
    const auto validation = dtri::validate_header(*header, length);
    uint8_t status = 0;
    uint64_t expected = 0;
    switch (validation.kind) {
        case dtri::ValidationKind::Ok:
            status = 0;
            expected = length;
            break;
        case dtri::ValidationKind::Header:
            status = 1;
            break;
        case dtri::ValidationKind::Version:
            status = 2;
            break;
        case dtri::ValidationKind::Counts:
            status = 3;
            break;
        case dtri::ValidationKind::Sections:
            status = 4;
            expected = validation.expected;
            break;
    }
    Writer writer;
    writer.u8(status);
    writer.i64(static_cast<int64_t>(expected));
    return writer.into_vec();
}

std::optional<std::vector<uint8_t>> snapshot_plan_payload(std::string_view payload) {
    Reader reader(payload);
    const auto block = read_half(reader);
    const auto allow = read_half(reader);
    if (!block.has_value() || !allow.has_value() || !reader.finish()) {
        return std::nullopt;
    }
    const auto plan = snapshot_plan::plan(*block, *allow);
    const auto flag = [](bool value) -> uint8_t { return value ? 1 : 0; };
    Writer writer;
    writer.u8(flag(plan.compiled));
    writer.u8(flag(plan.settled));
    for (const auto half : {plan.block, plan.allow}) {
        writer.u8(flag(snapshot_plan::outcome_usable(half.normal)));
        writer.u8(flag(snapshot_plan::outcome_usable(half.important)));
    }
    writer.u8(flag(plan.block.special_rows_only()));
    writer.u8(flag(plan.allow.special_rows_only()));
    return writer.into_vec();
}

std::optional<std::vector<uint8_t>> trie_paths_payload(std::string_view payload) {
    Reader reader(payload);
    const auto directory_ok = reader.u8();
    if (!directory_ok.has_value()) {
        return std::nullopt;
    }
    const auto count_value = reader.u32();
    if (!count_value.has_value() || *count_value != 4) {
        return std::nullopt;
    }
    std::vector<std::tuple<std::string, bool, int64_t>> entries;
    entries.reserve(4);
    for (size_t index = 0; index < 4; ++index) {
        const auto path = reader.string();
        const auto exists = reader.u8();
        const auto length = reader.i64();
        if (!path.has_value() || !exists.has_value() || !length.has_value()) {
            return std::nullopt;
        }
        entries.emplace_back(*path, *exists != 0, *length);
    }
    if (!reader.finish()) {
        return std::nullopt;
    }
    Writer writer;
    for (const auto& path : snapshot_plan::trie_paths(*directory_ok != 0, entries)) {
        if (path.has_value()) {
            writer.u8(1);
            writer.string(*path);
        } else {
            writer.u8(0);
        }
    }
    return writer.into_vec();
}

std::optional<std::vector<uint8_t>> app_allowlist_payload(std::string_view payload) {
    Reader reader(payload);
    const auto packages = read_packages(reader);
    if (!packages.has_value() || !reader.finish()) {
        return std::nullopt;
    }
    Writer writer;
    write_packages(writer, snapshot_plan::app_allowlist(*packages));
    return writer.into_vec();
}

std::optional<std::vector<uint8_t>> rule_fingerprint_payload(std::string_view payload) {
    Reader reader(payload);
    const auto count_value = reader.u32();
    if (!count_value.has_value()) {
        return std::nullopt;
    }
    const size_t count = static_cast<size_t>(*count_value);
    std::vector<std::pair<std::string, snapshot_plan::TableCounts>> parts;
    parts.reserve(std::min<size_t>(count, 64));
    for (size_t index = 0; index < count; ++index) {
        const auto table = reader.string();
        if (!table.has_value()) {
            return std::nullopt;
        }
        const auto tag = reader.u8();
        if (!tag.has_value()) {
            return std::nullopt;
        }
        snapshot_plan::TableCounts counts;
        if (*tag == 0) {
            counts = std::nullopt;
        } else if (*tag == 1) {
            const auto rows = reader.i64();
            const auto first = reader.i64();
            const auto second = reader.i64();
            if (!rows.has_value() || !first.has_value() || !second.has_value()) {
                return std::nullopt;
            }
            counts = std::make_tuple(*rows, *first, *second);
        } else {
            return std::nullopt;
        }
        parts.emplace_back(*table, counts);
    }
    if (!reader.finish()) {
        return std::nullopt;
    }
    Writer writer;
    writer.string(snapshot_plan::fingerprint(parts));
    return writer.into_vec();
}

std::optional<std::vector<uint8_t>> rewrite_rules_payload(std::string_view payload) {
    Reader reader(payload);
    const auto count_value = reader.u32();
    if (!count_value.has_value()) {
        return std::nullopt;
    }
    const size_t count = static_cast<size_t>(*count_value);
    std::vector<std::pair<std::string, std::string>> rows;
    rows.reserve(std::min<size_t>(count, 4096));
    for (size_t index = 0; index < count; ++index) {
        const auto pattern = reader.string();
        const auto target = reader.string();
        if (!pattern.has_value() || !target.has_value()) {
            return std::nullopt;
        }
        rows.emplace_back(*pattern, *target);
    }
    if (!reader.finish()) {
        return std::nullopt;
    }
    const auto deduped = snapshot_plan::rewrite_rules(std::move(rows));
    Writer writer;
    writer.u32(static_cast<uint32_t>(deduped.size()));
    for (const auto& [pattern, target] : deduped) {
        writer.string(pattern);
        writer.string(target);
    }
    return writer.into_vec();
}

}  // namespace diting::rule_core::jni_payload
