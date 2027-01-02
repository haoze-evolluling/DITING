#include "dns_config_test_support.hpp"

TEST_CASE("dns protocol storage round trip and rejects unknown") {
    CHECK(protocol_from_storage("dns") == Protocol::Plain);
    CHECK(protocol_from_storage("DOH") == Protocol::Doh);
    CHECK(protocol_from_storage("Dot") == Protocol::Dot);
    CHECK(!protocol_from_storage("QUIC").has_value());
    CHECK(storage_value(Protocol::Plain) == "DNS");
    CHECK(storage_value(Protocol::Doh) == "DOH");
    CHECK(storage_value(Protocol::Dot) == "DOT");
    CHECK(go_value(Protocol::Plain) == "PLAIN");
    CHECK(go_value(Protocol::Doh) == "DOH");
    CHECK(go_value(Protocol::Dot) == "DOT");
}

TEST_CASE("dns default ports are 53 and 853") {
    CHECK(default_port(Protocol::Plain) == 53);
    CHECK(default_port(Protocol::Doh) == 53);
    CHECK(default_port(Protocol::Dot) == 853);
}

TEST_CASE("dns block response falls back to nxdomain") {
    CHECK(block_response("nodata") == "NODATA");
    CHECK(block_response("refused") == "REFUSED");
    CHECK(block_response("zero_address") == "CUSTOM_IP");
    CHECK(block_response("nxdomain") == "NXDOMAIN");
    CHECK(block_response("") == "NXDOMAIN");
}

TEST_CASE("dns host port bracketing") {
    CHECK(join_host_port("1.1.1.1", 53) == "1.1.1.1:53");
    CHECK(join_host_port("::1", 853) == "[::1]:853");
    CHECK(join_host_port("[::1]", 853) == "[::1]:853");
    CHECK(server_host_port("1.1.1.1", 53) == "1.1.1.1:53");
    CHECK(server_host_port("2001:db8::1", 53) == "[2001:db8::1]:53");
    CHECK(server_host_port("[2001:db8::1]", 53) == "[2001:db8::1]:53");
}

TEST_CASE("dns brackets are stripped once from each side") {
    CHECK(strip_brackets("[::1]") == "::1");
    CHECK(strip_brackets("::1") == "::1");
    CHECK(strip_brackets("[::1") == "::1");
}

TEST_CASE("dns cache preset values are the stored contract") {
    CHECK(cache_preset_values(CachePreset::Conservative).mode == "follow_dns_ttl");
    CHECK(!cache_preset_values(CachePreset::Conservative).min_ttl_enabled);
    const auto high = cache_preset_values(CachePreset::HighHitRate);
    CHECK(high.max_ttl_seconds == 21600);
    CHECK(high.min_ttl_seconds == 120);
    CHECK(high.stale_fallback_seconds == 900);
}

TEST_CASE("dns server cache mode negative ttls") {
    CHECK(server_cache_document("conservative").second == 15);
    CHECK(server_cache_document("high_hit_rate").second == 60);
    CHECK(server_cache_document("nope").second == 30);
    CHECK(server_cache_document("high_hit_rate").first.max_ttl_seconds == 21600);
}

TEST_CASE("dns bootstrap blanks fall back to the address") {
    const auto rows = parse_custom_bootstrap(
        R"([{"id":"","name":"","ip":"9.9.9.9","enabled":true},
            {"id":"c1","name":"自建","ip":" 5.6.7.8 "},
            {"id":"off","name":"关","ip":"1.2.3.4","enabled":false}])");
    REQUIRE(rows.size() == 3);
    CHECK(rows[0].id == "custom_9.9.9.9");
    CHECK(rows[0].name == "9.9.9.9");
    CHECK(rows[0].enabled);
    CHECK(rows[1].ip == "5.6.7.8");
    CHECK(rows[1].enabled);
    CHECK(!rows[2].enabled);
}

