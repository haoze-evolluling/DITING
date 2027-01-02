#include <doctest/doctest.h>

#include <sqlite3.h>

#include <cstdint>
#include <filesystem>
#include <functional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/rule_import/fs_io.hpp"
#include "kernels/rule_import/import.hpp"
#include "kernels/rule_import/serde_json.hpp"

namespace json = diting::json;
using namespace diting::rule_import;

extern "C" {
uint32_t diting_rule_import_core_abi_version();
uint8_t* diting_rule_import_core_alloc(size_t size);
void diting_rule_import_core_free(uint8_t* pointer, size_t size);
uint8_t* diting_rule_import_core_call(const uint8_t* text, size_t len, size_t* out_len);
}

namespace {

const char* const kSchema = R"SQL(
CREATE TABLE `block_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `groupName` TEXT, `important` INTEGER NOT NULL, `appScope` TEXT, `appInverted` INTEGER NOT NULL, `isWildcard` INTEGER NOT NULL, `denyallow` TEXT, `isRegex` INTEGER NOT NULL, `dnsType` TEXT);
CREATE TABLE `block_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `block_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE );
CREATE TABLE `allow_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `groupName` TEXT, `appScope` TEXT, `appInverted` INTEGER NOT NULL, `isWildcard` INTEGER NOT NULL, `important` INTEGER NOT NULL, `denyallow` TEXT, `isRegex` INTEGER NOT NULL, `dnsType` TEXT);
CREATE TABLE `allow_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `allow_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE );
CREATE TABLE `rewrite_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `targetType` TEXT NOT NULL, `targetValue` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL);
CREATE TABLE `rewrite_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `rewrite_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE );
CREATE TABLE `go_url_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `kind` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL);
CREATE TABLE `go_url_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`), FOREIGN KEY(`ruleId`) REFERENCES `go_url_rule`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE );
CREATE TABLE `cosmetic_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `domain` TEXT NOT NULL, `selector` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `isException` INTEGER NOT NULL);
CREATE TABLE `cosmetic_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`));
CREATE TABLE `scriptlet_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `domain` TEXT NOT NULL, `name` TEXT NOT NULL, `argsJson` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `isException` INTEGER NOT NULL);
CREATE TABLE `scriptlet_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`));
CREATE TABLE `remove_param_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `pattern` TEXT NOT NULL, `param` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL);
CREATE TABLE `remove_param_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`));
CREATE TABLE `ip_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `cidr` TEXT NOT NULL, `rawLine` TEXT NOT NULL, `addedAt` INTEGER NOT NULL, `enabled` INTEGER NOT NULL, `isAllow` INTEGER NOT NULL);
CREATE TABLE `ip_rule_source` (`ruleId` INTEGER NOT NULL, `source` TEXT NOT NULL, `enabled` INTEGER NOT NULL, PRIMARY KEY(`ruleId`, `source`));
CREATE TABLE `subscription` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `url` TEXT NOT NULL, `name` TEXT NOT NULL, `sourceType` TEXT NOT NULL, `kind` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `ruleCount` INTEGER NOT NULL, `lastUpdated` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, `importState` TEXT NOT NULL, `importError` TEXT, `httpEtag` TEXT, `httpLastModified` TEXT, `ruleSetHash` TEXT, `lastAttemptAt` INTEGER NOT NULL, `consecutiveFailureCount` INTEGER NOT NULL, `mirrorTemplate` TEXT, `mirrorFallback` INTEGER NOT NULL, `groupId` INTEGER);
)SQL";

struct TempDb {
    std::filesystem::path path;
    explicit TempDb(const char* tag) {
        const auto dir = std::filesystem::temp_directory_path();
        path = dir / (std::string("diting_rule_import_") + tag + "_" +
                      std::to_string(static_cast<unsigned long long>(
                          std::hash<std::string>{}(dir.string() + tag))) +
                      ".db");
        std::error_code ec;
        std::filesystem::remove(path, ec);
    }
    ~TempDb() {
        std::error_code ec;
        std::filesystem::remove(path, ec);
        std::filesystem::remove(path.string() + "-wal", ec);
        std::filesystem::remove(path.string() + "-shm", ec);
    }
};

void create_schema(const std::filesystem::path& path) {
    sqlite3* db = nullptr;
    REQUIRE(sqlite3_open(path.string().c_str(), &db) == SQLITE_OK);
    REQUIRE(sqlite3_exec(db, kSchema, nullptr, nullptr, nullptr) == SQLITE_OK);
    REQUIRE(sqlite3_exec(db, "INSERT INTO subscription (id, url, name, sourceType, kind, enabled, "
                             "ruleCount, lastUpdated, addedAt, importState, lastAttemptAt, "
                             "consecutiveFailureCount, mirrorFallback) VALUES (7, 'u', 'n', 's', "
                             "'domain', 1, 0, 0, 0, 'pending', 0, 0, 0);",
                         nullptr, nullptr, nullptr) == SQLITE_OK);
    sqlite3_close(db);
}

int64_t scalar(const std::filesystem::path& path, const char* sql) {
    sqlite3* db = nullptr;
    REQUIRE(sqlite3_open(path.string().c_str(), &db) == SQLITE_OK);
    sqlite3_stmt* stmt = nullptr;
    REQUIRE(sqlite3_prepare_v2(db, sql, -1, &stmt, nullptr) == SQLITE_OK);
    REQUIRE(sqlite3_step(stmt) == SQLITE_ROW);
    const int64_t value = sqlite3_column_int64(stmt, 0);
    sqlite3_finalize(stmt);
    sqlite3_close(db);
    return value;
}

