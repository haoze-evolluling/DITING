#include "kernels/agent/agent.hpp"

#include <algorithm>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/unicode.hpp"

namespace diting::agent {
namespace {

constexpr size_t kTopDomains = 8;

std::string trim_end_whitespace(std::string_view text) {
    size_t last_keep_end = 0;
    size_t pos = 0;
    while (pos < text.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(text, pos, cp)) {
            break;
        }
        if (!unicode::is_whitespace(cp)) {
            last_keep_end = pos;
        }
    }
    return std::string(text.substr(0, last_keep_end));
}

}  // namespace

bool Summary::is_empty() const {
    return dns_samples == 0 && http_samples == 0;
}

std::string Summary::render() const {
    std::string out;
    out.reserve(512);
    out.append("【近期 DNS 监控统计】\n");
    out.append("- 采样数量: ");
    out.append(std::to_string(dns_samples));
    out.append(" 条\n");
    out.append("- 规则拦截: ");
    out.append(std::to_string(blocked_dns));
    out.append(" 条, 规则覆写: ");
    out.append(std::to_string(rewritten_dns));
    out.append(" 条, 缓存命中: ");
    out.append(std::to_string(cached_dns));
    out.append(" 条\n");
    if (top_domains.empty()) {
        out.append("- 高频请求域名: 采样窗口内没有任何 DNS 记录\n");
    } else {
        out.append("- 高频请求域名:\n");
        for (const auto& [domain, count] : top_domains) {
            out.append("  * ");
            out.append(domain);
            out.append(" (请求 ");
            out.append(std::to_string(count));
            out.append(" 次)\n");
        }
    }
    out.push_back('\n');
    out.append("【近期 HTTP/HTTPS 流量统计】\n");
    if (unavailable_reason.has_value()) {
        out.append("- 本工作模式没有 HTTPS 检查面：");
        out.append(*unavailable_reason);
        out.push_back('\n');
    } else if (http_samples == 0) {
        out.append("- 采样数量: 0 条（未装/未信任 CA 时不产生此类记录）\n");
    } else {
        out.append("- 采样数量: ");
        out.append(std::to_string(http_samples));
        out.append(" 条, 拦截数: ");
        out.append(std::to_string(blocked_http));
        out.append(", 旁路直连数: ");
        out.append(std::to_string(bypassed_http));
        out.push_back('\n');
    }
    return trim_end_whitespace(out);
}

Summary summarize(const std::vector<DnsRow>& dns,
                  const std::vector<std::string>& http_outcomes,
                  const std::optional<std::string>& unavailable) {
    std::vector<std::pair<std::string, uint32_t>> counts;
    uint32_t blocked = 0;
    uint32_t rewritten = 0;
    uint32_t cached = 0;
    for (const auto& row : dns) {
        bool found = false;
        for (auto& [domain, count] : counts) {
            if (domain == row.domain) {
                ++count;
                found = true;
                break;
            }
        }
        if (!found) {
            counts.emplace_back(row.domain, 1);
        }
        const std::string result = unicode::to_upper(row.result);
        if (result == "BLOCKED") {
            ++blocked;
        }
        if (result == "REWRITTEN") {
            ++rewritten;
        }
        if (row.cached) {
            ++cached;
        }
    }
    std::stable_sort(counts.begin(), counts.end(),
                     [](const auto& left, const auto& right) {
                         if (left.second != right.second) {
                             return left.second > right.second;
                         }
                         return unicode::compare_utf16(left.first, right.first) < 0;
                     });
    if (counts.size() > kTopDomains) {
        counts.resize(kTopDomains);
    }
    uint32_t blocked_http = 0;
    uint32_t bypassed_http = 0;
    for (const auto& outcome_text : http_outcomes) {
        const std::string outcome = unicode::to_lower(outcome_text);
        if (outcome == "blocked") {
            ++blocked_http;
        }
        if (outcome == "passthrough" || outcome == "bypassed") {
            ++bypassed_http;
        }
    }
    Summary summary;
    summary.dns_samples = static_cast<uint32_t>(dns.size());
    summary.blocked_dns = blocked;
    summary.rewritten_dns = rewritten;
    summary.cached_dns = cached;
    summary.top_domains = std::move(counts);
    summary.http_samples = static_cast<uint32_t>(http_outcomes.size());
    summary.blocked_http = blocked_http;
    summary.bypassed_http = bypassed_http;
    summary.unavailable_reason = unavailable;
    return summary;
}

}  // namespace diting::agent
