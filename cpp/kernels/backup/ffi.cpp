#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>

#include "common/export.hpp"
#include "common/ffi_abi.hpp"
#include "kernels/backup/exporter.hpp"
#include "kernels/backup/importer.hpp"

namespace {

constexpr uint32_t kAbiVersion = 2;
constexpr char kMagic[4] = {'D', 'B', 'K', '1'};

template <typename Handler>
std::optional<std::string> call(const uint8_t* text, size_t len, Handler&& handler) {
    const auto request = diting::ffi::parse_request(text, len);
    if (!request.has_value()) {
        return std::nullopt;
    }
    return diting::ffi::make_payload(kMagic, kAbiVersion, handler(*request));
}

}  // namespace

extern "C" {

DITING_EXPORT uint32_t diting_backup_core_abi_version() {
    return kAbiVersion;
}

DITING_EXPORT uint8_t* diting_backup_core_alloc(size_t size) {
    return diting::ffi::alloc_bytes(size);
}

DITING_EXPORT void diting_backup_core_free(uint8_t* pointer, size_t size) {
    diting::ffi::free_bytes(pointer, size);
}

DITING_EXPORT uint8_t* diting_backup_core_export(const uint8_t* text, size_t len,
                                                 size_t* out_len) noexcept {
    try {
        return diting::ffi::respond(
            call(text, len, [](const diting::json::Value& request) {
                return diting::backup::exporter::run(request);
            }),
            out_len);
    } catch (...) {
        if (out_len != nullptr) {
            *out_len = 0;
        }
        return nullptr;
    }
}

DITING_EXPORT uint8_t* diting_backup_core_import(const uint8_t* text, size_t len,
                                                 size_t* out_len) noexcept {
    try {
        return diting::ffi::respond(
            call(text, len, [](const diting::json::Value& request) {
                return diting::backup::importer::run(request);
            }),
            out_len);
    } catch (...) {
        if (out_len != nullptr) {
            *out_len = 0;
        }
        return nullptr;
    }
}

}  // extern "C"