json::Value request_for(const TempDb& db) {
    json::Value request = json::Value::object();
    request["dbPath"] = db.path.string();
    request["text"] = "||ads.example.com^\n@@||safe.example.com^\nexample.com##.ad\n";
    request["source"] = "sub_7";
    request["staging"] = "staging_7";
    request["kind"] = "domain";
    request["enabled"] = true;
    request["subscriptionId"] = 7;
    request["chunkLines"] = 2;
    request["chunkSize"] = 1;
    request["nowMs"] = 123456;
    return request;
}

}  // namespace

TEST_CASE("rule import: missing request fields") {
    CHECK_THROWS_WITH_AS(run(json::Value::object()), "missing dbPath", ImportError);
    json::Value request = json::Value::object();
    request["dbPath"] = "x";
    CHECK_THROWS_WITH_AS(run(request), "missing text", ImportError);
    request["text"] = "t";
    CHECK_THROWS_WITH_AS(run(request), "missing source", ImportError);
    request["source"] = "s";
    CHECK_THROWS_WITH_AS(run(request), "missing staging", ImportError);
}

TEST_CASE("rule import: imports rules and updates subscription") {
    TempDb db("import");
    create_schema(db.path);
    const json::Value request = request_for(db);
    const json::Value answer = run(request);
    CHECK(answer["unchanged"] == false);
    CHECK(answer["deleted"] == false);
    CHECK(answer["hash"].is_string());
    CHECK(answer["hash"].get<std::string>().size() == 8);
    CHECK(answer["counts"]["block"].get<int64_t>() == 1);
    CHECK(answer["counts"]["allow"].get<int64_t>() == 1);
    CHECK(answer["counts"]["cosmetic"].get<int64_t>() == 1);
    CHECK(answer["parsed"]["duplicate"].get<int64_t>() == 0);
    CHECK(answer["versionSkipped"] == false);
    CHECK(answer["versionRules"].size() == 3);
    CHECK(scalar(db.path, "SELECT COUNT(*) FROM block_rule") == 1);
    CHECK(scalar(db.path, "SELECT COUNT(*) FROM allow_rule") == 1);
    CHECK(scalar(db.path, "SELECT COUNT(*) FROM cosmetic_rule") == 1);
    CHECK(scalar(db.path, "SELECT ruleCount FROM subscription WHERE id = 7") == 3);
    CHECK(scalar(db.path, "SELECT lastUpdated FROM subscription WHERE id = 7") == 123456);
    CHECK(scalar(db.path, "SELECT consecutiveFailureCount FROM subscription WHERE id = 7") == 0);
    CHECK(scalar(db.path, "SELECT COUNT(*) FROM subscription WHERE importState = 'ready' AND "
                          "importError IS NULL AND ruleSetHash IS NOT NULL") == 1);

    json::Value unchanged = request_for(db);
    unchanged["knownHash"] = answer["hash"];
    unchanged["dbPath"] = (db.path.parent_path() / "does-not-exist.db").string();
    const json::Value cached = run(unchanged);
    CHECK(cached["unchanged"] == true);
    CHECK(cached["deleted"] == false);
    CHECK(cached["versionRules"].empty());
    CHECK(cached["counts"].empty());
}

TEST_CASE("rule import: missing subscription rolls back cleanup") {
    TempDb db("deleted");
    create_schema(db.path);
    json::Value request = request_for(db);
    request["subscriptionId"] = 99;
    const json::Value answer = run(request);
    CHECK(answer["deleted"] == true);
    CHECK(answer["unchanged"] == false);
    CHECK(scalar(db.path, "SELECT COUNT(*) FROM block_rule") == 0);
    CHECK(scalar(db.path, "SELECT COUNT(*) FROM block_rule_source") == 0);
}

TEST_CASE("rule import: C ABI wraps DRI1 payload") {
    CHECK(diting_rule_import_core_abi_version() == 1);
    uint8_t* allocated = diting_rule_import_core_alloc(4);
    REQUIRE(allocated != nullptr);
    diting_rule_import_core_free(allocated, 4);
    size_t length = 0;
    uint8_t* pointer = diting_rule_import_core_call(nullptr, 0, &length);
    REQUIRE(pointer != nullptr);
    REQUIRE(length >= 8);
    const std::string raw(reinterpret_cast<const char*>(pointer), length);
    diting_rule_import_core_free(pointer, length);
    CHECK(raw.substr(0, 8) == std::string("DRI1\x01\x00\x00\x00", 8));
    auto parsed = json::parse(std::string_view(raw).substr(8));
    REQUIRE(parsed.has_value());
    CHECK((*parsed)["error"] == "EOF while parsing a value at line 1 column 0");
}

TEST_CASE("rule import: run_request reads document and writes result") {
    TempDb db("request");
    create_schema(db.path);
    const auto dir = db.path.parent_path();
    const auto doc = dir / "diting_rule_import_doc.txt";
    const auto result = dir / "diting_rule_import_result.json";
    std::string io_error;
    REQUIRE(write_file_bytes(doc.string(), "||doc.example.com^\n", io_error));
    json::Value request = request_for(db);
    request.erase("text");
    request["documentPath"] = doc.string();
    request["resultPath"] = result.string();
    const json::Value answer = run_request(json::dump(request));
    CHECK(answer["ok"] == true);
    std::string read_error;
    auto written = read_file_to_string(result.string(), read_error);
    REQUIRE(written.has_value());
    auto parsed = json::parse(*written);
    REQUIRE(parsed.has_value());
    CHECK((*parsed)["counts"]["block"].get<int64_t>() == 1);
    std::error_code ec;
    std::filesystem::remove(doc, ec);
    std::filesystem::remove(result, ec);
}
