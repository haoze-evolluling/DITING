#include "kernels/log/api.hpp"

#include <algorithm>
#include <cstring>

#include "kernels/log/payload.hpp"

namespace diting::log::api {
namespace {

constexpr size_t kMaxEntriesHint = 4096;
constexpr size_t kMaxSectionsHint = 64;

std::optional<std::vector<StoreEntry>> read_entries(Reader& reader) {
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<StoreEntry> entries;
    entries.reserve(std::min<size_t>(*count, kMaxEntriesHint));
    for (uint32_t index = 0; index < *count; ++index) {
        StoreEntry entry;
        const auto name = reader.text();
        if (!name) return std::nullopt;
        entry.name = std::string(*name);
        const auto last_modified = reader.i64();
        if (!last_modified) return std::nullopt;
        entry.last_modified = *last_modified;
        const auto length = reader.i64();
        if (!length) return std::nullopt;
        entry.length = *length;
        entries.push_back(std::move(entry));
    }
    return entries;
}

void write_entries(Writer& writer, const std::vector<StoreEntry>& entries) {
    writer.u32(static_cast<uint32_t>(entries.size()));
    for (const auto& entry : entries) {
        writer.string(entry.name);
        writer.i64(entry.last_modified);
        writer.i64(entry.length);
    }
}

std::vector<uint8_t> event_answer(const std::optional<std::string>& line) {
    const std::string_view text = line.has_value() ? std::string_view(*line) : std::string_view{};
    Writer writer(1 + 4 + text.size());
    writer.u8(line.has_value() ? 1 : 0);
    writer.string(text);
    return std::move(writer).into_vec();
}

void write_mirror_row(Writer& writer, const MirrorRow& row) {
    writer.string(row.entry.key);
    writer.string(row.entry.query_name);
    writer.i32(row.entry.query_type);
    writer.i32(row.entry.query_class);
    writer.i64(row.entry.created_at);
    writer.i64(row.entry.expires_at);
    writer.i64(row.entry.last_hit_at);
    writer.i64(row.entry.hit_count);
    writer.i64(row.entry.original_ttl_seconds);
    writer.string(row.ttl_offsets);
    const std::string_view response =
        row.response.empty()
            ? std::string_view{}
            : std::string_view(reinterpret_cast<const char*>(row.response.data()),
                               row.response.size());
    writer.blob(response);
    writer.i32(row.entry.response_size);
}

}  // namespace

std::optional<std::vector<uint8_t>> store_index(std::string_view payload) {
    Reader reader(payload);
    auto entries = read_entries(reader);
    if (!entries || !reader.finish()) {
        return std::nullopt;
    }
    const StoreIndex index = index_store_entries(std::move(*entries));
    Writer writer;
    writer.u32(static_cast<uint32_t>(index.keep));
    write_entries(writer, index.files);
    return std::move(writer).into_vec();
}

std::optional<std::vector<uint8_t>> store_document(std::string_view payload) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<StoreSection> sections;
    sections.reserve(std::min<size_t>(*count, kMaxSectionsHint));
    for (uint32_t index = 0; index < *count; ++index) {
        StoreSection section;
        const auto name = reader.text();
        if (!name) return std::nullopt;
        section.name = std::string(*name);
        const auto present = reader.u8();
        if (!present) return std::nullopt;
        if (*present == 0) {
            section.content = std::nullopt;
        } else if (*present == 1) {
            const auto content = reader.text();
            if (!content) return std::nullopt;
            section.content = std::string(*content);
        } else {
            return std::nullopt;
        }
        sections.push_back(std::move(section));
    }
    const auto crash = reader.text();
    if (!crash) return std::nullopt;
    const auto exported_at = reader.text();
    if (!exported_at || !reader.finish()) {
        return std::nullopt;
    }
    static constexpr char kHeader[] = "\x01\0\0\0\0";
    const auto text =
        render_document(std::string_view(kHeader, 5), sections, *crash, *exported_at);
    if (!text.has_value()) {
        return std::vector<uint8_t>{0};
    }
    std::vector<uint8_t> bytes(text->begin(), text->end());
    const uint32_t length = static_cast<uint32_t>(bytes.size() - 5);
    bytes[1] = static_cast<uint8_t>(length >> 24);
    bytes[2] = static_cast<uint8_t>(length >> 16);
    bytes[3] = static_cast<uint8_t>(length >> 8);
    bytes[4] = static_cast<uint8_t>(length);
    return bytes;
}