TEST_CASE("dns bootstrap rows without an address or shape are dropped") {
    const auto rows = parse_custom_bootstrap(
        R"([{"id":"a","name":"A","ip":"   "},{"id":"b","name":"B"},1])");
    CHECK(rows.empty());
    CHECK(parse_custom_bootstrap(std::nullopt).empty());
    CHECK(parse_custom_bootstrap(std::string("")).empty());
    CHECK(parse_custom_bootstrap(std::string("{}")).empty());
}

TEST_CASE("dns bootstrap encode round trips the four fields") {
    const std::vector<BootstrapRow> rows = {
        BootstrapRow{"custom_9.9.9.9", "9.9.9.9", "9.9.9.9", false}};
    const std::string text = encode_custom_bootstrap(rows);
    CHECK(text ==
          R"([{"id":"custom_9.9.9.9","name":"9.9.9.9","ip":"9.9.9.9","enabled":false}])");
    const auto parsed = parse_custom_bootstrap(text);
    REQUIRE(parsed.size() == 1);
    CHECK(parsed[0].id == "custom_9.9.9.9");
    CHECK(parsed[0].name == "9.9.9.9");
    CHECK(parsed[0].ip == "9.9.9.9");
    CHECK(!parsed[0].enabled);
}

TEST_CASE("dns provider split address matches the editor") {
    CHECK(split_address(Protocol::Doh, " https://dns.example/query ") ==
          std::make_tuple(std::string("https://dns.example/query"), std::string(""), 853));
    CHECK(split_address(Protocol::Dot, "dot.example.com:8853") ==
          std::make_tuple(std::string(""), std::string("dot.example.com"), 8853));
    CHECK(split_address(Protocol::Plain, "dns.example.com") ==
          std::make_tuple(std::string(""), std::string("dns.example.com"), 53));
    CHECK(split_address(Protocol::Dot, "dot.example.com:abc") ==
          std::make_tuple(std::string(""), std::string("dot.example.com"), 853));
    CHECK(split_address(Protocol::Plain, ":53") ==
          std::make_tuple(std::string(""), std::string(":53"), 53));
}

TEST_CASE("dns provider parse drops rows 143 drops") {
    const std::string raw = "[" + record("a", "无 https", "DOH", "http://x", "", 0) + "," +
                            record("b", "端口越界", "DOT", "", "x", 70000) + "," +
                            record("c", "未知协议", "QUIC", "", "x", 0) + "," +
                            record("d", "可用", "DOT", "", "d.example", 853) + "]";
    const auto providers = parse_user_providers(raw);
    REQUIRE(providers.size() == 1);
    CHECK(providers[0].id == "d");
    CHECK(providers[0].host_port() == "d.example:853");
}

TEST_CASE("dns provider parse is defensive about shapes") {
    CHECK(parse_user_providers(std::nullopt).empty());
    CHECK(parse_user_providers(std::string("")).empty());
    CHECK(parse_user_providers(std::string("not json")).empty());
    CHECK(parse_user_providers(std::string("{}")).empty());
    CHECK(parse_user_providers(std::string("[1,2]")).empty());
    CHECK(parse_user_providers(
              std::string(R"([{"id":1,"name":"x","protocol":"DOT"}])"))
              .empty());
    CHECK(parse_user_providers(
              std::string(R"([{"id":"a","name":"","protocol":"DOT","host":"h","port":853}])"))
              .empty());
}

TEST_CASE("dns provider parse keeps a doh row with uppercase https") {
    const std::string raw = "[" + record("a", "DoH", "DOH", "HTTPS://x.test/q", "", 0) + "]";
    const auto providers = parse_user_providers(raw);
    REQUIRE(providers.size() == 1);
    CHECK(providers[0].address() == "HTTPS://x.test/q");
}

