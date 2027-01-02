#include "kernels/agent/agent.hpp"

#include <optional>
#include <string>
#include <string_view>

#include "common/unicode.hpp"

namespace diting::agent {

const char* const kDefaultDomainSystemPrompt =
    "你是一名资深网络安全与 DNS 分析专家。你的任务是对用户给定的域名进行客观、准确、深入的安全分析。";
const char* const kDefaultTrafficSystemPrompt =
    "你是一名网络安全与 DNS 流量分析专家，精通 DNS 协议、网络威胁防御和隐私保护。";

namespace {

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

std::string resolved_system_prompt(std::string_view system_prompt, const char* fallback) {
    const std::string_view trimmed = unicode::trim(system_prompt);
    if (trimmed.empty()) {
        return fallback;
    }
    return std::string(trimmed);
}

}  // namespace

AnalysisRequest domain_request(std::string_view domain, std::string_view system_prompt,
                               const std::optional<std::string>& context) {
    std::string out;
    out.reserve(1024);
    out.append("请对以下目标域名进行网络安全与解析特征分析：\n");
    out.append("目标域名：");
    out.append(domain);
    out.push_back('\n');
    if (context.has_value()) {
        const std::string_view trimmed = unicode::trim(*context);
        if (!trimmed.empty()) {
            out.push_back('\n');
            out.append("【近期设备请求与命中上下文】：\n");
            out.append(trimmed);
            out.push_back('\n');
        }
    }
    out.push_back('\n');
    out.append("请按以下结构输出分析报告（使用 Markdown 标题与要点列表，保持清晰明确）：\n");
    out.append("### 1. 域名归属与服务画像\n");
    out.append(
        "说明该域名所属厂商、业务分类（例如：核心云服务/CDN节点/常规业务/广告追踪/数据遥测/异常外联等）。\n");
    out.append("### 2. 安全与风险评估\n");
    out.append(
        "明确给出风险评级：【安全】、【低风险】、【中风险】或【高危】，并说明原因（是否存在恶意挖矿、C2控制、钓鱼欺诈、隐私追踪等特征）。\n");
    out.append("### 3. 处置建议\n");
    out.append(
        "给出具体处置建议：【建议正常放行】、【建议加入白名单】、【建议加入屏蔽规则】或【建议旁路直连】，并说明理由。\n");
    out.append("### 4. 简要总结\n");
    out.append("用 1~2 句话概括最终结论。\n");
    AnalysisRequest request;
    request.system_prompt = resolved_system_prompt(system_prompt, kDefaultDomainSystemPrompt);
    request.user_prompt = trim_end_whitespace(out);
    return request;
}

AnalysisRequest traffic_request(const Summary& summary, std::string_view system_prompt) {
    std::string out;
    out.reserve(1536);
    out.append("以下是当前设备近期产生的网络请求与 DNS 解析监控统计数据：\n");
    out.append("---\n");
    out.append(summary.render());
    out.append("\n---\n\n");
    if (summary.is_empty()) {
        out.append(
            "注意：以上采样窗口内没有任何记录。请明确说明「样本不足，无法研判」，不要编造域名或请求特征。\n");
    } else {
        out.append("请根据以上流量数据，生成一份网络安全分析报告（使用 Markdown 格式）：\n");
        out.append("### 1. 总体网络安全状况\n");
        out.append(
            "评估当前网络健康度等级（【健康良好】/【存在一般隐患】/【高风险可疑】），总结当前网络请求的总体特征。\n");
        out.append("### 2. 关键与异常请求分析\n");
        out.append(
            "指出数据中高频请求、被频繁拦截、具有潜在数据遥测或可疑外联行为的域名与协议。\n");
        out.append("### 3. 防护效果评估\n");
        out.append("分析当前软件规则拦截率是否处于合理区间，是否存在策略过度或防护盲区。\n");
        out.append("### 4. 优化建议\n");
        out.append(
            "列举建议加入黑名单屏蔽的风险域名，以及可能误拦截建议加入白名单的业务域名。\n");
    }
    AnalysisRequest request;
    request.system_prompt = resolved_system_prompt(system_prompt, kDefaultTrafficSystemPrompt);
    request.user_prompt = trim_end_whitespace(out);
    return request;
}

}  // namespace diting::agent
