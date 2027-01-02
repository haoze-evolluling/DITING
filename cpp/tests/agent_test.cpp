#include <doctest/doctest.h>

#include <cmath>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

#include "common/json.hpp"
#include "common/unicode.hpp"
#include "kernels/agent/agent.hpp"
#include "kernels/agent/wire.hpp"

using diting::json::Value;
using namespace diting::agent;
using diting::agent::wire::Reader;
using diting::agent::wire::Writer;

extern "C" uint32_t diting_agent_core_abi_version();
extern "C" uint8_t* diting_agent_core_alloc(size_t);
extern "C" void diting_agent_core_free(uint8_t*, size_t);
extern "C" uint8_t* diting_agent_core_paste(const uint8_t*, size_t, size_t*);
extern "C" uint8_t* diting_agent_core_secret(const uint8_t*, size_t, size_t*);
extern "C" uint8_t* diting_agent_core_prompt(const uint8_t*, size_t, size_t*);
extern "C" uint8_t* diting_agent_core_summary(const uint8_t*, size_t, size_t*);
extern "C" uint8_t* diting_agent_core_api(const uint8_t*, size_t, size_t*);

namespace {

using Entry = uint8_t* (*)(const uint8_t*, size_t, size_t*);

std::optional<std::vector<uint8_t>> call_entry(Entry entry, const std::vector<uint8_t>& payload) {
    size_t out_len = 0;
    uint8_t* input = nullptr;
    if (!payload.empty()) {
        input = diting_agent_core_alloc(payload.size());
        REQUIRE(input != nullptr);
        std::memcpy(input, payload.data(), payload.size());
    }
    uint8_t* out = entry(input, payload.size(), &out_len);
    if (input != nullptr) {
        diting_agent_core_free(input, payload.size());
    }
    if (out == nullptr || out_len == 0) {
        return std::nullopt;
    }
    std::vector<uint8_t> bytes(out, out + out_len);
    diting_agent_core_free(out, out_len);
    return bytes;
}

std::optional<std::vector<uint8_t>> call_text(Entry entry, std::string_view text) {
    return call_entry(entry, std::vector<uint8_t>(text.begin(), text.end()));
}

std::vector<uint8_t> bytes_of(Writer& writer) {
    const std::string text = writer.finish();
    return std::vector<uint8_t>(text.begin(), text.end());
}

std::string bytes_to_string(const std::vector<uint8_t>& bytes) {
    return std::string(bytes.begin(), bytes.end());
}

Reader body_of(const std::optional<std::vector<uint8_t>>& bytes) {
    REQUIRE(bytes.has_value());
    Reader reader(bytes_to_string(*bytes));
    CHECK(reader.u32() == std::optional<uint32_t>(0x31474144u));
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    return reader;
}

Value parse_or_fail(std::string_view text) {
    auto parsed = diting::json::parse(text);
    REQUIRE(parsed.has_value());
    return *parsed;
}

}  // namespace

TEST_CASE("agent api endpoints follow the vendor habits") {
    CHECK(chat_endpoint("https://api.deepseek.com") ==
          std::optional<std::string>("https://api.deepseek.com/v1/chat/completions"));
    CHECK(chat_endpoint("https://api.openai.com/v1") ==
          std::optional<std::string>("https://api.openai.com/v1/chat/completions"));
    CHECK(chat_endpoint("https://open.bigmodel.cn/api/paas/v4") ==
          std::optional<std::string>("https://open.bigmodel.cn/api/paas/v4/chat/completions"));
    CHECK(chat_endpoint("https://x.test/v1/chat/completions") ==
          std::optional<std::string>("https://x.test/v1/chat/completions"));
    CHECK(chat_endpoint("  https://x.test/api/  ") ==
          std::optional<std::string>("https://x.test/api/v1/chat/completions"));
    CHECK(!chat_endpoint("  ").has_value());

    CHECK(models_endpoint("https://api.deepseek.com") ==
          std::optional<std::string>("https://api.deepseek.com/v1/models"));
    CHECK(models_endpoint("https://api.openai.com/v1/chat/completions") ==
          std::optional<std::string>("https://api.openai.com/v1/models"));
    CHECK(models_endpoint("https://x.test/api") ==
          std::optional<std::string>("https://x.test/api/v1/models"));
    CHECK(models_endpoint("https://x.test") ==
          std::optional<std::string>("https://x.test/models"));
    CHECK(!models_endpoint("").has_value());
}