TEST_CASE("dns provider encode keeps the prefs field order and spelling") {
    const std::vector<Provider> providers = {make_provider(
        "user_1", "自建 DoH", Protocol::Doh, "https://dns.example/query", "", 853)};
    CHECK(encode_user_providers(providers) ==
          R"([{"id":"user_1","name":"自建 DoH","protocol":"DOH","url":"https://dns.example/query","host":"","port":853}])");
}

TEST_CASE("dns provider upsert appends and replaces in place") {
    const std::vector<Provider> existing = {
        make_provider("user_1", "旧名", Protocol::Dot, "", "old", 853),
        make_provider("user_2", "保留", Protocol::Plain, "", "1.1.1.1", 53),
    };
    const auto updated =
        upsert_user_provider(existing, "user_1", " 新名 ", Protocol::Dot, "new:853");
    REQUIRE(updated.size() == 2);
    CHECK(updated[0].name == "新名");
    CHECK(updated[0].host == "new");
    CHECK(updated[1].id == "user_2");

    const auto added =
        upsert_user_provider(existing, "user_3", "新增", Protocol::Doh, "https://x/q");
    REQUIRE(added.size() == 3);
    CHECK(added[2].id == "user_3");
    CHECK(added[2].url == "https://x/q");
}

TEST_CASE("dns upstream parse keeps only usable rows and defaults the protocol") {
    const std::string raw = R"([
        {"id":"custom_doh","name":"自定义 DoH","address":"https://dns.example/dns-query","port":443,"protocol":"DOH"},
        {"id":"custom_bad","name":"坏地址","address":"http://x","port":443,"protocol":"DOH"},
        {"id":"custom_udp","name":"自定义 UDP","address":"9.9.9.9","port":5353,"protocol":"DNS"},
        {"id":"custom_unknown","name":"未知协议","address":"9.9.9.9","port":53,"protocol":"QUIC"}
    ])";
    const auto upstreams = parse_custom_upstreams(raw);
    REQUIRE(upstreams.size() == 3);
    CHECK(upstreams[0].id == "custom_doh");
    CHECK(upstreams[1].id == "custom_udp");
    CHECK(upstreams[2].id == "custom_unknown");
    CHECK(upstreams[2].protocol == Protocol::Plain);
}

TEST_CASE("dns upstream parse is defensive about shapes") {
    CHECK(parse_custom_upstreams(std::nullopt).empty());
    CHECK(parse_custom_upstreams(std::string("")).empty());
    CHECK(parse_custom_upstreams(std::string("[1]")).empty());
    CHECK(parse_custom_upstreams(
              std::string(R"([{"id":"a","name":"n","address":"h","port":70000}])"))
              .empty());
}

TEST_CASE("dns upstream encode writes five fields without is custom") {
    const std::vector<ServerUpstream> upstreams = {
        make_upstream("custom_x", "X", Protocol::Dot, "dot.example", 853)};
    CHECK(encode_custom_upstreams(upstreams) ==
          R"([{"id":"custom_x","name":"X","protocol":"DOT","address":"dot.example","port":853}])");
}

TEST_CASE("dns upstream validation kinds") {
    CHECK(validate_upstream("", Protocol::Plain, "1.1.1.1", 53).error() ==
          UpstreamInvalid::NameRequired);
    CHECK(validate_upstream("x", Protocol::Plain, "  ", 53).error() ==
          UpstreamInvalid::AddressRequired);
    CHECK(validate_upstream("x", Protocol::Doh, "dns.example.com", 443).error() ==
          UpstreamInvalid::DohNeedsHttps);
    CHECK(validate_upstream("x", Protocol::Doh, "https://", 443).error() ==
          UpstreamInvalid::DohInvalidUrl);
    CHECK(validate_upstream("x", Protocol::Doh, "https://dns.example/q", 443).has_value());
    CHECK(validate_upstream("x", Protocol::Plain, "1.1.1.1", 0).error() ==
          UpstreamInvalid::PortRange);
    CHECK(validate_upstream("x", Protocol::Plain, "1.1.1.1", 70000).error() ==
          UpstreamInvalid::PortRange);
    CHECK(validate_upstream("x", Protocol::Dot, "dot.example.com", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "2001:db8::1", 853).has_value());
    CHECK(validate_upstream("x", Protocol::Dot, "not:hextet:here", 853).error() ==
          UpstreamInvalid::Ipv6Invalid);
}

