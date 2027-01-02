#include "kernels/agent/agent.hpp"

#include <cstdint>
#include <optional>
#include <string>
#include <utility>
#include <vector>

namespace diting::agent {

void write_summary(wire::Writer& writer, const Summary& summary) {
    writer.u32(summary.dns_samples);
    writer.u32(summary.blocked_dns);
    writer.u32(summary.rewritten_dns);
    writer.u32(summary.cached_dns);
    writer.u32(summary.http_samples);
    writer.u32(summary.blocked_http);
    writer.u32(summary.bypassed_http);
    writer.opt_string(summary.unavailable_reason);
    writer.u32(static_cast<uint32_t>(summary.top_domains.size()));
    for (const auto& [domain, count] : summary.top_domains) {
        writer.string(domain);
        writer.u32(count);
    }
}

std::optional<Summary> read_summary(wire::Reader& reader) {
    const auto dns_samples = reader.u32();
    if (!dns_samples.has_value()) {
        return std::nullopt;
    }
    const auto blocked_dns = reader.u32();
    if (!blocked_dns.has_value()) {
        return std::nullopt;
    }
    const auto rewritten_dns = reader.u32();
    if (!rewritten_dns.has_value()) {
        return std::nullopt;
    }
    const auto cached_dns = reader.u32();
    if (!cached_dns.has_value()) {
        return std::nullopt;
    }
    const auto http_samples = reader.u32();
    if (!http_samples.has_value()) {
        return std::nullopt;
    }
    const auto blocked_http = reader.u32();
    if (!blocked_http.has_value()) {
        return std::nullopt;
    }
    const auto bypassed_http = reader.u32();
    if (!bypassed_http.has_value()) {
        return std::nullopt;
    }
    const auto unavailable_reason = reader.opt_string();
    if (!unavailable_reason.has_value()) {
        return std::nullopt;
    }
    const auto count = reader.u32();
    if (!count.has_value()) {
        return std::nullopt;
    }
    std::vector<std::pair<std::string, uint32_t>> top_domains;
    const uint32_t reserve = *count < 64 ? *count : 64;
    top_domains.reserve(reserve);
    for (uint32_t index = 0; index < *count; ++index) {
        const auto domain = reader.string();
        if (!domain.has_value()) {
            return std::nullopt;
        }
        const auto hits = reader.u32();
        if (!hits.has_value()) {
            return std::nullopt;
        }
        top_domains.emplace_back(*domain, *hits);
    }
    Summary summary;
    summary.dns_samples = *dns_samples;
    summary.blocked_dns = *blocked_dns;
    summary.rewritten_dns = *rewritten_dns;
    summary.cached_dns = *cached_dns;
    summary.top_domains = std::move(top_domains);
    summary.http_samples = *http_samples;
    summary.blocked_http = *blocked_http;
    summary.bypassed_http = *bypassed_http;
    summary.unavailable_reason = *unavailable_reason;
    return summary;
}

}  // namespace diting::agent
