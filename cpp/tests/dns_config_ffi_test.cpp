#include "dns_config_test_support.hpp"

TEST_CASE("dns tunnel input decodes every field") {
    wire::Writer writer;
    writer.u8(0b1'0011);
    writer.u8(0b1);
    writer.string("parallel_race");
    writer.string("preset_alidns_dns");
    writer.strings({"preset_google_dns"});
    writer.strings({"preset_alidns_dns", "preset_dnspod_dns"});
    writer.strings({});
    writer.opt_string(std::nullopt);
    writer.strings({"preset_alidns"});
    writer.opt_string(std::string("[]"));
    writer.string("refused");
    writer.i32(130);
    writer.i32(7);
    writer.i32(120);
    writer.i32(600);
    writer.i32(80);
    writer.i32(160);
    const std::string bytes = writer.finish();
    wire::Reader reader(bytes);
    const auto settings = input::tunnel_settings(reader);
    REQUIRE(settings.has_value());
    CHECK(settings->bootstrap_enabled);
    CHECK(settings->mode_raw == "parallel_race");
    CHECK(settings->selected_provider_id == "preset_alidns_dns");
    CHECK(settings->smart_prediction_provider_ids == std::vector<std::string>{"preset_google_dns"});
    CHECK(settings->parallel_race_provider_ids ==
          std::vector<std::string>{"preset_alidns_dns", "preset_dnspod_dns"});
    CHECK(settings->primary_backup_provider_ids.empty());
    CHECK(!settings->user_providers_json.has_value());
    CHECK(settings->bootstrap_preset_ids == std::vector<std::string>{"preset_alidns"});
    CHECK(settings->bootstrap_custom_json == std::optional<std::string>("[]"));
    CHECK(settings->block_response_mode == "refused");
    CHECK(settings->cache.enabled);
    CHECK(settings->cache.ttl_scale_percent == 130);
    CHECK(settings->dynamic.enabled);
    CHECK(settings->dynamic.request_threshold == 7);
    CHECK(settings->dynamic.window_seconds == 120);
    CHECK(settings->dynamic.nxdomain_seconds == 600);
    CHECK(settings->connection_rate_limit.enabled);
    CHECK(settings->connection_rate_limit.rate == 80);
    CHECK(settings->connection_rate_limit.burst == 160);
}

TEST_CASE("dns tunnel flags carry the booleans") {
    wire::Writer writer;
    writer.u8(0);
    writer.u8(0);
    writer.string("single");
    writer.string("preset_alidns_dns");
    writer.strings({});
    writer.strings({});
    writer.strings({});
    writer.opt_string(std::nullopt);
    writer.strings({});
    writer.opt_string(std::nullopt);
    writer.string("nxdomain");
    writer.i32(100);
    writer.i32(50);
    writer.i32(100);
    writer.i32(5);
    writer.i32(60);
    writer.i32(300);
    const std::string bytes = writer.finish();
    wire::Reader reader(bytes);
    const auto settings = input::tunnel_settings(reader);
    REQUIRE(settings.has_value());
    CHECK(!settings->bootstrap_enabled);
    CHECK(!settings->cache.enabled);
    CHECK(settings->cache.ttl_scale_percent == 100);
    CHECK(!settings->dynamic.enabled);
    CHECK(!settings->connection_rate_limit.enabled);
}

TEST_CASE("dns server input decodes") {
    wire::Writer writer;
    writer.u8(0b111);
    writer.string("primary_backup");
    writer.string("custom_doh");
    writer.strings({"preset_alidns_dns"});
    writer.strings({"preset_alidns_dns"});
    writer.strings({"preset_cloudflare_doh", "preset_alidns_dns"});
    writer.i32(2053);
    writer.string("high_hit_rate");
    writer.string("nodata");
    writer.i32(9);
    writer.i32(30);
    writer.i32(120);
    writer.opt_string(std::string("[]"));
    writer.i32(20);
    writer.i32(40);
    writer.i32(24);
    writer.i32(56);
    writer.string("192.168.0.1,10.0.0.0/8");
    const std::string bytes = writer.finish();
    wire::Reader reader(bytes);
    const auto settings = input::server_settings(reader);
    REQUIRE(settings.has_value());
    CHECK(settings->ad_block_enabled);
    CHECK(settings->cache_enabled);
    CHECK(settings->dynamic.enabled);
    CHECK(settings->resolution_mode_raw == "primary_backup");
    CHECK(settings->selected_upstream_id == "custom_doh");
    CHECK(settings->smart_prediction_provider_ids ==
          std::vector<std::string>{"preset_alidns_dns"});
    CHECK(settings->parallel_race_provider_ids ==
          std::vector<std::string>{"preset_alidns_dns"});
    CHECK(settings->primary_backup_provider_ids ==
          std::vector<std::string>{"preset_cloudflare_doh", "preset_alidns_dns"});
    CHECK(settings->port == 2053);
    CHECK(settings->cache_preset_raw == "high_hit_rate");
    CHECK(settings->block_response_mode == "nodata");
    CHECK(settings->dynamic.request_threshold == 9);
    CHECK(settings->dynamic.window_seconds == 30);
    CHECK(settings->dynamic.nxdomain_seconds == 120);
    CHECK(settings->custom_upstreams_json == std::optional<std::string>("[]"));
    CHECK(!settings->rate_limit.enabled);
    CHECK(settings->rate_limit.rate == 20);
    CHECK(settings->rate_limit.burst == 40);
    CHECK(settings->rate_limit.ipv4_prefix == 24);
    CHECK(settings->rate_limit.ipv6_prefix == 56);
    CHECK(settings->rate_limit.exempt ==
          std::vector<std::string>{"192.168.0.1", "10.0.0.0/8"});
}

TEST_CASE("dns input record lists decode and truncation is rejected") {
    wire::Writer writer;
    writer.u32(1);
    writer.string("preset_alidns_dns");
    writer.string("阿里云");
    writer.string("DNS");
    writer.string("");
    writer.string("223.5.5.5");
    writer.i32(53);
    const std::string bytes = writer.finish();
    wire::Reader reader(bytes);
    const auto providers = input::read_providers(reader);
    REQUIRE(providers.has_value());
    REQUIRE(providers->size() == 1);
    CHECK((*providers)[0].protocol == Protocol::Plain);

    const std::string truncated = bytes.substr(0, bytes.size() - 2);
    wire::Reader truncated_reader(truncated);
    CHECK(!input::read_providers(truncated_reader).has_value());
}

TEST_CASE("dns input unknown protocol spelling reads as plain") {
    wire::Writer writer;
    writer.u32(1);
    writer.string("x");
    writer.string("X");
    writer.string("QUIC");
    writer.string("");
    writer.string("1.1.1.1");
    writer.i32(53);
    const std::string bytes = writer.finish();
    wire::Reader reader(bytes);
    const auto providers = input::read_providers(reader);
    REQUIRE(providers.has_value());
    REQUIRE(providers->size() == 1);
    CHECK((*providers)[0].protocol == Protocol::Plain);
}

TEST_CASE("dns ffi tunnel entry returns mode document and rows") {
    const auto bytes = call_entry(diting_dns_config_core_tunnel, tunnel_ffi_payload());
    auto reader = body_of(bytes);
    const auto mode = reader.string();
    REQUIRE(mode.has_value());
    CHECK(*mode == "single");
    const auto document = reader.string();
    REQUIRE(document.has_value());
    CHECK(document->find(R"("mode":"single")") != std::string::npos);
    CHECK(document->find(R"("server":"223.5.5.5:53")") != std::string::npos);
    CHECK(document->find(R"("ttlScalePercent":130)") != std::string::npos);
    CHECK(document->find(R"("maxTtlSeconds":86400)") != std::string::npos);
    CHECK(document->find(R"("staleFallbackSeconds":300)") != std::string::npos);
    CHECK(document->find(R"("mode":"limit_max_ttl")") == std::string::npos);
    CHECK(document->find(R"("connectionRateLimit":{"enabled":true)") != std::string::npos);
    CHECK(reader.u32() == 1);
    CHECK(reader.string() == std::optional<std::string>("preset_alidns_dns"));
    CHECK(reader.string() == std::optional<std::string>("阿里云"));
    CHECK(reader.string() == std::optional<std::string>("DNS"));
    CHECK(reader.string() == std::optional<std::string>(""));
    CHECK(reader.string() == std::optional<std::string>("223.5.5.5"));
    CHECK(reader.i32() == std::optional<int32_t>(53));
    CHECK(reader.u32() == 1);
    CHECK(reader.string() == std::optional<std::string>("preset_alidns"));
    CHECK(reader.string() == std::optional<std::string>("阿里云"));
    CHECK(reader.string() == std::optional<std::string>("223.5.5.5"));
}

TEST_CASE("dns ffi server entry returns port mode document and upstreams") {
    wire::Writer writer;
    writer.u8(0b010);
    writer.string("primary_backup");
    writer.string("preset_cloudflare_doh");
    writer.strings({});
    writer.strings({});
    writer.strings({"preset_cloudflare_doh", "preset_alidns_dns"});
    writer.i32(1053);
    writer.string("balanced");
    writer.string("nxdomain");
    writer.i32(5);
    writer.i32(60);
    writer.i32(300);
    writer.opt_string(std::nullopt);
    writer.i32(0);
    writer.i32(0);
    writer.i32(0);
    writer.i32(0);
    writer.string("");
    writer.u32(2);
    writer.string("preset_alidns_dns");
    writer.string("阿里云");
    writer.string("DNS");
    writer.string("223.5.5.5");
    writer.i32(53);
    writer.string("preset_cloudflare_doh");
    writer.string("Cloudflare");
    writer.string("DOH");
    writer.string("https://cloudflare-dns.com/dns-query");
    writer.i32(443);
    const auto bytes = call_entry(diting_dns_config_core_server, writer.finish());
    auto reader = body_of(bytes);
    CHECK(reader.i32() == std::optional<int32_t>(1053));
    CHECK(reader.string() == std::optional<std::string>("primary_backup"));
    const auto document = reader.string();
    REQUIRE(document.has_value());
    CHECK(document->find(R"("mode":"primary_backup")") != std::string::npos);
    CHECK(document->find(R"("url":"https://cloudflare-dns.com/dns-query")") != std::string::npos);
    CHECK(reader.u32() == 2);
    CHECK(reader.string() == std::optional<std::string>("preset_cloudflare_doh"));
    CHECK(reader.string() == std::optional<std::string>("Cloudflare"));
    CHECK(reader.string() == std::optional<std::string>("DOH"));
    CHECK(reader.string() == std::optional<std::string>("https://cloudflare-dns.com/dns-query"));
    CHECK(reader.i32() == std::optional<int32_t>(443));
    CHECK(reader.string() == std::optional<std::string>("preset_alidns_dns"));
    CHECK(reader.string() == std::optional<std::string>("阿里云"));
    CHECK(reader.string() == std::optional<std::string>("DNS"));
    CHECK(reader.string() == std::optional<std::string>("223.5.5.5"));
    CHECK(reader.i32() == std::optional<int32_t>(53));
}

TEST_CASE("dns ffi provider ops cover split parse encode upsert and join") {
    {
        wire::Writer split;
        split.u8(0);
        split.string("DOT");
        split.string("dot.example:8853");
        auto reader =
            body_of(call_entry(diting_dns_config_core_providers, split.finish()));
        CHECK(reader.string() == std::optional<std::string>(""));
        CHECK(reader.string() == std::optional<std::string>("dot.example"));
        CHECK(reader.i32() == std::optional<int32_t>(8853));
    }
    {
        wire::Writer parse;
        parse.u8(1);
        parse.opt_string(std::string(
            R"([{"id":"a","name":"A","protocol":"DOT","url":"","host":"h","port":853}])"));
        auto reader =
            body_of(call_entry(diting_dns_config_core_providers, parse.finish()));
        CHECK(reader.u32() == 1);
        CHECK(reader.string() == std::optional<std::string>("a"));
    }
    {
        wire::Writer encode;
        encode.u8(2);
        encode.u32(1);
        encode.string("user_1");
        encode.string("自建 DoH");
        encode.string("DOH");
        encode.string("https://dns.example/query");
        encode.string("");
        encode.i32(853);
        auto reader =
            body_of(call_entry(diting_dns_config_core_providers, encode.finish()));
        const auto json = reader.string();
        REQUIRE(json.has_value());
        CHECK(json->find(R"("protocol":"DOH")") != std::string::npos);
        CHECK(json->find(R"("name":"自建 DoH")") != std::string::npos);
    }
    {
        wire::Writer upsert;
        upsert.u8(3);
        upsert.u32(1);
        upsert.string("user_1");
        upsert.string("旧名");
        upsert.string("DOT");
        upsert.string("");
        upsert.string("old");
        upsert.i32(853);
        upsert.string("user_1");
        upsert.string(" 新名 ");
        upsert.string("DOT");
        upsert.string("new.example:853");
        auto reader =
            body_of(call_entry(diting_dns_config_core_providers, upsert.finish()));
        CHECK(reader.u32() == 1);
        CHECK(reader.string() == std::optional<std::string>("user_1"));
        CHECK(reader.string() == std::optional<std::string>("新名"));
    }
    {
        wire::Writer join;
        join.u8(4);
        join.string("::1");
        join.i32(853);
        auto reader =
            body_of(call_entry(diting_dns_config_core_providers, join.finish()));
        CHECK(reader.string() == std::optional<std::string>("[::1]:853"));
    }
}

TEST_CASE("dns ffi upstream ops cover parse encode validate normalize and host port") {
    {
        wire::Writer parse;
        parse.u8(0);
        parse.opt_string(std::string(
            R"([{"id":"u","name":"U","address":"9.9.9.9","port":5353,"protocol":"DNS"}])"));
        auto reader =
            body_of(call_entry(diting_dns_config_core_upstreams, parse.finish()));
        CHECK(reader.u32() == 1);
        CHECK(reader.string() == std::optional<std::string>("u"));
        CHECK(reader.string() == std::optional<std::string>("U"));
        CHECK(reader.string() == std::optional<std::string>("DNS"));
        CHECK(reader.string() == std::optional<std::string>("9.9.9.9"));
        CHECK(reader.i32() == std::optional<int32_t>(5353));
    }
    {
        wire::Writer encode;
        encode.u8(1);
        encode.u32(1);
        encode.string("custom_x");
        encode.string("X");
        encode.string("DOT");
        encode.string("dot.example");
        encode.i32(853);
        auto reader =
            body_of(call_entry(diting_dns_config_core_upstreams, encode.finish()));
        CHECK(reader.string() ==
              std::optional<std::string>(
                  R"([{"id":"custom_x","name":"X","protocol":"DOT","address":"dot.example","port":853}])"));
    }
    {
        wire::Writer validate;
        validate.u8(2);
        validate.string("x");
        validate.string("DOH");
        validate.string("dns.example.com");
        validate.i32(443);
        auto reader =
            body_of(call_entry(diting_dns_config_core_upstreams, validate.finish()));
        CHECK(reader.u8() == std::optional<uint8_t>(2));
    }
    {
        wire::Writer ok;
        ok.u8(2);
        ok.string("x");
        ok.string("DOT");
        ok.string("dot.example.com");
        ok.i32(853);
        auto reader =
            body_of(call_entry(diting_dns_config_core_upstreams, ok.finish()));
        CHECK(reader.u8() == std::optional<uint8_t>(kUpstreamOk));
    }
    {
        wire::Writer normalize;
        normalize.u8(3);
        normalize.string("DNS");
        normalize.string(" [2001:db8::1] ");
        auto reader =
            body_of(call_entry(diting_dns_config_core_upstreams, normalize.finish()));
        CHECK(reader.string() == std::optional<std::string>("2001:db8::1"));
    }
    {
        wire::Writer host_port;
        host_port.u8(4);
        host_port.string("2001:db8::1");
        host_port.i32(53);
        auto reader =
            body_of(call_entry(diting_dns_config_core_upstreams, host_port.finish()));
        CHECK(reader.string() == std::optional<std::string>("[2001:db8::1]:53"));
    }
}

TEST_CASE("dns ffi malformed payloads are rejected") {
    std::string server_payload(1, static_cast<char>(0));
    std::string provider_payload(1, static_cast<char>(9));
    std::string upstream_payload;
    upstream_payload.push_back(static_cast<char>(4));
    upstream_payload.push_back(static_cast<char>(0));
    CHECK(!call_entry(diting_dns_config_core_tunnel, std::string_view()).has_value());
    CHECK(!call_entry(diting_dns_config_core_server, server_payload).has_value());
    CHECK(!call_entry(diting_dns_config_core_providers, provider_payload).has_value());
    CHECK(!call_entry(diting_dns_config_core_upstreams, upstream_payload).has_value());
}

TEST_CASE("dns exact document field order and escaping") {
    auto input = tunnel_settings_default();
    input.privacy = PrivacyInput{{"HTTPS", "SVCB"}, false};
    input.dns64 = Dns64Input{false};
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(config.document ==
          R"({"mode":"single","blockResponse":"NXDOMAIN","dynamicResponse":{"enabled":false,"requestThreshold":5,"windowSeconds":60,"nxDomainDurationSeconds":300},"cache":{"enabled":true,"ttlScalePercent":130,"maxTtlSeconds":86400,"staleFallbackEnabled":true,"staleFallbackSeconds":300,"negativeTtlEnabled":true,"negativeTtlSeconds":30},"providers":[{"id":"preset_alidns_dns","protocol":"PLAIN","server":"223.5.5.5:53","url":""}],"bootstrap":{"enabled":true,"ips":[{"id":"preset_alidns","name":"阿里云","ip":"223.5.5.5"},{"id":"preset_dnspod","name":"腾讯云","ip":"119.29.29.29"},{"id":"preset_volcengine","name":"火山","ip":"180.184.1.1"}]},"privacy":{"blockRecordTypes":["HTTPS","SVCB"],"rebindingProtection":false},"dns64":{"enabled":false},"connectionRateLimit":{"enabled":false,"rate":50,"burst":100}})");
}

TEST_CASE("dns exact server document field order and escaping") {
    auto input = server_settings_default();
    input.rate_limit = RateLimitInput{false, 0, 0, 0, 0, {}};
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    CHECK(config->document ==
          R"({"mode":"single","blockResponse":"NXDOMAIN","dynamicResponse":{"enabled":false,"requestThreshold":5,"windowSeconds":60,"nxDomainDurationSeconds":300},"cache":{"enabled":true,"mode":"limit_max_ttl","maxTtlSeconds":3600,"fixedTtlSeconds":3600,"minTtlEnabled":true,"minTtlSeconds":60,"staleFallbackEnabled":true,"staleFallbackSeconds":300,"negativeTtlEnabled":true,"negativeTtlSeconds":30},"providers":[{"id":"preset_alidns_dns","protocol":"PLAIN","server":"223.5.5.5:53","url":""}],"bootstrap":{"enabled":false,"ips":[]},"privacy":{"blockRecordTypes":[],"rebindingProtection":false},"dns64":{"enabled":false},"rateLimit":{"enabled":false,"rate":0,"burst":0,"ipv4Prefix":0,"ipv6Prefix":0,"exempt":[]}})");
}

TEST_CASE("dns documents escape quotes backslashes and controls like serde json") {
    auto input = tunnel_settings_default();
    input.selected_provider_id = "custom_1";
    input.user_providers_json = std::string(
        R"([{"id":"custom_1","name":"a\"b\\c\n\u0001中","protocol":"DOT","host":"h.example","port":853}])");
    input.privacy = PrivacyInput{{"a\"b"}, false};
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(config.document.find(
              "\"id\":\"custom_1\",\"protocol\":\"DOT\",\"server\":\"h.example:853\",\"url\":\"\"") !=
          std::string::npos);
    REQUIRE(config.providers.size() == 1);
    CHECK(config.providers[0].name == "a\"b\\c\n\x01中");
    CHECK(encode_user_providers(config.providers).find("a\\\"b\\\\c\\n\\u0001中") !=
          std::string::npos);
    CHECK(config.document.find("\"blockRecordTypes\":[\"a\\\"b\"]") != std::string::npos);
}

TEST_CASE("dns clamps and boundary values are stable") {
    auto input = tunnel_settings_default();
    input.cache.ttl_scale_percent = 9999;
    input.dynamic = DynamicInput{true, -5, 9999, -20};
    input.connection_rate_limit = ConnectionRateLimitInput{true, 5000, -5};
    const Value json =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    CHECK(diting::json::as_i64(diting::json::member(field(json, "cache"), "ttlScalePercent")) ==
          500);
    const Value& dynamic = field(json, "dynamicResponse");
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "requestThreshold")) == 2);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "windowSeconds")) == 300);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "nxDomainDurationSeconds")) == 60);
    const Value& connection = field(json, "connectionRateLimit");
    CHECK(diting::json::as_i64(diting::json::member(connection, "rate")) == 1000);
    CHECK(diting::json::as_i64(diting::json::member(connection, "burst")) == 10);
}

