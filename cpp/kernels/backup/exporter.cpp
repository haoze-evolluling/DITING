#include "kernels/backup/exporter.hpp"

#include <cerrno>
#include <cstring>
#include <filesystem>
#include <fstream>
#include <string>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/backup/export_values.hpp"
#include "kernels/backup/value.hpp"

namespace diting::backup {
namespace {

struct BuiltDocument {
    json::Value document;
    json::Value included;
    json::Value counts;
    json::Value skipped;
};

uint64_t count_of(const json::Value& value) {
    if (value.is_null()) {
        return 0;
    }
    if (value.is_array() || value.is_object()) {
        return static_cast<uint64_t>(value.size());
    }
    return 1;
}

BuiltDocument build_document(const json::Value& input) {
    const int64_t now = value::integer(input, "nowMs").value_or(0);
    std::vector<std::string> requested;
    if (const auto* groups = value::list(input, "groups"); groups != nullptr) {
        for (const auto& key : *groups) {
            if (key.is_string()) {
                requested.push_back(key.get_ref<const std::string&>());
            }
        }
    }
    const json::Value null_value(nullptr);
    const auto* fields_ptr = value::get(input, "fields");
    const json::Value& fields = fields_ptr == nullptr ? null_value : *fields_ptr;
    const std::vector<Group> wanted = ordered_keys(requested);

    json::Value data = json::Value::object();
    json::Value counts = json::Value::object();
    json::Value included = json::Value::array();
    json::Value skipped = json::Value::array();

    for (const Group group : kOrder) {
        bool selected = false;
        for (const Group candidate : wanted) {
            if (candidate == group) {
                selected = true;
                break;
            }
        }
        if (!selected) {
            continue;
        }
        const auto* source_ptr = value::get(fields, group_key(group));
        const json::Value& source = source_ptr == nullptr ? null_value : *source_ptr;
        const auto built = export_values::build(group, source);
        if (built.has_value()) {
            counts[group_key(group)] = count_of(*built);
            data[group_key(group)] = *built;
            included.push_back(group_key(group));
        } else {
            skipped.push_back(skip_entry(group, built.error()));
        }
    }

    json::Value document{
        {"format", kBackupFormat},
        {"version", kBackupVersion},
        {"exportedAt", now},
        {"data", std::move(data)},
        {"selection", included},
    };
    return BuiltDocument{
        std::move(document),
        std::move(included),
        std::move(counts),
        std::move(skipped),
    };
}

std::optional<std::string> write_document(const json::Value& document, const std::string& path) {
    const std::string text = serialize_document(document);
    std::error_code ec;
    const std::u8string u8_path(path.begin(), path.end());
    const std::filesystem::path fs_path(u8_path);
    std::ofstream file(fs_path, std::ios::binary | std::ios::trunc);
    if (!file.is_open()) {
        const int code = errno;
        return std::string("failed to create file: ") + std::strerror(code);
    }
    file.write(text.data(), static_cast<std::streamsize>(text.size()));
    file.flush();
    if (!file.good()) {
        const int code = errno;
        file.close();
        return std::string("failed to write file: ") + std::strerror(code);
    }
    file.close();
    if (file.fail()) {
        const int code = errno;
        return std::string("failed to close file: ") + std::strerror(code);
    }
    (void)ec;
    return std::nullopt;
}

std::pair<size_t, size_t> line_column_at(std::string_view text, size_t index) {
    size_t line = 1;
    size_t line_start = 0;
    const size_t limit = index <= text.size() ? index : text.size();
    for (size_t i = 0; i < limit; ++i) {
        if (text[i] == '\n') {
            ++line;
            line_start = i + 1;
        }
    }
    return {line, limit - line_start + 1};
}

std::string location_text(std::string_view text, size_t index) {
    const auto [line, column] = line_column_at(text, index);
    return "line " + std::to_string(line) + " column " + std::to_string(column);
}

struct ScanOutcome {
    bool complete = false;
    bool in_string = false;
    char top = 0;
};

ScanOutcome scan_json(std::string_view text) {
    std::vector<char> stack;
    bool in_string = false;
    bool escaped = false;
    bool started = false;
    size_t index = 0;
    while (index < text.size()) {
        const char ch = text[index];
        if (in_string) {
            if (escaped) {
                escaped = false;
            } else if (ch == '\\') {
                escaped = true;
            } else if (ch == '"') {
                in_string = false;
                if (stack.empty() && started) {
                    return ScanOutcome{true, false, 0};
                }
            }
            ++index;
            continue;
        }
        if (ch == '"') {
            in_string = true;
            started = true;
            ++index;
            continue;
        }
        if (ch == '{' || ch == '[') {
            stack.push_back(ch == '{' ? '}' : ']');
            started = true;
            ++index;
            continue;
        }
        if (ch == '}' || ch == ']') {
            if (stack.empty() || stack.back() != ch) {
                break;
            }
            stack.pop_back();
            ++index;
            if (stack.empty()) {
                return ScanOutcome{true, false, 0};
            }
            continue;
        }
        if (stack.empty()) {
            if (ch == ' ' || ch == '\t' || ch == '\r' || ch == '\n') {
                ++index;
                continue;
            }
            started = true;
            while (index < text.size()) {
                const char token = text[index];
                if (token == ' ' || token == '\t' || token == '\r' || token == '\n' ||
                    token == ',' || token == ']' || token == '}') {
                    break;
                }
                ++index;
            }
            return ScanOutcome{true, false, 0};
        }
        ++index;
    }
    return ScanOutcome{false, in_string, stack.empty() ? static_cast<char>(0) : stack.back()};
}

std::string json_error_message(std::string_view text) {
    try {
        const auto parsed = json::Value::parse(text.begin(), text.end());
        (void)parsed;
    } catch (const nlohmann::json::parse_error& error) {
        const std::string detail = error.what();
        if (detail.find("expected end of input") != std::string::npos) {
            const ScanOutcome scan = scan_json(text);
            if (scan.complete) {
                size_t index = 0;
                while (index < text.size()) {
                    const char ch = text[index];
                    if (ch == '{' || ch == '[') {
                        int depth = 0;
                        bool in_string = false;
                        bool escaped = false;
                        while (index < text.size()) {
                            const char inner = text[index];
                            if (in_string) {
                                if (escaped) {
                                    escaped = false;
                                } else if (inner == '\\') {
                                    escaped = true;
                                } else if (inner == '"') {
                                    in_string = false;
                                }
                            } else if (inner == '"') {
                                in_string = true;
                            } else if (inner == '{' || inner == '[') {
                                ++depth;
                            } else if (inner == '}' || inner == ']') {
                                --depth;
                                if (depth == 0) {
                                    ++index;
                                    break;
                                }
                            }
                            ++index;
                        }
                        break;
                    }
                    if (ch == '"') {
                        ++index;
                        bool escaped = false;
                        while (index < text.size()) {
                            const char inner = text[index];
                            if (escaped) {
                                escaped = false;
                            } else if (inner == '\\') {
                                escaped = true;
                            } else if (inner == '"') {
                                ++index;
                                break;
                            }
                            ++index;
                        }
                        break;
                    }
                    if (ch != ' ' && ch != '\t' && ch != '\r' && ch != '\n') {
                        while (index < text.size() && text[index] != ' ' && text[index] != '\t' &&
                               text[index] != '\r' && text[index] != '\n') {
                            ++index;
                        }
                        break;
                    }
                    ++index;
                }
                while (index < text.size() && (text[index] == ' ' || text[index] == '\t' ||
                                               text[index] == '\r' || text[index] == '\n')) {
                    ++index;
                }
                if (index < text.size()) {
                    return "trailing characters at " + location_text(text, index);
                }
            }
        }
        if (detail.find("unexpected end of input") != std::string::npos) {
            const ScanOutcome scan = scan_json(text);
            std::string context = "a value";
            if (scan.in_string) {
                context = "a string";
            } else if (scan.top == '}') {
                context = "an object";
            } else if (scan.top == ']') {
                context = "a list";
            }
            const size_t index = text.empty() ? 0 : text.size() - 1;
            const auto [line, column] = line_column_at(text, index);
            return "EOF while parsing " + context + " at line " + std::to_string(line) +
                   " column " + std::to_string(column);
        }
        const size_t byte = error.byte == 0 ? 1 : error.byte;
        const size_t offset = byte <= text.size() ? byte - 1 : text.size();
        const std::string location = location_text(text, offset);
        if (detail.find("parsing object key") != std::string::npos) {
            return "key must be a string at " + location;
        }
        if (detail.find("object separator") != std::string::npos) {
            return "expected `:` at " + location;
        }
        return "expected value at " + location;
    } catch (...) {
        return "invalid JSON";
    }
    return "invalid JSON";
}

}  // namespace

const char* envelope_kind_name(EnvelopeKind kind) {
    switch (kind) {
        case EnvelopeKind::Empty:
            return "empty";
        case EnvelopeKind::NotJson:
            return "notJson";
        case EnvelopeKind::RootNotObject:
            return "rootNotObject";
        case EnvelopeKind::NotBackup:
            return "notBackup";
        case EnvelopeKind::NoVersion:
            return "noVersion";
        case EnvelopeKind::TooNew:
            return "tooNew";
        case EnvelopeKind::NoData:
            return "noData";
    }
    return "";
}

EnvelopeCheck check_envelope_with_message(std::string_view text) {
    const std::string_view trimmed = unicode::trim(text);
    if (trimmed.empty()) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::Empty, std::nullopt},
                             std::nullopt};
    }
    const auto parsed = json::parse(trimmed);
    if (!parsed.has_value()) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::NotJson, std::nullopt},
                             json_error_message(trimmed)};
    }
    if (!parsed->is_object()) {
        return EnvelopeCheck{std::nullopt,
                             EnvelopeError{EnvelopeKind::RootNotObject, std::nullopt},
                             std::nullopt};
    }
    const auto format = json::as_str(value::get(*parsed, "format"));
    if (!format.has_value() || *format != kBackupFormat) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::NotBackup, std::nullopt},
                             std::nullopt};
    }
    const auto* version = value::get(*parsed, "version");
    if (version == nullptr) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::NoVersion, std::nullopt},
                             std::nullopt};
    }
    if (!version->is_number()) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::NotBackup, std::nullopt},
                             std::nullopt};
    }
    const int64_t version_number = json::as_i64(*version).value_or(kBackupVersion);
    if (version_number > kBackupVersion) {
        return EnvelopeCheck{std::nullopt,
                             EnvelopeError{EnvelopeKind::TooNew, version_number}, std::nullopt};
    }
    if (version_number < 1) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::NotBackup, std::nullopt},
                             std::nullopt};
    }
    const auto* data = value::get(*parsed, "data");
    if (data == nullptr || !data->is_object()) {
        return EnvelopeCheck{std::nullopt, EnvelopeError{EnvelopeKind::NoData, std::nullopt},
                             std::nullopt};
    }
    return EnvelopeCheck{*parsed, EnvelopeError{}, std::nullopt};
}

