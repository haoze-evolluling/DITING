#include "kernels/rule_store/probe.hpp"

namespace diting::rule_store {

const json::Value* get(const json::Value& value, std::string_view key) {
    if (!value.is_object()) {
        return nullptr;
    }
    return json::member(value, key);
}

std::optional<std::string> text(const json::Value& value, std::string_view key) {
    const auto found = text_ref(value, key);
    if (!found.has_value()) {
        return std::nullopt;
    }
    return std::string(*found);
}

std::optional<std::string_view> text_ref(const json::Value& value, std::string_view key) {
    return json::as_str(get(value, key));
}

std::optional<bool> flag(const json::Value& value, std::string_view key) {
    const json::Value* field = get(value, key);
    if (field == nullptr) {
        return std::nullopt;
    }
    if (field->is_boolean()) {
        return field->get<bool>();
    }
    if (field->is_number()) {
        const auto number = json::as_i64(*field);
        if (number.has_value()) {
            return *number != 0;
        }
    }
    return std::nullopt;
}

std::optional<int64_t> integer(const json::Value& value, std::string_view key) {
    const json::Value* field = get(value, key);
    if (field == nullptr) {
        return std::nullopt;
    }
    return json::as_i64(*field);
}

const json::Value* list(const json::Value& value, std::string_view key) {
    const json::Value* field = get(value, key);
    if (field == nullptr || !field->is_array()) {
        return nullptr;
    }
    return field;
}

}  // namespace diting::rule_store
