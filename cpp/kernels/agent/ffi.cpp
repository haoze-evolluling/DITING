#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/export.hpp"
#include "common/ffi_abi.hpp"
#include "common/unicode.hpp"
#include "kernels/agent/agent.hpp"
#include "kernels/agent/wire.hpp"

namespace diting::agent {

constexpr uint32_t kAbiVersion = 1;
constexpr uint32_t kMagic = 0x31474144u;

void header(wire::Writer& writer) {
    writer.u32(kMagic);
    writer.u32(kAbiVersion);
}

std::string_view input_view(const uint8_t* input, size_t len) {
    if (input == nullptr || len == 0) {
        return std::string_view();
    }
    return std::string_view(reinterpret_cast<const char*>(input), len);
}

template <typename Handler>
uint8_t* run_entry(const uint8_t* input, size_t len, size_t* out_len,
                   Handler&& handler) noexcept {
    try {
        std::optional<std::string> payload = handler(input_view(input, len));
        return ffi::respond(std::move(payload), out_len);
    } catch (...) {
        if (out_len != nullptr) {
            *out_len = 0;
        }
        return nullptr;
    }
}

void write_endpoint(wire::Writer& writer, const std::optional<std::string>& endpoint) {
    if (endpoint.has_value()) {
        writer.u8(1);
        writer.string(*endpoint);
    } else {
        writer.u8(static_cast<uint8_t>(EndpointError::Empty));
    }
}

std::optional<std::string> handle_paste(std::string_view bytes) {
    if (!unicode::is_valid_utf8(bytes)) {
        return std::nullopt;
    }
    const PasteResult parsed = parse_paste(bytes);
    wire::Writer writer;
    header(writer);
    writer.u8(static_cast<uint8_t>(parsed.kind));
    writer.opt_string(parsed.base_url);
    writer.opt_string(parsed.api_key);
    writer.opt_string(parsed.model);
    return writer.finish();
}

std::optional<std::string> handle_secret(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto op = reader.u8();
    if (!op.has_value()) {
        return std::nullopt;
    }
    const auto text = reader.string();
    if (!text.has_value()) {
        return std::nullopt;
    }
    const std::string value = *op == 0 ? seal(*text) : open(*text);
    wire::Writer writer;
    header(writer);
    writer.string(value);
    return writer.finish();
}

std::optional<std::string> handle_prompt(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto op = reader.u8();
    if (!op.has_value()) {
        return std::nullopt;
    }
    AnalysisRequest request;
    if (*op == 0) {
        const auto domain = reader.string();
        if (!domain.has_value()) {
            return std::nullopt;
        }
        const auto system_prompt = reader.string();
        if (!system_prompt.has_value()) {
            return std::nullopt;
        }
        const auto context = reader.opt_string();
        if (!context.has_value()) {
            return std::nullopt;
        }
        request = domain_request(*domain, *system_prompt, *context);
    } else {
        const auto system_prompt = reader.string();
        if (!system_prompt.has_value()) {
            return std::nullopt;
        }
        const auto summary = read_summary(reader);
        if (!summary.has_value()) {
            return std::nullopt;
        }
        request = traffic_request(*summary, *system_prompt);
    }
    wire::Writer writer;
    header(writer);
    writer.string(request.system_prompt);
    writer.string(request.user_prompt);
    return writer.finish();
}

std::optional<std::string> handle_summary(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto op = reader.u8();
    if (!op.has_value()) {
        return std::nullopt;
    }
    wire::Writer writer;
    header(writer);
    if (*op == 0) {
        const auto unavailable = reader.opt_string();
        if (!unavailable.has_value()) {
            return std::nullopt;
        }
        const auto dns_count = reader.u32();
        if (!dns_count.has_value()) {
            return std::nullopt;
        }
        std::vector<DnsRow> dns;
        dns.reserve(std::min<uint32_t>(*dns_count, 4096));
        for (uint32_t index = 0; index < *dns_count; ++index) {
            const auto domain = reader.string();
            if (!domain.has_value()) {
                return std::nullopt;
            }
            const auto result = reader.string();
            if (!result.has_value()) {
                return std::nullopt;
            }
            const auto cached = reader.u8();
            if (!cached.has_value()) {
                return std::nullopt;
            }
            dns.push_back(DnsRow{*domain, *result, *cached != 0});
        }
        const auto http_count = reader.u32();
        if (!http_count.has_value()) {
            return std::nullopt;
        }
        std::vector<std::string> http;
        http.reserve(std::min<uint32_t>(*http_count, 4096));
        for (uint32_t index = 0; index < *http_count; ++index) {
            const auto outcome = reader.string();
            if (!outcome.has_value()) {
                return std::nullopt;
            }
            http.push_back(*outcome);
        }
        const Summary summary = summarize(dns, http, *unavailable);
        write_summary(writer, summary);
    } else {
        const auto summary = read_summary(reader);
        if (!summary.has_value()) {
            return std::nullopt;
        }
        writer.string(summary->render());
    }
    return writer.finish();
}

std::optional<std::string> handle_api(std::string_view bytes) {
    wire::Reader reader(bytes);
    const auto op = reader.u8();
    if (!op.has_value()) {
        return std::nullopt;
    }
    wire::Writer writer;
    header(writer);
    switch (*op) {
        case 0:
        case 1: {
            const auto base_url = reader.string();
            if (!base_url.has_value()) {
                return std::nullopt;
            }
            const auto endpoint =
                *op == 0 ? chat_endpoint(*base_url) : models_endpoint(*base_url);
            write_endpoint(writer, endpoint);
            break;
        }
        case 2: {
            const auto model = reader.string();
            if (!model.has_value()) {
                return std::nullopt;
            }
            const auto temperature = reader.f64();
            if (!temperature.has_value()) {
                return std::nullopt;
            }
            const auto count = reader.u32();
            if (!count.has_value()) {
                return std::nullopt;
            }
            std::vector<std::pair<std::string, std::string>> messages;
            messages.reserve(std::min<uint32_t>(*count, 64));
            for (uint32_t index = 0; index < *count; ++index) {
                const auto role = reader.string();
                if (!role.has_value()) {
                    return std::nullopt;
                }
                const auto content = reader.string();
                if (!content.has_value()) {
                    return std::nullopt;
                }
                messages.emplace_back(*role, *content);
            }
            writer.string(chat_body(*model, messages, *temperature));
            break;
        }
        case 3: {
            const auto body = reader.string();
            if (!body.has_value()) {
                return std::nullopt;
            }
            const auto fallback_model = reader.string();
            if (!fallback_model.has_value()) {
                return std::nullopt;
            }
            const ParseChatResult result = parse_chat(*body, *fallback_model);
            if (result.ok) {
                writer.u8(0);
                writer.string(result.reply.content);
                writer.string(result.reply.model);
                writer.u32(result.reply.prompt_tokens);
                writer.u32(result.reply.completion_tokens);
                writer.u32(result.reply.total_tokens);
            } else {
                writer.u8(static_cast<uint8_t>(result.error));
            }
            break;
        }
        case 4: {
            const auto body = reader.string();
            if (!body.has_value()) {
                return std::nullopt;
            }
            const ParseModelsResult result = parse_models(*body);
            if (result.ok) {
                writer.u8(0);
                writer.u32(static_cast<uint32_t>(result.models.size()));
                for (const auto& model : result.models) {
                    writer.string(model);
                }
            } else {
                writer.u8(static_cast<uint8_t>(result.error));
            }
            break;
        }
        case 5: {
            const auto status = reader.u32();
            if (!status.has_value()) {
                return std::nullopt;
            }
            const auto body = reader.string();
            if (!body.has_value()) {
                return std::nullopt;
            }
            const uint16_t clamped = static_cast<uint16_t>(std::min<uint32_t>(*status, 65535u));
            const StatusResult result = describe_status(clamped, *body);
            writer.u8(static_cast<uint8_t>(result.kind));
            writer.opt_string(result.detail);
            break;
        }
        default:
            return std::nullopt;
    }
    return writer.finish();
}

}  // namespace diting::agent