TEST_CASE("dns upstream address normalization drops ipv6 brackets") {
    CHECK(normalize_address(Protocol::Plain, " [2001:db8::1] ") == "2001:db8::1");
    CHECK(normalize_address(Protocol::Doh, " https://x/q ") == "https://x/q");
}

TEST_CASE("dns upstream host port brackets a bare ipv6 address") {
    CHECK(make_upstream("u", "U", Protocol::Dot, "dot.example", 853).host_port() ==
          "dot.example:853");
    CHECK(make_upstream("u", "U", Protocol::Plain, "2001:db8::1", 53).host_port() ==
          "[2001:db8::1]:53");
}

TEST_CASE("dns tunnel default single mode picks the selected plain provider") {
    const auto config = build_tunnel(tunnel_settings_default(), preset_providers(),
                                     preset_bootstrap());
    CHECK(config.mode == "single");
    REQUIRE(config.providers.size() == 1);
    CHECK(config.providers[0].id == "preset_alidns_dns");
    const Value json = parse_document(config.document);
    CHECK(string_field(json, "mode") == "single");
    CHECK(string_field(json, "blockResponse") == "NXDOMAIN");
    const Value& providers = field(json, "providers");
    REQUIRE(providers.is_array());
    REQUIRE(providers.size() == 1);
    CHECK(string_field(providers[0], "id") == "preset_alidns_dns");
    CHECK(string_field(providers[0], "protocol") == "PLAIN");
    CHECK(string_field(providers[0], "server") == "223.5.5.5:53");
    CHECK(string_field(providers[0], "url") == "");
    const Value& cache = field(json, "cache");
    CHECK(diting::json::as_bool(diting::json::member(cache, "enabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(cache, "ttlScalePercent")) == 130);
    CHECK(diting::json::as_i64(diting::json::member(cache, "maxTtlSeconds")) == 86400);
    CHECK(diting::json::as_bool(diting::json::member(cache, "staleFallbackEnabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(cache, "staleFallbackSeconds")) == 300);
    CHECK(diting::json::as_bool(diting::json::member(cache, "negativeTtlEnabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(cache, "negativeTtlSeconds")) == 30);
    const Value& dynamic = field(json, "dynamicResponse");
    CHECK(diting::json::as_bool(diting::json::member(dynamic, "enabled")) == false);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "requestThreshold")) == 5);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "windowSeconds")) == 60);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "nxDomainDurationSeconds")) == 300);
}

TEST_CASE("dns tunnel doh provider has no server and keeps the url") {
    auto input = tunnel_settings_default();
    input.selected_provider_id = "preset_cloudflare_doh";
    const Value json =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    const Value& providers = field(json, "providers");
    REQUIRE(providers.size() == 1);
    CHECK(string_field(providers[0], "id") == "preset_cloudflare_doh");
    CHECK(string_field(providers[0], "protocol") == "DOH");
    CHECK(string_field(providers[0], "server") == "");
    CHECK(string_field(providers[0], "url") == "https://cloudflare-dns.com/dns-query");
}

TEST_CASE("dns tunnel race modes use their list and fall back below two") {
    auto input = tunnel_settings_default();
    input.mode_raw = "parallel_race";
    const auto raced = build_tunnel(input, preset_providers(), preset_bootstrap());
    REQUIRE(raced.providers.size() == 2);
    CHECK(raced.providers[0].id == "preset_alidns_dns");
    CHECK(raced.providers[1].id == "preset_dnspod_dns");
    CHECK(raced.mode == "parallel_race");

    input.parallel_race_provider_ids = {"preset_cloudflare_doh"};
    const auto single = build_tunnel(input, preset_providers(), preset_bootstrap());
    REQUIRE(single.providers.size() == 1);
    CHECK(single.providers[0].id == "preset_alidns_dns");
    CHECK(single.mode == "parallel_race");
}

