#include "kernels/probe/probe.hpp"

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <vector>

#include "common/unicode.hpp"
#include "kernels/probe/payload.hpp"

namespace diting::probe {
namespace {

constexpr size_t kHeaderLen = 12;
constexpr uint16_t kTypeA = 1;
constexpr uint16_t kTypeCname = 5;
constexpr uint16_t kTypeAaaa = 28;
constexpr uint16_t kClassIn = 1;

struct Record {
    uint16_t rrtype = 0;
    uint16_t klass = 0;
    uint32_t ttl = 0;
    std::vector<uint8_t> rdata;
};

std::optional<size_t> walk_name_labels(const uint8_t* wire, size_t len, size_t start,
                                       size_t limit) {
    limit = std::min(limit, len);
    size_t offset = start;
    int32_t budget = 255;
    size_t pointers = 0;
    std::optional<size_t> consumed;

    while (true) {
        if (offset >= limit) {
            return std::nullopt;
        }
        const size_t byte = wire[offset];
        offset += 1;
        const size_t kind = byte & 0xC0;
        if (kind == 0x00) {
            if (byte == 0) {
                if (!consumed.has_value()) {
                    consumed = offset;
                }
                return consumed;
            }
            if (byte > limit - offset) {
                return std::nullopt;
            }
            budget -= static_cast<int32_t>(byte + 1);
            if (budget <= 0) {
                return std::nullopt;
            }
            offset += byte;
        } else if (kind == 0xC0) {
            if (offset >= limit) {
                return std::nullopt;
            }
            const size_t low = wire[offset];
            offset += 1;
            if (!consumed.has_value()) {
                consumed = offset;
            }
            pointers += 1;
            if (pointers > 126) {
                return std::nullopt;
            }
            offset = ((byte & 0x3F) << 8) | low;
        } else {
            return std::nullopt;
        }
    }
}

uint16_t read_u16(const std::vector<uint8_t>& wire, size_t offset) {
    return static_cast<uint16_t>((static_cast<uint16_t>(wire[offset]) << 8) |
                                 wire[offset + 1]);
}

uint32_t read_u32(const std::vector<uint8_t>& wire, size_t offset) {
    return (static_cast<uint32_t>(wire[offset]) << 24) |
           (static_cast<uint32_t>(wire[offset + 1]) << 16) |
           (static_cast<uint32_t>(wire[offset + 2]) << 8) |
           static_cast<uint32_t>(wire[offset + 3]);
}

std::optional<std::vector<Record>> parse_answer_records(const std::vector<uint8_t>& wire) {
    const size_t len = wire.size();
    if (len < kHeaderLen) {
        return std::nullopt;
    }
    const size_t question_count = read_u16(wire, 4);
    const size_t answer_count = read_u16(wire, 6);

    size_t offset = kHeaderLen;
    for (size_t index = 0; index < question_count; ++index) {
        const auto next = walk_name_labels(wire.data(), len, offset, len);
        if (!next.has_value()) {
            return std::nullopt;
        }
        if (*next > len || len - *next < 4) {
            return std::nullopt;
        }
        offset = *next + 4;
    }

    std::vector<Record> records;
    for (size_t index = 0; index < answer_count; ++index) {
        if (offset == len) {
            break;
        }
        const auto next = walk_name_labels(wire.data(), len, offset, len);
        if (!next.has_value()) {
            return std::nullopt;
        }
        if (*next > len || len - *next < 10) {
            return std::nullopt;
        }
        const size_t header = *next;
        Record record;
        record.rrtype = read_u16(wire, header);
        record.klass = read_u16(wire, header + 2);
        record.ttl = read_u32(wire, header + 4);
        const size_t rd_length = read_u16(wire, header + 8);
        const size_t rdata = header + 10;
        if (rd_length > len - rdata) {
            return std::nullopt;
        }
        const size_t end = rdata + rd_length;
        record.rdata.assign(wire.begin() + static_cast<std::ptrdiff_t>(rdata),
                            wire.begin() + static_cast<std::ptrdiff_t>(end));
        records.push_back(std::move(record));
        offset = end;
    }
    return records;
}

std::string hex_groups(const uint16_t* groups, size_t count) {
    std::string out;
    for (size_t index = 0; index < count; ++index) {
        if (index > 0) {
            out.push_back(':');
        }
        const uint16_t value = groups[index];
        if (value == 0) {
            out.push_back('0');
            continue;
        }
        char buffer[4];
        size_t used = 0;
        uint16_t remaining = value;
        while (remaining > 0) {
            const uint16_t digit = remaining & 0x0F;
            buffer[used++] = static_cast<char>(digit < 10 ? '0' + digit : 'a' + digit - 10);
            remaining = static_cast<uint16_t>(remaining >> 4);
        }
        while (used > 0) {
            out.push_back(buffer[--used]);
        }
    }
    return out;
}

}  // namespace

std::optional<std::vector<uint8_t>> build_query(uint16_t id, QueryType qtype,
                                                std::string_view domain) {
    size_t first = 0;
    while (first < domain.size() && domain[first] == '.') {
        ++first;
    }
    size_t last = domain.size();
    while (last > first && domain[last - 1] == '.') {
        --last;
    }
    const std::string_view trimmed = domain.substr(first, last - first);

    Writer writer;
    writer.u16(id);
    writer.u16(0x0100);
    writer.u16(1);
    const uint8_t zeros[6] = {};
    writer.bytes(zeros, sizeof(zeros));

    size_t start = 0;
    while (true) {
        const size_t dot = trimmed.find('.', start);
        const std::string_view label =
            dot == std::string_view::npos ? trimmed.substr(start)
                                          : trimmed.substr(start, dot - start);
        std::string bytes;
        size_t pos = 0;
        while (pos < label.size()) {
            char32_t cp = 0;
            diting::unicode::decode_next(label, pos, cp);
            if (cp < 0x80) {
                bytes.push_back(static_cast<char>(cp));
            } else {
                bytes.push_back('?');
            }
        }
        if (bytes.empty() || bytes.size() > 63) {
            return std::nullopt;
        }
        writer.u8(static_cast<uint8_t>(bytes.size()));
        writer.bytes(reinterpret_cast<const uint8_t*>(bytes.data()), bytes.size());
        if (dot == std::string_view::npos) {
            break;
        }
        start = dot + 1;
    }
    writer.u8(0);
    writer.u16(qtype == QueryType::A ? kTypeA : kTypeAaaa);
    writer.u16(kClassIn);
    return writer.take();
}

bool response_succeeded(const std::vector<uint8_t>& wire) {
    if (wire.size() < kHeaderLen) {
        return false;
    }
    const bool qr = (wire[2] & 0x80) != 0;
    const uint8_t rcode = wire[3] & 0x0F;
    return qr && rcode == 0;
}

std::string format_ipv4(const uint8_t* bytes) {
    std::string out;
    for (size_t index = 0; index < 4; ++index) {
        if (index > 0) {
            out.push_back('.');
        }
        out += std::to_string(bytes[index]);
    }
    return out;
}

std::string format_ipv6(const uint8_t* bytes) {
    uint16_t groups[8] = {};
    for (size_t index = 0; index < 8; ++index) {
        groups[index] = static_cast<uint16_t>(
            (static_cast<uint16_t>(bytes[index * 2]) << 8) | bytes[index * 2 + 1]);
    }

    size_t best_start = 0;
    size_t best_length = 0;
    size_t index = 0;
    while (index < 8) {
        if (groups[index] != 0) {
            index += 1;
            continue;
        }
        size_t end = index;
        while (end < 8 && groups[end] == 0) {
            end += 1;
        }
        if (end - index > best_length) {
            best_start = index;
            best_length = end - index;
        }
        index = end;
    }

    if (best_length < 2) {
        return hex_groups(groups, 8);
    }
    const std::string head = hex_groups(groups, best_start);
    const std::string tail = hex_groups(groups + best_start + best_length,
                                        8 - (best_start + best_length));
    return head + "::" + tail;
}

std::string doh_endpoint(std::string_view url, std::string_view host) {
    if (!diting::unicode::trim(url).empty()) {
        return std::string(url);
    }
    if (host.starts_with("http")) {
        return std::string(host);
    }
    std::string out = "https://";
    out.append(host);
    out += "/dns-query";
    return out;
}

Reply parse_server_reply(const std::vector<uint8_t>& wire, bool ipv4) {
    if (wire.size() < kHeaderLen || (wire[2] & 0x80) == 0) {
        Reply reply;
        reply.kind = ReplyKind::Invalid;
        return reply;
    }
    if ((wire[2] & 0x02) != 0) {
        Reply reply;
        reply.kind = ReplyKind::Truncated;
        return reply;
    }
    const uint8_t rcode = wire[3] & 0x0F;
    if (rcode != 0) {
        Reply reply;
        reply.kind = ReplyKind::Rcode;
        reply.rcode = rcode;
        return reply;
    }

    const size_t declared = read_u16(wire, 6);
    const auto records = parse_answer_records(wire);
    if (!records.has_value()) {
        Reply reply;
        reply.kind = ReplyKind::Incomplete;
        return reply;
    }
    if (records->size() < declared) {
        Reply reply;
        reply.kind = ReplyKind::Incomplete;
        return reply;
    }

    Reply reply;
    reply.kind = ReplyKind::Ok;
    for (const Record& record : *records) {
        if (record.klass != kClassIn) {
            continue;
        }
        if (record.rrtype == kTypeA && ipv4 && record.rdata.size() == 4) {
            reply.answers.push_back(
                Answer{true, record.ttl, format_ipv4(record.rdata.data())});
        } else if (record.rrtype == kTypeAaaa && !ipv4 && record.rdata.size() == 16) {
            reply.answers.push_back(
                Answer{false, record.ttl, format_ipv6(record.rdata.data())});
        } else if (record.rrtype == kTypeCname) {
        } else {
        }
    }
    return reply;
}

}  // namespace diting::probe
