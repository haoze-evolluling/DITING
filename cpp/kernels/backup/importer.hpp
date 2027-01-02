#pragma once

#include <cstdint>
#include <expected>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "kernels/backup/groups.hpp"

namespace diting::backup {

struct Plan {
    json::Value writes = json::Value::array();
    json::Value ops = json::Value::array();

    void write(std::string_view field, json::Value value);
    void op(json::Value value);
};

struct Outcome {
    Group group = Group::System;
    uint64_t added = 0;
    uint64_t skipped = 0;
    uint64_t updated = 0;
    std::optional<const char*> error;

    static Outcome make(Group group) {
        Outcome outcome;
        outcome.group = group;
        return outcome;
    }

    static Outcome failed(Group group, const char* reason) {
        Outcome outcome = make(group);
        outcome.error = reason;
        return outcome;
    }

    json::Value to_value() const;
};

std::vector<std::string> string_set(const json::Value& value);
std::vector<std::string> union_strings(const std::vector<std::string>& local,
                                       const std::vector<std::string>& incoming);
std::vector<std::string> strings(const json::Value& value);
std::optional<std::string> text_field(const json::Value& value, std::string_view key);

namespace importer {

json::Value run(const json::Value& input);

}  // namespace importer

}  // namespace diting::backup