TEST_CASE("dns race selection keeps duplicates and skips missing ids") {
    auto input = tunnel_settings_default();
    input.mode_raw = "smart_prediction";
    input.smart_prediction_provider_ids = {
        "preset_dnspod_dns", "missing", "preset_dnspod_dns", "preset_cloudflare_doh"};
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    REQUIRE(config.providers.size() == 3);
    CHECK(config.providers[0].id == "preset_dnspod_dns");
    CHECK(config.providers[1].id == "preset_dnspod_dns");
    CHECK(config.providers[2].id == "preset_cloudflare_doh");
}

TEST_CASE("dns provider port wrapping and split address edge cases") {
    const std::string raw =
        R"([{"id":"big","name":"Big","protocol":"DOT","host":"h","port":4294967299}])";
    const auto providers = parse_user_providers(raw);
    REQUIRE(providers.size() == 1);
    CHECK(providers[0].port == 3);

    const std::string wrapped =
        R"([{"id":"neg","name":"Neg","protocol":"DOH","url":"https://x/q","port":4294967295}])";
    const auto negative = parse_user_providers(wrapped);
    REQUIRE(negative.size() == 1);
    CHECK(negative[0].port == -1);

    const std::string missing_port =
        R"([{"id":"def","name":"Def","protocol":"DOT","host":"h","port":9223372036854775808}])";
    const auto defaults = parse_user_providers(missing_port);
    REQUIRE(defaults.size() == 1);
    CHECK(defaults[0].port == 853);

    CHECK(split_address(Protocol::Plain, "::1") ==
          std::make_tuple(std::string(""), std::string(":"), 1));
    CHECK(split_address(Protocol::Dot, "[::1]:853") ==
          std::make_tuple(std::string(""), std::string("[::1]"), 853));
    CHECK(split_address(Protocol::Plain, "host:+53") ==
          std::make_tuple(std::string(""), std::string("host"), 53));
}