TEST_CASE("agent api request body matches the wire shape") {
    const std::vector<std::pair<std::string, std::string>> messages = {
        {"system", "be brief"},
        {"user", "hi"},
    };
    const std::string body = chat_body("test-model", messages, 0.2);
    CHECK(body ==
          R"({"model":"test-model","messages":[{"role":"system","content":"be brief"},{"role":"user","content":"hi"}],"temperature":0.2})");
    CHECK(chat_body("   ", {}, 0.7).find(R"("model":"deepseek-flash")") != std::string::npos);
    CHECK(chat_body("m", {}, std::numeric_limits<double>::quiet_NaN()).find(
              R"("temperature":null)") != std::string::npos);
    CHECK(chat_body("m", {}, 1e20).find(R"("temperature":1e+20)") != std::string::npos);
}

TEST_CASE("agent api chat reply reads content model and usage") {
    const ParseChatResult reply = parse_chat(
        R"({"model":"test-model-v2","choices":[{"message":{"content":"  分析结论 "}}],"usage":{"prompt_tokens":10,"completion_tokens":5,"total_tokens":15}})",
        "fallback");
    REQUIRE(reply.ok);
    CHECK(reply.reply.content == "分析结论");
    CHECK(reply.reply.model == "test-model-v2");
    CHECK(reply.reply.prompt_tokens == 10);
    CHECK(reply.reply.completion_tokens == 5);
    CHECK(reply.reply.total_tokens == 15);

    const ParseChatResult text = parse_chat(R"({"choices":[{"text":" hi "}]})", "fallback");
    REQUIRE(text.ok);
    CHECK(text.reply.content == "hi");
    CHECK(text.reply.model == "fallback");
    CHECK(text.reply.total_tokens == 0);
}

TEST_CASE("agent api chat reply rejects bad shapes") {
    CHECK(parse_chat("not json", "m").error == ParseError::InvalidJson);
    CHECK(parse_chat("[]", "m").error == ParseError::NotJsonObject);
    CHECK(parse_chat(R"({"choices":[{"message":{"content":"   "}}]})", "m").error ==
          ParseError::EmptyContent);
    CHECK(parse_chat("{}", "m").error == ParseError::EmptyContent);
}

TEST_CASE("agent api model list accepts three shapes and sorts") {
    const auto data = parse_models(R"({"data":[{"id":"b-model"},{"id":"a-model"},{"id":"a-model"}]})");
    REQUIRE(data.ok);
    CHECK(data.models == std::vector<std::string>({"a-model", "b-model"}));

    const auto models = parse_models(R"({"models":["z","a"]})");
    REQUIRE(models.ok);
    CHECK(models.models == std::vector<std::string>({"a", "z"}));

    const auto result = parse_models(R"({"result":[{"model_id":"m2"},{"name":"m1"}]})");
    REQUIRE(result.ok);
    CHECK(result.models == std::vector<std::string>({"m1", "m2"}));

    const auto utf16 = parse_models(R"({"data":["\uFFFF","\ud83d\ude00","a"]})");
    REQUIRE(utf16.ok);
    CHECK(utf16.models == std::vector<std::string>({"a", "\xF0\x9F\x98\x80", "\xEF\xBF\xBF"}));
}

TEST_CASE("agent api model list rejects bad shapes") {
    CHECK(parse_models("nope").error == ParseError::InvalidJson);
    CHECK(parse_models("[]").error == ParseError::NoModelListJson);
    CHECK(parse_models("{}").error == ParseError::NoModelListData);
    CHECK(parse_models(R"({"data":[]})").error == ParseError::NoModels);
    CHECK(parse_models(R"({"data":[{"id":"  "},{}]})").error == ParseError::NoModels);
}

