#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "kernels/agent/wire.hpp"

namespace diting::agent {

enum class PasteKind : uint8_t {
    Empty = 0,
    Json = 1,
    Both = 2,
    BaseUrl = 3,
    Key = 4,
};

struct PasteResult {
    PasteKind kind = PasteKind::Empty;
    std::optional<std::string> base_url;
    std::optional<std::string> api_key;
    std::optional<std::string> model;
};

std::string sanitize(std::string_view input);
PasteResult parse_paste(std::string_view raw);

std::string seal(std::string_view plain);
std::string open(std::string_view sealed);

struct DnsRow {
    std::string domain;
    std::string result;
    bool cached = false;
};

struct Summary {
    uint32_t dns_samples = 0;
    uint32_t blocked_dns = 0;
    uint32_t rewritten_dns = 0;
    uint32_t cached_dns = 0;
    std::vector<std::pair<std::string, uint32_t>> top_domains;
    uint32_t http_samples = 0;
    uint32_t blocked_http = 0;
    uint32_t bypassed_http = 0;
    std::optional<std::string> unavailable_reason;

    bool is_empty() const;
    std::string render() const;
};

Summary summarize(const std::vector<DnsRow>& dns,
                  const std::vector<std::string>& http_outcomes,
                  const std::optional<std::string>& unavailable);

void write_summary(wire::Writer& writer, const Summary& summary);
std::optional<Summary> read_summary(wire::Reader& reader);

struct AnalysisRequest {
    std::string system_prompt;
    std::string user_prompt;
};

extern const char* const kDefaultDomainSystemPrompt;
extern const char* const kDefaultTrafficSystemPrompt;

AnalysisRequest domain_request(std::string_view domain, std::string_view system_prompt,
                               const std::optional<std::string>& context);
AnalysisRequest traffic_request(const Summary& summary, std::string_view system_prompt);

enum class EndpointError : uint8_t {
    Empty = 0,
};

enum class ParseError : uint8_t {
    InvalidJson = 1,
    NotJsonObject = 2,
    EmptyContent = 3,
    NoModelListJson = 4,
    NoModelListData = 5,
    NoModels = 6,
};

struct ChatReply {
    std::string content;
    std::string model;
    uint32_t prompt_tokens = 0;
    uint32_t completion_tokens = 0;
    uint32_t total_tokens = 0;
};

enum class StatusKind : uint8_t {
    BadKey = 0,
    NoAccess = 1,
    ModelNotFound = 2,
    RateLimited = 3,
    Unavailable = 4,
    RequestFailed = 5,
};

constexpr size_t kServerDetailLimit = 200;

std::optional<std::string> chat_endpoint(std::string_view raw_base_url);
std::optional<std::string> models_endpoint(std::string_view raw_base_url);
std::string chat_body(std::string_view model,
                      const std::vector<std::pair<std::string, std::string>>& messages,
                      double temperature);
struct ParseChatResult {
    bool ok = false;
    ParseError error = ParseError::InvalidJson;
    ChatReply reply;
};

ParseChatResult parse_chat(std::string_view body, std::string_view fallback_model);
struct ParseModelsResult {
    bool ok = false;
    ParseError error = ParseError::InvalidJson;
    std::vector<std::string> models;
};

ParseModelsResult parse_models(std::string_view body);
struct StatusResult {
    StatusKind kind = StatusKind::RequestFailed;
    std::optional<std::string> detail;
};

StatusResult describe_status(uint16_t status, std::string_view body);

}  // namespace diting::agent