TEST_CASE("dns tunnel unknown mode is single") {
    auto input = tunnel_settings_default();
    input.mode_raw = "turbo";
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(config.mode == "single");
    CHECK(config.providers.size() == 1);
}

TEST_CASE("dns tunnel custom providers join the catalog and win on a duplicate id") {
    auto input = tunnel_settings_default();
    input.user_providers_json = std::string(
        R"([{"id":"user_1","name":"自建 DoT","protocol":"DOT","url":"","host":"dot.example","port":853},
            {"id":"preset_alidns_dns","name":"覆盖","protocol":"DOT","url":"","host":"o.example","port":853}])");
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(config.providers[0].name == "覆盖");
    CHECK(config.providers[0].host_port() == "o.example:853");

    input.selected_provider_id = "user_1";
    const auto custom = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(custom.providers[0].id == "user_1");
}

TEST_CASE("dns tunnel unknown selected id falls back to the preset default") {
    auto input = tunnel_settings_default();
    input.selected_provider_id = "gone";
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(config.providers[0].id == "preset_alidns_dns");
}

TEST_CASE("dns tunnel bootstrap keeps only selected presets and enabled custom rows") {
    auto input = tunnel_settings_default();
    input.bootstrap_custom_json = std::string(
        R"([{"id":"","name":"","ip":"9.9.9.9","enabled":true},
            {"id":"off","name":"关","ip":"1.2.3.4","enabled":false},
            {"id":"c1","name":"自建","ip":"5.6.7.8"}])");
    const auto config = build_tunnel(input, preset_providers(), preset_bootstrap());
    REQUIRE(config.bootstrap.size() == 5);
    CHECK(config.bootstrap[0].ip == "223.5.5.5");
    CHECK(config.bootstrap[1].ip == "119.29.29.29");
    CHECK(config.bootstrap[2].ip == "180.184.1.1");
    CHECK(config.bootstrap[3].ip == "9.9.9.9");
    CHECK(config.bootstrap[4].ip == "5.6.7.8");
    CHECK(config.bootstrap[3].id == "custom_9.9.9.9");
    CHECK(config.bootstrap[3].name == "9.9.9.9");

    input.bootstrap_enabled = false;
    const auto disabled = build_tunnel(input, preset_providers(), preset_bootstrap());
    CHECK(disabled.bootstrap.empty());
    const Value json = parse_document(disabled.document);
    const Value& bootstrap = field(json, "bootstrap");
    CHECK(diting::json::as_bool(diting::json::member(bootstrap, "enabled")) == false);
    const Value& ips = field(bootstrap, "ips");
    REQUIRE(ips.is_array());
    CHECK(ips.empty());
}

