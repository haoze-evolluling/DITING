#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>

#include "common/export.hpp"
#include "common/ffi_abi.hpp"
#include "kernels/outbound_proxy/outbound_proxy.hpp"

namespace {

constexpr uint32_t kAbiVersion = 1;
constexpr char kMagic[4] = {'D', 'O', 'P', '1'};

}  // namespace

extern "C" {

DITING_EXPORT uint32_t diting_outbound_proxy_core_abi_version() {
    return kAbiVersion;
}

DITING_EXPORT uint8_t* diting_outbound_proxy_core_alloc(size_t size) {
    return diting::ffi::alloc_bytes(size);
}

DITING_EXPORT void diting_outbound_proxy_core_free(uint8_t* pointer, size_t size) {
    diting::ffi::free_bytes(pointer, size);
}

DITING_EXPORT uint8_t* diting_outbound_proxy_core_call(const uint8_t* text, size_t len,
                                                       size_t* out_len) noexcept {
    try {
        const auto request = diting::ffi::parse_request(text, len);
        std::optional<std::string> payload;
        if (request.has_value()) {
            const auto answer = diting::outbound_proxy::handle_operation(*request);
            if (answer.has_value()) {
                payload = diting::ffi::make_payload(kMagic, kAbiVersion, *answer);
            }
        }
        return diting::ffi::respond(std::move(payload), out_len);
    } catch (...) {
        if (out_len != nullptr) {
            *out_len = 0;
        }
        return nullptr;
    }
}

}  // extern "C"
