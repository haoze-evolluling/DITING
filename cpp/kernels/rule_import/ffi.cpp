#include <cstddef>
#include <cstdint>
#include <exception>
#include <string>
#include <string_view>

#include "common/ffi_abi.hpp"
#include "common/json.hpp"
#include "kernels/rule_import/import.hpp"
#include "kernels/rule_import/serde_json.hpp"

namespace {

constexpr uint32_t kAbiVersion = 1;
const char kMagic[4] = {'D', 'R', 'I', '1'};

}  // namespace

extern "C" uint32_t diting_rule_import_core_abi_version() { return kAbiVersion; }

extern "C" uint8_t* diting_rule_import_core_alloc(size_t size) {
    try {
        return diting::ffi::alloc_bytes(size);
    } catch (...) {
        return nullptr;
    }
}

extern "C" void diting_rule_import_core_free(uint8_t* pointer, size_t size) {
    diting::ffi::free_bytes(pointer, size);
}

extern "C" uint8_t* diting_rule_import_core_call(const uint8_t* text, size_t len,
                                                 size_t* out_len) {
    try {
        std::string_view input;
        if (text != nullptr && len > 0) {
            input = std::string_view(reinterpret_cast<const char*>(text), len);
        }
        std::string parse_error;
        auto request = diting::rule_import::parse_serde_json(input, parse_error);
        diting::json::Value answer = diting::json::Value::object();
        if (!request.has_value()) {
            answer["error"] = parse_error;
        } else {
            try {
                answer = diting::rule_import::run(*request);
            } catch (const diting::rule_import::ImportError& error) {
                answer = diting::json::Value::object();
                answer["error"] = error.what();
            }
        }
        const std::string payload =
            diting::ffi::make_payload(kMagic, kAbiVersion, answer);
        return diting::ffi::respond(payload, out_len);
    } catch (...) {
        if (out_len == nullptr) {
            return nullptr;
        }
        try {
            diting::json::Value answer = diting::json::Value::object();
            answer["error"] = "rule import panicked";
            const std::string payload =
                diting::ffi::make_payload(kMagic, kAbiVersion, answer);
            return diting::ffi::respond(payload, out_len);
        } catch (...) {
            *out_len = 0;
            return nullptr;
        }
    }
}