std::vector<Group> present_groups(const json::Value& data) {
    std::vector<std::string> keys;
    if (data.is_object()) {
        keys.reserve(data.size());
        for (auto it = data.begin(); it != data.end(); ++it) {
            keys.push_back(it.key());
        }
    }
    return ordered_keys(keys);
}

std::string serialize_document(const json::Value& document) {
    std::string text = json::dump_pretty(document);
    text.push_back('\n');
    return text;
}

namespace exporter {

json::Value run_to_file(const json::Value& input) {
    const auto* path_value = value::get(input, "outputPath");
    const auto path = json::as_str(path_value);
    if (!path.has_value()) {
        return json::Value{{"error", "missingOutputPath"}};
    }
    BuiltDocument built = build_document(input);
    const auto failure = write_document(built.document, std::string(*path));
    if (failure.has_value()) {
        return json::Value{{"error", "writeFailed"}, {"detail", *failure}};
    }
    return json::Value{
        {"included", std::move(built.included)},
        {"counts", std::move(built.counts)},
        {"skipped", std::move(built.skipped)},
    };
}

json::Value run(const json::Value& input) {
    if (value::get(input, "outputPath") != nullptr) {
        return run_to_file(input);
    }
    BuiltDocument built = build_document(input);
    return json::Value{
        {"content", serialize_document(built.document)},
        {"included", std::move(built.included)},
        {"counts", std::move(built.counts)},
        {"skipped", std::move(built.skipped)},
    };
}

}  // namespace exporter

}  // namespace diting::backup