TEST_CASE("agent api status kinds and server detail") {
    const StatusResult unauthorized = describe_status(401, R"({"error":{"message":" Invalid token "}})");
    CHECK(unauthorized.kind == StatusKind::BadKey);
    CHECK(unauthorized.detail == std::optional<std::string>("Invalid token"));

    const StatusResult limited = describe_status(429, R"({"message":"rate limited"})");
    CHECK(limited.kind == StatusKind::RateLimited);
    CHECK(limited.detail == std::optional<std::string>("rate limited"));

    const StatusResult unavailable = describe_status(503, "");
    CHECK(unavailable.kind == StatusKind::Unavailable);
    CHECK(!unavailable.detail.has_value());

    CHECK(describe_status(404, "<html>").kind == StatusKind::ModelNotFound);
    CHECK(describe_status(403, "{}").kind == StatusKind::NoAccess);
    CHECK(describe_status(418, "{}").kind == StatusKind::RequestFailed);
}

TEST_CASE("agent api server detail is truncated at two hundred units") {
    const std::string long_text(240, 'x');
    const StatusResult result = describe_status(500, R"({"message":")" + long_text + R"("})");
    REQUIRE(result.detail.has_value());
    CHECK(diting::unicode::compare_utf16(*result.detail, *result.detail) == 0);
    std::vector<char16_t> units;
    size_t pos = 0;
    while (pos < result.detail->size()) {
        char32_t cp = 0;
        diting::unicode::decode_next(*result.detail, pos, cp);
        if (cp <= 0xFFFF) {
            units.push_back(static_cast<char16_t>(cp));
        } else {
            const char32_t adjusted = cp - 0x10000;
            units.push_back(static_cast<char16_t>(0xD800 + (adjusted >> 10)));
            units.push_back(static_cast<char16_t>(0xDC00 + (adjusted & 0x3FF)));
        }
    }
    CHECK(units.size() == kServerDetailLimit + 1);
    CHECK(result.detail->ends_with("…"));
}