TEST_CASE("dns tunnel clamps and block response are applied") {
    auto input = tunnel_settings_default();
    input.block_response_mode = "zero_address";
    input.cache.ttl_scale_percent = 1;
    input.dynamic = DynamicInput{true, 500, 1, 99999};
    const Value json =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    CHECK(string_field(json, "blockResponse") == "CUSTOM_IP");
    const Value& cache = field(json, "cache");
    CHECK(diting::json::as_i64(diting::json::member(cache, "ttlScalePercent")) == 10);
    CHECK(diting::json::as_i64(diting::json::member(cache, "maxTtlSeconds")) == 86400);
    CHECK(diting::json::as_i64(diting::json::member(cache, "staleFallbackSeconds")) == 300);
    CHECK(diting::json::as_i64(diting::json::member(cache, "negativeTtlSeconds")) == 30);
    const Value& dynamic = field(json, "dynamicResponse");
    CHECK(diting::json::as_bool(diting::json::member(dynamic, "enabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "requestThreshold")) == 100);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "windowSeconds")) == 10);
    CHECK(diting::json::as_i64(diting::json::member(dynamic, "nxDomainDurationSeconds")) == 3600);
}

TEST_CASE("dns server document defaults") {
    const auto config = build_server(server_settings_default(), preset_upstreams());
    REQUIRE(config.has_value());
    CHECK(config->port == 1053);
    CHECK(config->mode == "single");
    REQUIRE(config->providers.size() == 1);
    CHECK(config->providers[0].id == "preset_alidns_dns");
    const Value json = parse_document(config->document);
    CHECK(string_field(json, "mode") == "single");
    CHECK(string_field(json, "blockResponse") == "NXDOMAIN");
    const Value& bootstrap = field(json, "bootstrap");
    CHECK(diting::json::as_bool(diting::json::member(bootstrap, "enabled")) == false);
    CHECK(field(bootstrap, "ips").empty());
    const Value& providers = field(json, "providers");
    REQUIRE(providers.size() == 1);
    CHECK(string_field(providers[0], "id") == "preset_alidns_dns");
    CHECK(string_field(providers[0], "protocol") == "PLAIN");
    CHECK(string_field(providers[0], "server") == "223.5.5.5:53");
    CHECK(string_field(providers[0], "url") == "");
    const Value& cache = field(json, "cache");
    CHECK(diting::json::as_bool(diting::json::member(cache, "enabled")) == true);
    CHECK(string_field(cache, "mode") == "limit_max_ttl");
    CHECK(diting::json::as_bool(diting::json::member(cache, "minTtlEnabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(cache, "negativeTtlSeconds")) == 30);
}

TEST_CASE("dns server race mode uses the picked list in order") {
    auto input = server_settings_default();
    input.resolution_mode_raw = "primary_backup";
    input.primary_backup_provider_ids = {"preset_cloudflare_doh", "preset_alidns_dns"};
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    CHECK(config->mode == "primary_backup");
    REQUIRE(config->providers.size() == 2);
    CHECK(config->providers[0].id == "preset_cloudflare_doh");
    CHECK(config->providers[1].id == "preset_alidns_dns");
    const Value json = parse_document(config->document);
    CHECK(string_field(json, "mode") == "primary_backup");
    CHECK(field(json, "providers").size() == 2);
}

TEST_CASE("dns server race mode falls back to the selected upstream") {
    auto input = server_settings_default();
    input.resolution_mode_raw = "parallel_race";
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    CHECK(config->mode == "parallel_race");
    REQUIRE(config->providers.size() == 1);
    CHECK(config->providers[0].id == "preset_alidns_dns");
}

TEST_CASE("dns server document uses the selected custom doh and preset cache") {
    auto input = server_settings_default();
    input.selected_upstream_id = "custom_doh";
    input.cache_preset_raw = "conservative";
    input.custom_upstreams_json = std::string(
        R"([{"id":"custom_doh","name":"自定义 DoH","address":"https://dns.example/dns-query","port":443,"protocol":"DOH"},
            {"id":"custom_bad","name":"坏","address":"http://x","port":443,"protocol":"DOH"}])");
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    CHECK(config->providers[0].id == "custom_doh");
    const Value json = parse_document(config->document);
    const Value& providers = field(json, "providers");
    REQUIRE(providers.size() == 1);
    CHECK(string_field(providers[0], "id") == "custom_doh");
    CHECK(string_field(providers[0], "protocol") == "DOH");
    CHECK(string_field(providers[0], "server") == "");
    CHECK(string_field(providers[0], "url") == "https://dns.example/dns-query");
    const Value& cache = field(json, "cache");
    CHECK(string_field(cache, "mode") == "follow_dns_ttl");
    CHECK(diting::json::as_bool(diting::json::member(cache, "minTtlEnabled")) == false);
    CHECK(diting::json::as_i64(diting::json::member(cache, "negativeTtlSeconds")) == 15);
}

TEST_CASE("dns server falls back when the selected upstream is gone") {
    auto input = server_settings_default();
    input.selected_upstream_id = "custom_gone";
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    CHECK(config->providers[0].id == "preset_alidns_dns");
}

TEST_CASE("dns server without any catalog is rejected") {
    CHECK(!build_server(server_settings_default(), {}).has_value());
}

TEST_CASE("dns privacy settings reach the tunnel document") {
    auto input = tunnel_settings_default();
    input.privacy = PrivacyInput{{"HTTPS", "SVCB"}, true};
    const Value json =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    const Value& privacy = field(json, "privacy");
    const Value& types = field(privacy, "blockRecordTypes");
    REQUIRE(types.size() == 2);
    CHECK(types[0] == "HTTPS");
    CHECK(types[1] == "SVCB");
    CHECK(diting::json::as_bool(diting::json::member(privacy, "rebindingProtection")) == true);
}

TEST_CASE("dns privacy settings reach the server document") {
    auto input = server_settings_default();
    input.privacy = PrivacyInput{{"HTTPS"}, false};
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    const Value json = parse_document(config->document);
    const Value& privacy = field(json, "privacy");
    const Value& types = field(privacy, "blockRecordTypes");
    REQUIRE(types.size() == 1);
    CHECK(types[0] == "HTTPS");
    CHECK(diting::json::as_bool(diting::json::member(privacy, "rebindingProtection")) == false);
}

TEST_CASE("dns dns64 switch reaches the tunnel document") {
    auto input = tunnel_settings_default();
    input.dns64 = Dns64Input{true};
    const Value json =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    const Value& dns64 = field(json, "dns64");
    CHECK(diting::json::as_bool(diting::json::member(dns64, "enabled")) == true);
}

TEST_CASE("dns rate limit reaches the server document") {
    auto input = server_settings_default();
    input.rate_limit = RateLimitInput{true, 20, 40, 24, 56, {"192.168.0.1"}};
    const auto config = build_server(input, preset_upstreams());
    REQUIRE(config.has_value());
    const Value json = parse_document(config->document);
    const Value& rate_limit = field(json, "rateLimit");
    CHECK(diting::json::as_bool(diting::json::member(rate_limit, "enabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(rate_limit, "rate")) == 20);
    CHECK(diting::json::as_i64(diting::json::member(rate_limit, "burst")) == 40);
    const Value& exempt = field(rate_limit, "exempt");
    REQUIRE(exempt.size() == 1);
    CHECK(exempt[0] == "192.168.0.1");
}

TEST_CASE("dns connection rate limit reaches only the tunnel document") {
    auto input = tunnel_settings_default();
    input.connection_rate_limit = ConnectionRateLimitInput{true, 80, 160};
    const Value tunnel =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    const Value& connection = field(tunnel, "connectionRateLimit");
    CHECK(diting::json::as_bool(diting::json::member(connection, "enabled")) == true);
    CHECK(diting::json::as_i64(diting::json::member(connection, "rate")) == 80);
    CHECK(diting::json::as_i64(diting::json::member(connection, "burst")) == 160);
    CHECK(diting::json::member(tunnel, "rateLimit") == nullptr);

    const auto server = build_server(server_settings_default(), preset_upstreams());
    REQUIRE(server.has_value());
    const Value server_json = parse_document(server->document);
    CHECK(diting::json::member(server_json, "connectionRateLimit") == nullptr);
    CHECK(diting::json::member(server_json, "rateLimit") != nullptr);
}

TEST_CASE("dns connection rate limit clamps its bounds") {
    auto input = tunnel_settings_default();
    input.connection_rate_limit = ConnectionRateLimitInput{true, 1, 99999};
    const Value json =
        parse_document(build_tunnel(input, preset_providers(), preset_bootstrap()).document);
    const Value& connection = field(json, "connectionRateLimit");
    CHECK(diting::json::as_i64(diting::json::member(connection, "rate")) == 5);
    CHECK(diting::json::as_i64(diting::json::member(connection, "burst")) == 2000);
}