extern "C" {

DITING_EXPORT uint32_t diting_agent_core_abi_version() {
    return diting::agent::kAbiVersion;
}

DITING_EXPORT uint8_t* diting_agent_core_alloc(size_t size) {
    return diting::ffi::alloc_bytes(size);
}

DITING_EXPORT void diting_agent_core_free(uint8_t* pointer, size_t len) {
    diting::ffi::free_bytes(pointer, len);
}

DITING_EXPORT uint8_t* diting_agent_core_paste(const uint8_t* input, size_t len,
                                               size_t* out_len) noexcept {
    return diting::agent::run_entry(input, len, out_len, diting::agent::handle_paste);
}

DITING_EXPORT uint8_t* diting_agent_core_secret(const uint8_t* input, size_t len,
                                                size_t* out_len) noexcept {
    return diting::agent::run_entry(input, len, out_len, diting::agent::handle_secret);
}

DITING_EXPORT uint8_t* diting_agent_core_prompt(const uint8_t* input, size_t len,
                                                size_t* out_len) noexcept {
    return diting::agent::run_entry(input, len, out_len, diting::agent::handle_prompt);
}

DITING_EXPORT uint8_t* diting_agent_core_summary(const uint8_t* input, size_t len,
                                                 size_t* out_len) noexcept {
    return diting::agent::run_entry(input, len, out_len, diting::agent::handle_summary);
}

DITING_EXPORT uint8_t* diting_agent_core_api(const uint8_t* input, size_t len,
                                             size_t* out_len) noexcept {
    return diting::agent::run_entry(input, len, out_len, diting::agent::handle_api);
}

}  // extern "C"