TEST_CASE("agent paste json gives url key and model") {
    const PasteResult parsed = parse_paste(
        R"({"apiKey":"sk-abcdefghijklmnop","baseUrl":"https://api.test/v1","model":"m1"})");
    CHECK(parsed.kind == PasteKind::Json);
    CHECK(parsed.api_key == std::optional<std::string>("sk-abcdefghijklmnop"));
    CHECK(parsed.base_url == std::optional<std::string>("https://api.test/v1"));
    CHECK(parsed.model == std::optional<std::string>("m1"));
}

TEST_CASE("agent paste json alt keys and empty json") {
    const PasteResult parsed = parse_paste(R"({"api_key":"sk-1","url":"https://x.test"})");
    CHECK(parsed.kind == PasteKind::Json);
    CHECK(parsed.api_key == std::optional<std::string>("sk-1"));
    CHECK(parsed.base_url == std::optional<std::string>("https://x.test"));
    CHECK(!parsed.model.has_value());
    CHECK(parse_paste("{}").kind == PasteKind::Key);
    CHECK(parse_paste(R"({"a":1})").kind == PasteKind::Key);
}

TEST_CASE("agent paste url and key pair is split") {
    const PasteResult parsed = parse_paste("https://api.test/v1, sk-abcdefghijklmnop");
    CHECK(parsed.kind == PasteKind::Both);
    CHECK(parsed.base_url == std::optional<std::string>("https://api.test/v1"));
    CHECK(parsed.api_key == std::optional<std::string>("sk-abcdefghijklmnop"));
}

TEST_CASE("agent paste bearer prefix is dropped") {
    const PasteResult parsed = parse_paste("https://api.test/v1\nBearer sk-abcdefghijklmnop");
    CHECK(parsed.kind == PasteKind::Both);
    CHECK(parsed.api_key == std::optional<std::string>("sk-abcdefghijklmnop"));
}

TEST_CASE("agent paste bare url is a base url") {
    const PasteResult parsed = parse_paste("https://api.deepseek.com/v1/");
    CHECK(parsed.kind == PasteKind::BaseUrl);
    CHECK(parsed.base_url == std::optional<std::string>("https://api.deepseek.com/v1"));
    CHECK(!parsed.api_key.has_value());
}

TEST_CASE("agent paste bare key keeps newlines and spaces out") {
    const PasteResult parsed = parse_paste("  sk-abcdefghijklmnop\n ");
    CHECK(parsed.kind == PasteKind::Key);
    CHECK(parsed.api_key == std::optional<std::string>("sk-abcdefghijklmnop"));
    CHECK(!parsed.base_url.has_value());
}

TEST_CASE("agent paste long url paste without sk is a key") {
    const PasteResult parsed = parse_paste("https://a.test\nx\n y");
    CHECK(parsed.kind == PasteKind::Key);
    CHECK(parsed.api_key == std::optional<std::string>("https://a.testxy"));
}

TEST_CASE("agent paste empty paste is reported as empty") {
    const PasteResult parsed = parse_paste("   \n ");
    CHECK(parsed.kind == PasteKind::Empty);
    CHECK(!parsed.api_key.has_value());
    CHECK(!parsed.base_url.has_value());
    CHECK(!parsed.model.has_value());
}

TEST_CASE("agent paste sanitize drops inner whitespace") {
    CHECK(sanitize(" a\tb\r\nc ") == "abc");
}

TEST_CASE("agent secret round trip") {
    CHECK(open(seal("sk-abc")) == "sk-abc");
    CHECK(seal("").empty());
    CHECK(open("").empty());
    CHECK(seal("   ").empty());
    CHECK(open("   ").empty());
}

TEST_CASE("agent secret ciphertext matches the legacy masks") {
    CHECK(seal("sk-abc") == "qSlTUgDa");
}

TEST_CASE("agent secret non ascii plaintext round trips through utf8") {
    const std::string plain = "sk-密钥-🔑";
    CHECK(open(seal(plain)) == plain);
}

TEST_CASE("agent secret bad ciphertext is empty rather than an error") {
    CHECK(open("!!!not-base64!!!").empty());
    CHECK(open("YWJj").empty());
    CHECK(open("YWJjZA").empty());
    CHECK(open("YWJjZA===").empty());
    CHECK(open("qSlTUgDa") == "sk-abc");
}

TEST_CASE("agent traffic counts and top domains") {
    const std::vector<DnsRow> dns = {
        {"a.test", "PASSED", false},
        {"a.test", "BLOCKED", false},
        {"b.test", "CACHED", true},
        {"c.test", "REWRITTEN", false},
    };
    const Summary summary = summarize(dns, {"blocked", "passthrough"}, std::nullopt);
    CHECK(summary.dns_samples == 4);
    CHECK(summary.blocked_dns == 1);
    CHECK(summary.rewritten_dns == 1);
    CHECK(summary.cached_dns == 1);
    CHECK(summary.http_samples == 2);
    CHECK(summary.blocked_http == 1);
    CHECK(summary.bypassed_http == 1);
    CHECK(summary.top_domains[0] == std::pair<std::string, uint32_t>("a.test", 2));
    CHECK(!summary.is_empty());
    const std::string rendered = summary.render();
    CHECK(rendered.starts_with("【近期 DNS 监控统计】\n- 采样数量: 4 条\n"));
    CHECK(rendered.find("- 规则拦截: 1 条, 规则覆写: 1 条, 缓存命中: 1 条") != std::string::npos);
    CHECK(rendered.find("  * a.test (请求 2 次)") != std::string::npos);
    CHECK(rendered.find("- 采样数量: 2 条, 拦截数: 1, 旁路直连数: 1") != std::string::npos);
    CHECK(!rendered.ends_with('\n'));
}

TEST_CASE("agent traffic empty tables say so instead of omitting the section") {
    const Summary summary = summarize({}, {}, std::nullopt);
    CHECK(summary.is_empty());
    const std::string rendered = summary.render();
    CHECK(rendered.find("高频请求域名: 采样窗口内没有任何 DNS 记录") != std::string::npos);
    CHECK(rendered.find("采样数量: 0 条（未装/未信任 CA 时不产生此类记录）") != std::string::npos);
}

TEST_CASE("agent traffic missing https surface is reported as such") {
    const std::vector<DnsRow> dns = {{"a.test", "PASSED", false}};
    const Summary summary =
        summarize(dns, {}, std::optional<std::string>("简洁模式不产生 HTTPS 检查记录"));
    const std::string rendered = summary.render();
    CHECK(rendered.find("- 本工作模式没有 HTTPS 检查面：简洁模式不产生 HTTPS 检查记录") !=
          std::string::npos);
    CHECK(rendered.find("采样数量: 0 条") == std::string::npos);
}

TEST_CASE("agent traffic top domains are capped at eight and ties break on the domain") {
    std::vector<DnsRow> dns;
    for (int index = 0; index < 12; ++index) {
        dns.push_back({"h" + std::to_string(index) + ".test", "PASSED", false});
    }
    dns.push_back({"zz.test", "PASSED", false});
    dns.push_back({"zz.test", "PASSED", false});
    const Summary summary = summarize(dns, {}, std::nullopt);
    CHECK(summary.top_domains.size() == 8);
    CHECK(summary.top_domains[0] == std::pair<std::string, uint32_t>("zz.test", 2));
    std::vector<std::string> names;
    for (size_t index = 1; index < summary.top_domains.size(); ++index) {
        names.push_back(summary.top_domains[index].first);
    }
    CHECK(names == std::vector<std::string>({"h0.test", "h1.test", "h10.test", "h11.test",
                                             "h2.test", "h3.test", "h4.test"}));
}

TEST_CASE("agent prompt domain prompt has the four sections") {
    const AnalysisRequest request = domain_request("example.com", "  be brief  ", std::nullopt);
    CHECK(request.system_prompt == "be brief");
    CHECK(request.user_prompt.starts_with(
        "请对以下目标域名进行网络安全与解析特征分析：\n目标域名：example.com\n\n"));
    for (const char* section :
         {"### 1. 域名归属与服务画像", "### 2. 安全与风险评估", "### 3. 处置建议",
          "### 4. 简要总结"}) {
        CHECK(request.user_prompt.find(section) != std::string::npos);
    }
    CHECK(request.user_prompt.ends_with("用 1~2 句话概括最终结论。"));
    CHECK(request.user_prompt.find("上下文") == std::string::npos);
}

TEST_CASE("agent prompt empty system prompt falls back to the default") {
    const AnalysisRequest request = domain_request("example.com", "   ", std::nullopt);
    CHECK(request.system_prompt == kDefaultDomainSystemPrompt);
    const AnalysisRequest traffic = traffic_request(summarize({}, {}, std::nullopt), "");
    CHECK(traffic.system_prompt == kDefaultTrafficSystemPrompt);
}

TEST_CASE("agent prompt context is inserted between the target and the sections") {
    const AnalysisRequest request = domain_request(
        "example.com", "", std::optional<std::string>("  DNS: a.test -> BLOCKED \n"));
    CHECK(request.user_prompt.find(
              "目标域名：example.com\n\n【近期设备请求与命中上下文】：\nDNS: a.test -> BLOCKED\n\n请按以下结构") !=
          std::string::npos);
    const AnalysisRequest blank =
        domain_request("example.com", "", std::optional<std::string>("   "));
    CHECK(blank.user_prompt.find("上下文") == std::string::npos);
}

TEST_CASE("agent prompt traffic prompt wraps the rendered summary") {
    const std::vector<DnsRow> dns = {{"a.test", "BLOCKED", false}};
    const AnalysisRequest request = traffic_request(summarize(dns, {}, std::nullopt), "sys");
    CHECK(request.system_prompt == "sys");
    CHECK(request.user_prompt.starts_with(
        "以下是当前设备近期产生的网络请求与 DNS 解析监控统计数据：\n---\n【近期 DNS 监控统计】\n"));
    CHECK(request.user_prompt.find("\n---\n\n请根据以上流量数据") != std::string::npos);
    CHECK(request.user_prompt.find("### 4. 优化建议") != std::string::npos);
}

TEST_CASE("agent prompt empty samples tell the model not to invent anything") {
    const AnalysisRequest request = traffic_request(summarize({}, {}, std::nullopt), "");
    CHECK(request.user_prompt.find("样本不足，无法研判") != std::string::npos);
    CHECK(request.user_prompt.find("### 1.") == std::string::npos);
}

TEST_CASE("agent payload summary round trips") {
    Summary summary;
    summary.dns_samples = 3;
    summary.blocked_dns = 1;
    summary.rewritten_dns = 2;
    summary.cached_dns = 3;
    summary.top_domains = {{"a.test", 2}, {"b.test", 1}};
    summary.http_samples = 4;
    summary.blocked_http = 5;
    summary.bypassed_http = 6;
    Writer writer;
    write_summary(writer, summary);
    Reader reader(writer.finish());
    const auto decoded = read_summary(reader);
    REQUIRE(decoded.has_value());
    CHECK(decoded->dns_samples == 3);
    CHECK(decoded->blocked_dns == 1);
    CHECK(decoded->rewritten_dns == 2);
    CHECK(decoded->cached_dns == 3);
    CHECK(decoded->top_domains == summary.top_domains);
    CHECK(decoded->http_samples == 4);
    CHECK(decoded->blocked_http == 5);
    CHECK(decoded->bypassed_http == 6);
    CHECK(!decoded->unavailable_reason.has_value());
}

TEST_CASE("agent payload short payload is rejected") {
    Reader reader(std::string_view("\x01\x02\x03", 3));
    CHECK(!read_summary(reader).has_value());
}

TEST_CASE("agent ffi paste entry round trips") {
    const auto bytes = call_text(diting_agent_core_paste,
                                 "https://api.test/v1, sk-abcdefghijklmnop");
    Reader reader = body_of(bytes);
    CHECK(reader.u8() == std::optional<uint8_t>(static_cast<uint8_t>(PasteKind::Both)));
    CHECK(reader.opt_string() == std::optional<std::optional<std::string>>("https://api.test/v1"));
    CHECK(reader.opt_string() ==
          std::optional<std::optional<std::string>>("sk-abcdefghijklmnop"));
    const auto model = reader.opt_string();
    REQUIRE(model.has_value());
    CHECK(!model->has_value());
}

TEST_CASE("agent ffi secret entry seals and opens") {
    Writer writer;
    writer.u8(0);
    writer.string("sk-abc");
    const auto sealed_bytes = call_entry(diting_agent_core_secret, bytes_of(writer));
    Reader reader = body_of(sealed_bytes);
    const auto sealed = reader.string();
    REQUIRE(sealed.has_value());

    Writer open_writer;
    open_writer.u8(1);
    open_writer.string(*sealed);
    const auto opened_bytes = call_entry(diting_agent_core_secret, bytes_of(open_writer));
    CHECK(body_of(opened_bytes).string() == std::optional<std::string>("sk-abc"));
}

TEST_CASE("agent ffi summary entry aggregates then renders") {
    Writer writer;
    writer.u8(0);
    writer.opt_string(std::nullopt);
    writer.u32(2);
    writer.string("a.test");
    writer.string("PASSED");
    writer.u8(0);
    writer.string("a.test");
    writer.string("BLOCKED");
    writer.u8(1);
    writer.u32(1);
    writer.string("blocked");
    const auto summary_bytes = call_entry(diting_agent_core_summary, bytes_of(writer));
    Reader reader = body_of(summary_bytes);
    CHECK(reader.u32() == std::optional<uint32_t>(2));
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    CHECK(reader.u32() == std::optional<uint32_t>(0));
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    CHECK(reader.u32() == std::optional<uint32_t>(0));
    const auto unavailable = reader.opt_string();
    REQUIRE(unavailable.has_value());
    CHECK(!unavailable->has_value());
    CHECK(reader.u32() == std::optional<uint32_t>(1));
    CHECK(reader.string() == std::optional<std::string>("a.test"));
    CHECK(reader.u32() == std::optional<uint32_t>(2));

    Writer render;
    render.u8(1);
    const Summary built = summarize({{"a.test", "PASSED", false}}, {}, std::nullopt);
    write_summary(render, built);
    const auto rendered_bytes = call_entry(diting_agent_core_summary, bytes_of(render));
    const auto text = body_of(rendered_bytes).string();
    REQUIRE(text.has_value());
    CHECK(text->starts_with("【近期 DNS 监控统计】"));
}

TEST_CASE("agent ffi prompt entry builds both modes") {
    Writer domain;
    domain.u8(0);
    domain.string("example.com");
    domain.string("sys");
    domain.opt_string(std::optional<std::string>("log line"));
    const auto built = call_entry(diting_agent_core_prompt, bytes_of(domain));
    Reader reader = body_of(built);
    CHECK(reader.string() == std::optional<std::string>("sys"));
    const auto user = reader.string();
    REQUIRE(user.has_value());
    CHECK(user->find("目标域名：example.com") != std::string::npos);
    CHECK(user->find("log line") != std::string::npos);

    Writer traffic;
    traffic.u8(1);
    traffic.string("");
    write_summary(traffic, summarize({}, {}, std::nullopt));
    const auto traffic_built = call_entry(diting_agent_core_prompt, bytes_of(traffic));
    Reader traffic_reader = body_of(traffic_built);
    CHECK(traffic_reader.string() == std::optional<std::string>(kDefaultTrafficSystemPrompt));
    const auto prompt = traffic_reader.string();
    REQUIRE(prompt.has_value());
    CHECK(prompt->find("样本不足") != std::string::npos);
}

TEST_CASE("agent ffi api entry covers endpoints chat and models") {
    Writer endpoint;
    endpoint.u8(0);
    endpoint.string("https://api.deepseek.com");
    const auto bytes = call_entry(diting_agent_core_api, bytes_of(endpoint));
    Reader reader = body_of(bytes);
    CHECK(reader.u8() == std::optional<uint8_t>(1));
    CHECK(reader.string() ==
          std::optional<std::string>("https://api.deepseek.com/v1/chat/completions"));

    Writer empty_endpoint;
    empty_endpoint.u8(1);
    empty_endpoint.string("  ");
    const auto empty_bytes = call_entry(diting_agent_core_api, bytes_of(empty_endpoint));
    CHECK(body_of(empty_bytes).u8() == std::optional<uint8_t>(0));

    Writer chat;
    chat.u8(3);
    chat.string(R"({"choices":[{"message":{"content":" hi "}}]})");
    chat.string("m");
    const auto chat_bytes = call_entry(diting_agent_core_api, bytes_of(chat));
    Reader chat_reader = body_of(chat_bytes);
    CHECK(chat_reader.u8() == std::optional<uint8_t>(0));
    CHECK(chat_reader.string() == std::optional<std::string>("hi"));
    CHECK(chat_reader.string() == std::optional<std::string>("m"));

    Writer models;
    models.u8(4);
    models.string(R"({"data":[{"id":"b"},{"id":"a"}]})");
    const auto model_bytes = call_entry(diting_agent_core_api, bytes_of(models));
    Reader model_reader = body_of(model_bytes);
    CHECK(model_reader.u8() == std::optional<uint8_t>(0));
    CHECK(model_reader.u32() == std::optional<uint32_t>(2));
    CHECK(model_reader.string() == std::optional<std::string>("a"));
    CHECK(model_reader.string() == std::optional<std::string>("b"));

    Writer status;
    status.u8(5);
    status.u32(401);
    status.string(R"({"error":{"message":"Invalid token"}})");
    const auto status_bytes = call_entry(diting_agent_core_api, bytes_of(status));
    Reader status_reader = body_of(status_bytes);
    CHECK(status_reader.u8() == std::optional<uint8_t>(static_cast<uint8_t>(StatusKind::BadKey)));
    CHECK(status_reader.opt_string() == std::optional<std::optional<std::string>>("Invalid token"));
}

TEST_CASE("agent ffi malformed payloads are rejected") {
    CHECK(!call_entry(diting_agent_core_secret, {}).has_value());
    CHECK(!call_entry(diting_agent_core_prompt, {0}).has_value());
    CHECK(!call_entry(diting_agent_core_api, {9}).has_value());
    Writer writer;
    writer.u8(0);
    writer.u32(3);
    CHECK(!call_entry(diting_agent_core_summary, bytes_of(writer)).has_value());
    CHECK(!call_text(diting_agent_core_paste, std::string_view("\xff", 1)).has_value());
}

TEST_CASE("agent ffi reports abi and handles alloc zero") {
    CHECK(diting_agent_core_abi_version() == 1);
    CHECK(diting_agent_core_alloc(0) == nullptr);
    diting_agent_core_free(nullptr, 0);
    size_t out_len = 55;
    uint8_t* pointer = diting_agent_core_paste(nullptr, 0, &out_len);
    CHECK(pointer != nullptr);
    CHECK(out_len > 0);
    diting_agent_core_free(pointer, out_len);
}
