#include "kernels/services/services.hpp"

#include <cstddef>
#include <optional>
#include <span>
#include <string>
#include <string_view>
#include <vector>

namespace diting::services {
namespace {

struct Service {
    std::string_view id;
    std::string_view name;
    std::string_view category;
    std::span<const std::string_view> domains;
};

constexpr std::string_view kSocial[] = {"social"};
constexpr std::string_view kVideo[] = {"video"};
constexpr std::string_view kMessaging[] = {"messaging"};
constexpr std::string_view kGaming[] = {"gaming"};
constexpr std::string_view kAds[] = {"ads"};

constexpr std::string_view kFacebookDomains[] = {"facebook.com", "fbcdn.net", "fb.com",
                                                 "messenger.com"};
constexpr std::string_view kInstagramDomains[] = {"instagram.com", "cdninstagram.com"};
constexpr std::string_view kTwitterDomains[] = {"twitter.com", "x.com", "t.co", "twimg.com"};
constexpr std::string_view kRedditDomains[] = {"reddit.com", "redd.it", "redditmedia.com"};
constexpr std::string_view kTiktokDomains[] = {"tiktok.com", "tiktokcdn.com", "tiktokv.com"};
constexpr std::string_view kWeiboDomains[] = {"weibo.com", "weibo.cn", "sinaimg.cn"};
constexpr std::string_view kYoutubeDomains[] = {"youtube.com", "youtu.be", "googlevideo.com",
                                                "ytimg.com"};
constexpr std::string_view kNetflixDomains[] = {"netflix.com", "nflxvideo.net", "nflximg.net"};
constexpr std::string_view kTwitchDomains[] = {"twitch.tv", "ttvnw.net", "jtvnw.net"};
constexpr std::string_view kBilibiliDomains[] = {"bilibili.com", "bilivideo.com", "hdslb.com"};
constexpr std::string_view kWhatsappDomains[] = {"whatsapp.com", "whatsapp.net"};
constexpr std::string_view kTelegramDomains[] = {"telegram.org", "t.me", "telegram.me"};
constexpr std::string_view kDiscordDomains[] = {"discord.com", "discordapp.com", "discord.gg"};
constexpr std::string_view kSteamDomains[] = {"steampowered.com", "steamcommunity.com",
                                              "steamstatic.com"};
constexpr std::string_view kEpicgamesDomains[] = {"epicgames.com", "epicgames.dev",
                                                  "unrealengine.com"};
constexpr std::string_view kDoubleclickDomains[] = {"doubleclick.net",
                                                    "googleads.g.doubleclick.net"};
constexpr std::string_view kGooglesyndicationDomains[] = {"googlesyndication.com",
                                                          "googleadservices.com"};

const Service kCatalog[] = {
    {"facebook", "Facebook", "social", kFacebookDomains},
    {"instagram", "Instagram", "social", kInstagramDomains},
    {"twitter", "X (Twitter)", "social", kTwitterDomains},
    {"reddit", "Reddit", "social", kRedditDomains},
    {"tiktok", "TikTok", "social", kTiktokDomains},
    {"weibo", "微博", "social", kWeiboDomains},
    {"youtube", "YouTube", "video", kYoutubeDomains},
    {"netflix", "Netflix", "video", kNetflixDomains},
    {"twitch", "Twitch", "video", kTwitchDomains},
    {"bilibili", "哔哩哔哩", "video", kBilibiliDomains},
    {"whatsapp", "WhatsApp", "messaging", kWhatsappDomains},
    {"telegram", "Telegram", "messaging", kTelegramDomains},
    {"discord", "Discord", "messaging", kDiscordDomains},
    {"steam", "Steam", "gaming", kSteamDomains},
    {"epicgames", "Epic Games", "gaming", kEpicgamesDomains},
    {"doubleclick", "DoubleClick", "ads", kDoubleclickDomains},
    {"googlesyndication", "Google AdSense", "ads", kGooglesyndicationDomains},
};

constexpr std::string_view kCategories[] = {"social", "video", "messaging", "gaming", "ads"};

const Service* find_service(std::string_view id) noexcept {
    for (const auto& service : kCatalog) {
        if (service.id == id) {
            return &service;
        }
    }
    return nullptr;
}

json::Value service_json(const Service& service) {
    json::Value item = json::Value::object();
    item["id"] = std::string(service.id);
    item["name"] = std::string(service.name);
    item["category"] = std::string(service.category);
    json::Value domains = json::Value::array();
    for (const auto domain : service.domains) {
        domains.push_back(std::string(domain));
    }
    item["domains"] = std::move(domains);
    return item;
}

json::Value catalog_json() {
    json::Value categories = json::Value::array();
    for (const auto category : kCategories) {
        categories.push_back(std::string(category));
    }
    json::Value services = json::Value::array();
    for (const auto category : kCategories) {
        for (const auto& service : kCatalog) {
            if (service.category == category) {
                services.push_back(service_json(service));
            }
        }
    }
    json::Value answer = json::Value::object();
    answer["categories"] = std::move(categories);
    answer["services"] = std::move(services);
    return answer;
}

std::vector<std::string> text_list(const json::Value* value) {
    std::vector<std::string> items;
    if (value == nullptr || !value->is_array()) {
        return items;
    }
    for (const auto& entry : *value) {
        if (!entry.is_string()) {
            continue;
        }
        items.emplace_back(entry.get_ref<const std::string&>());
    }
    return items;
}

bool contains(const std::vector<std::string>& items, std::string_view value) {
    for (const auto& item : items) {
        if (item == value) {
            return true;
        }
    }
    return false;
}

struct ExpandedRule {
    std::string pattern;
    std::string_view service_id;
    std::string_view service_name;
    std::string kind;
};

json::Value expand(const std::vector<std::string>& service_ids, std::string_view requested_kind) {
    const std::string kind = requested_kind == "allow" ? "allow" : "block";
    std::vector<ExpandedRule> rules;
    std::vector<std::string> seen;
    std::vector<std::string> unknown;
    std::vector<std::string> resolved;

    for (const auto& id : service_ids) {
        const Service* service = find_service(id);
        if (service == nullptr) {
            if (!contains(unknown, id)) {
                unknown.push_back(id);
            }
            continue;
        }
        if (!contains(resolved, service->id)) {
            resolved.emplace_back(service->id);
        }
        for (const auto domain : service->domains) {
            std::string plain(domain);
            std::string wildcard = "*." + plain;
            for (const auto* pattern : {&plain, &wildcard}) {
                if (contains(seen, *pattern)) {
                    continue;
                }
                seen.push_back(*pattern);
                rules.push_back(ExpandedRule{*pattern, service->id, service->name, kind});
            }
        }
    }

    json::Value rules_json = json::Value::array();
    for (const auto& rule : rules) {
        json::Value item = json::Value::object();
        item["pattern"] = rule.pattern;
        item["serviceId"] = std::string(rule.service_id);
        item["serviceName"] = std::string(rule.service_name);
        item["kind"] = rule.kind;
        rules_json.push_back(std::move(item));
    }
    json::Value resolved_json = json::Value::array();
    for (const auto& id : resolved) {
        resolved_json.push_back(id);
    }
    json::Value unknown_json = json::Value::array();
    for (const auto& id : unknown) {
        unknown_json.push_back(id);
    }
    json::Value answer = json::Value::object();
    answer["kind"] = kind;
    answer["services"] = std::move(resolved_json);
    answer["unknown"] = std::move(unknown_json);
    answer["rules"] = std::move(rules_json);
    answer["count"] = rules.size();
    return answer;
}

}  // namespace

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "services.catalog") {
        return catalog_json();
    }
    if (*op == "services.expand") {
        const auto ids = text_list(json::member(request, "serviceIds"));
        const auto kind = json::as_str(json::member(request, "kind"));
        return expand(ids, kind.has_value() ? *kind : std::string_view("block"));
    }
    return std::nullopt;
}

}  // namespace diting::services