TEST_CASE("dns upstream validation handles ipv6 edge cases") {
    CHECK(validate_upstream("x", Protocol::Dot, "::", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "::1", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "::ffff:192.0.2.1", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "2001:db8::", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "1:2:3:4:5:6:7:8", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "1:2:3:4:5:6:7::", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "1:2:3:4:5:6:7:8:9", 853).error() ==
          UpstreamInvalid::Ipv6Invalid);
    CHECK(validate_upstream("x", Protocol::Dot, "1::2::3", 853).error() ==
          UpstreamInvalid::Ipv6Invalid);
    CHECK(validate_upstream("x", Protocol::Dot, "2001:db8::1%eth0", 853).error() ==
          UpstreamInvalid::Ipv6Invalid);
    CHECK(validate_upstream("x", Protocol::Dot, "::ffff:999.0.0.1", 853).error() ==
          UpstreamInvalid::Ipv6Invalid);
    CHECK(validate_upstream("x", Protocol::Doh, "https://[2001:db8::1]/q", 443).has_value());
    CHECK(validate_upstream("x", Protocol::Doh, "https://[2001:db8::1]:443/q", 443).has_value());
    CHECK(validate_upstream("x", Protocol::Doh, "https://[bad]/q", 443).error() ==
          UpstreamInvalid::DohInvalidUrl);
    CHECK(validate_upstream("x", Protocol::Doh, "https://", 443).error() ==
          UpstreamInvalid::DohInvalidUrl);
    CHECK(validate_upstream("x", Protocol::Doh, "https:///q", 443).error() ==
          UpstreamInvalid::DohInvalidUrl);
    CHECK(validate_upstream("x", Protocol::Doh, "https://a b/q", 443).error() ==
          UpstreamInvalid::DohInvalidUrl);
    CHECK(validate_upstream("x", Protocol::Doh, "https://u@host/q", 443).has_value());
    CHECK(validate_upstream("x", Protocol::Doh, "HTTPS://DNS.Example/q", 443).has_value());
}

TEST_CASE("dns ffi null input and zero length are empty views") {
    size_t out_len = 123;
    CHECK(diting_dns_config_core_tunnel(nullptr, 0, &out_len) == nullptr);
    CHECK(out_len == 0);
    const uint8_t marker = 0;
    out_len = 123;
    CHECK(diting_dns_config_core_providers(&marker, 0, &out_len) == nullptr);
    CHECK(out_len == 0);
}

TEST_CASE("dns ffi alloc and free tolerate null and zero") {
    CHECK(diting_dns_config_core_alloc(0) == nullptr);
    uint8_t* buffer = diting_dns_config_core_alloc(16);
    REQUIRE(buffer != nullptr);
    diting_dns_config_core_free(buffer, 16);
    diting_dns_config_core_free(nullptr, 0);
    CHECK(diting_dns_config_core_abi_version() == 4);
}
