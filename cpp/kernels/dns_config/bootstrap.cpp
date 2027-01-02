#include "kernels/dns_config/dns_config.hpp"

#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/dns_config/json_writer.hpp"

namespace diting::dns_config {

std::vector<BootstrapRow> parse_custom_bootstrap(const std::optional<std::string>& raw) {
    std::vector<BootstrapRow> rows;
    if (!raw.has_value() || raw->empty()) {
        return rows;
    }
    const auto parsed = json::parse(*raw);
    if (!parsed.has_value() || !parsed->is_array()) {
        return rows;
    }
    rows.reserve(parsed->size());
    for (const auto& item : *parsed) {
        if (!item.is_object()) {
            continue;
        }
        const auto ip_text = json::as_str(json::member(item, "ip"));
        if (!ip_text.has_value()) {
            continue;
        }
        const std::string_view ip = unicode::trim(*ip_text);
        if (ip.empty()) {
            continue;
        }
        const auto id_text = json::as_str(json::member(item, "id"));
        const std::string_view id = id_text.has_value() ? unicode::trim(*id_text) : std::string_view();
        const auto name_text = json::as_str(json::member(item, "name"));
        const std::string_view name =
            name_text.has_value() ? unicode::trim(*name_text) : std::string_view();
        const auto enabled = json::as_bool(json::member(item, "enabled"));
        rows.push_back(BootstrapRow{
            id.empty() ? "custom_" + std::string(ip) : std::string(id),
            name.empty() ? std::string(ip) : std::string(name),
            std::string(ip),
            !(enabled.has_value() && !*enabled),
        });
    }
    return rows;
}

std::string encode_custom_bootstrap(const std::vector<BootstrapRow>& rows) {
    std::string out;
    out.push_back('[');
    bool first_row = true;
    for (const auto& row : rows) {
        json_writer::comma(out, first_row);
        out.push_back('{');
        bool first = true;
        json_writer::field_string(out, first, "id", row.id);
        json_writer::field_string(out, first, "name", row.name);
        json_writer::field_string(out, first, "ip", row.ip);
        json_writer::field_bool(out, first, "enabled", row.enabled);
        out.push_back('}');
    }
    out.push_back(']');
    return out;
}

}  // namespace diting::dns_config
