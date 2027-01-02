#include "kernels/probe/probe.hpp"

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/unicode.hpp"
#include "kernels/probe/patterns.hpp"

namespace diting::probe {
namespace {

struct TraceReplyMatch {
    std::string_view address;
    std::string_view elapsed;
    size_t end = 0;
};

std::optional<TraceReplyMatch> find_trace_reply(std::string_view text, size_t search_start) {
    size_t search = search_start;
    while (search < text.size()) {
        const size_t candidate = text.find("from", search);
        if (candidate == std::string_view::npos) {
            return std::nullopt;
        }
        const auto prefix = match_reply_prefix_at(text, candidate);
        if (prefix.has_value()) {
            const auto time =
                find_time_after(text, prefix->after_sequence, prefix->line_limit);
            if (time.has_value()) {
                return TraceReplyMatch{prefix->address, time->value, time->end};
            }
        }
        search = candidate + 1;
    }
    return std::nullopt;
}

struct FromTailMatch {
    std::string_view tail;
    size_t end = 0;
};

std::optional<FromTailMatch> match_from_tail(std::string_view text, size_t start) {
    size_t pos = start;
    while (pos < text.size() && is_space_byte(text[pos])) {
        ++pos;
    }
    if (pos < text.size() && text[pos] == ':') {
        ++pos;
    }
    while (pos < text.size() && is_space_byte(text[pos])) {
        ++pos;
    }
    if (text.size() - pos < 9 || text.compare(pos, 9, "icmp_seq=") != 0) {
        return std::nullopt;
    }
    pos += 9;
    const size_t digits_start = pos;
    while (pos < text.size() && text[pos] >= '0' && text[pos] <= '9') {
        ++pos;
    }
    if (pos == digits_start) {
        return std::nullopt;
    }
    const size_t spaces_start = pos;
    while (pos < text.size() && is_space_byte(text[pos])) {
        ++pos;
    }
    if (pos == spaces_start) {
        return std::nullopt;
    }
    const size_t tail_start = pos;
    size_t tail_end = pos;
    while (tail_end < text.size()) {
        const size_t next = tail_end;
        char32_t cp = 0;
        diting::unicode::decode_next(text, tail_end, cp);
        if (!is_any_cp(cp)) {
            tail_end = next;
            break;
        }
    }
    return FromTailMatch{text.substr(tail_start, tail_end - tail_start), tail_end};
}

struct TraceFromMatch {
    std::string_view address;
    std::string_view tail;
};

std::optional<TraceFromMatch> find_trace_from(std::string_view text, size_t search_start) {
    size_t search = search_start;
    while (search < text.size()) {
        const size_t candidate = text.find("From", search);
        if (candidate == std::string_view::npos) {
            return std::nullopt;
        }
        const size_t after_literal = candidate + 4;
        size_t max_k = 0;
        while (after_literal + max_k < text.size() &&
               is_space_byte(text[after_literal + max_k])) {
            ++max_k;
        }
        if (max_k >= 1) {
            for (size_t k = max_k; k >= 1; --k) {
                const size_t pos1 = after_literal + k;
                if (pos1 >= text.size()) {
                    continue;
                }
                size_t first_end = pos1;
                char32_t first_cp = 0;
                diting::unicode::decode_next(text, first_end, first_cp);
                if (!is_any_cp(first_cp)) {
                    continue;
                }
                size_t any_end = first_end;
                while (any_end < text.size()) {
                    size_t next = any_end;
                    char32_t cp = 0;
                    diting::unicode::decode_next(text, next, cp);
                    if (!is_any_cp(cp)) {
                        break;
                    }
                    any_end = next;
                }
                size_t end = first_end;
                while (true) {
                    const auto tail = match_from_tail(text, end);
                    if (tail.has_value()) {
                        return TraceFromMatch{text.substr(pos1, end - pos1), tail->tail};
                    }
                    if (end == any_end) {
                        break;
                    }
                    size_t next = end;
                    char32_t cp = 0;
                    diting::unicode::decode_next(text, next, cp);
                    end = next;
                }
            }
        }
        search = candidate + 1;
    }
    return std::nullopt;
}

bool contains_unreach_lower(std::string_view text) {
    const std::string lowered = diting::unicode::to_lower(text);
    return lowered.find("unreach") != std::string::npos;
}

}  // namespace

Hop parse_hop(std::string_view text, std::string_view resolved) {
    if (text.find("Usage:") != std::string_view::npos ||
        text.find("invalid option") != std::string_view::npos) {
        Hop hop;
        hop.kind = HopKind::Unsupported;
        return hop;
    }

    const auto reply = find_trace_reply(text, 0);
    if (reply.has_value()) {
        Hop hop;
        hop.kind = HopKind::Reached;
        hop.address = std::string(reply->address.empty() ? resolved : reply->address);
        hop.elapsed_ms = parse_f64_text(reply->elapsed);
        return hop;
    }

    const auto from = find_trace_from(text, 0);
    if (from.has_value()) {
        Hop hop;
        hop.kind = HopKind::Answered;
        hop.address = std::string(from->address);
        hop.unreachable = contains_unreach_lower(from->tail);
        return hop;
    }

    if (contains_unreach_lower(text)) {
        Hop hop;
        hop.kind = HopKind::NetUnreachable;
        return hop;
    }
    Hop hop;
    hop.kind = HopKind::NoMatch;
    return hop;
}

bool is_response_line(std::string_view line) {
    return line.find("time=") != std::string_view::npos || line.starts_with("From ");
}

}  // namespace diting::probe