std::vector<uint8_t> capture_plan(int32_t pid, int32_t uid, bool detailed) {
    Writer writer;
    writer.i64(kWatchIntervalMs);
    const auto attempts = capture_attempts(pid, uid, detailed);
    writer.u32(static_cast<uint32_t>(attempts.size()));
    for (const auto& attempt : attempts) {
        writer.u32(static_cast<uint32_t>(attempt.size()));
        for (const auto& part : attempt) {
            writer.string(part);
        }
    }
    return std::move(writer).into_vec();
}

std::optional<std::vector<uint8_t>> capture_line(Session& session, std::string_view payload) {
    Reader reader(payload);
    const auto line = reader.text();
    if (!line || !reader.finish()) {
        return std::nullopt;
    }
    const LineCost cost = session.on_line(*line);
    Writer writer(9);
    writer.i64(cost.written);
    writer.u8(cost.rotate ? 1 : 0);
    return std::move(writer).into_vec();
}

std::optional<std::vector<uint8_t>> runtime_event_line(Gate& gate, std::string_view payload,
                                                       int64_t now_ms) {
    Reader reader(payload);
    const auto time_text = reader.text();
    if (!time_text) return std::nullopt;
    const auto level_tag = reader.u8();
    if (!level_tag) return std::nullopt;
    const auto level = level_from_tag(*level_tag);
    if (!level) return std::nullopt;
    const auto module = reader.text();
    if (!module) return std::nullopt;
    const auto code = reader.text();
    if (!code) return std::nullopt;
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    if (!level_at_least(gate.min_level(), *level)) {
        for (uint32_t index = 0; index < *count; ++index) {
            if (!reader.text() || !reader.text()) {
                return std::nullopt;
            }
        }
        if (!reader.finish()) {
            return std::nullopt;
        }
        return event_answer(std::nullopt);
    }
    std::vector<std::pair<std::string, std::string>> fields;
    fields.reserve(std::min<size_t>(*count, 64));
    for (uint32_t index = 0; index < *count; ++index) {
        auto key = reader.string();
        if (!key) return std::nullopt;
        auto value = reader.string();
        if (!value) return std::nullopt;
        fields.emplace_back(std::move(*key), std::move(*value));
    }
    if (!reader.finish()) {
        return std::nullopt;
    }
    Event event;
    event.time_text = std::string(*time_text);
    event.level = *level;
    event.module = std::string(*module);
    event.code = std::string(*code);
    event.fields = std::move(fields);
    const auto line = gate.admit(event, now_ms);
    return event_answer(line);
}

std::vector<uint8_t> mirror_layout() {
    const MirrorLayout layout = ::diting::log::mirror_layout();
    Writer writer;
    writer.i64(layout.max_rows);
    writer.i64(layout.initial_delay_ms);
    writer.i64(layout.interval_ms);
    return std::move(writer).into_vec();
}

std::optional<std::vector<uint8_t>> mirror_rows(std::string_view payload) {
    Reader reader(payload);
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<MirrorEntry> entries;
    entries.reserve(std::min<size_t>(*count, kMaxEntriesHint));
    for (uint32_t index = 0; index < *count; ++index) {
        MirrorEntry entry;
        const auto key = reader.text();
        if (!key) return std::nullopt;
        entry.key = std::string(*key);
        const auto query_name = reader.text();
        if (!query_name) return std::nullopt;
        entry.query_name = std::string(*query_name);
        const auto query_type = reader.i32();
        if (!query_type) return std::nullopt;
        entry.query_type = *query_type;
        const auto query_class = reader.i32();
        if (!query_class) return std::nullopt;
        entry.query_class = *query_class;
        const auto created_at = reader.i64();
        if (!created_at) return std::nullopt;
        entry.created_at = *created_at;
        const auto expires_at = reader.i64();
        if (!expires_at) return std::nullopt;
        entry.expires_at = *expires_at;
        const auto last_hit_at = reader.i64();
        if (!last_hit_at) return std::nullopt;
        entry.last_hit_at = *last_hit_at;
        const auto hit_count = reader.i64();
        if (!hit_count) return std::nullopt;
        entry.hit_count = *hit_count;
        const auto original_ttl_seconds = reader.i64();
        if (!original_ttl_seconds) return std::nullopt;
        entry.original_ttl_seconds = *original_ttl_seconds;
        const auto response_size = reader.i32();
        if (!response_size) return std::nullopt;
        entry.response_size = *response_size;
        entries.push_back(std::move(entry));
    }
    if (!reader.finish()) {
        return std::nullopt;
    }
    Writer writer(payload.size() + 12 * entries.size());
    writer.u32(static_cast<uint32_t>(entries.size()));
    for (auto& entry : entries) {
        const MirrorRow row = project_mirror(std::move(entry));
        writer.write_blob([&row](Writer& inner) { write_mirror_row(inner, row); });
    }
    return std::move(writer).into_vec();
}

}  // namespace diting::log::api
