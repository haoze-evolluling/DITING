#pragma once

#include <jni.h>

#include <cstdint>
#include <memory>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/handle_registry.hpp"
#include "common/jni_util.hpp"
#include "kernels/log/api.hpp"

namespace diting::log::jni {

diting::HandleRegistry<Queue>& queue_registry();
diting::HandleRegistry<Stats>& stats_registry();
diting::HandleRegistry<Traffic>& traffic_registry();
diting::HandleRegistry<Health>& health_registry();
diting::HandleRegistry<Attr>& attr_registry();
diting::HandleRegistry<Session>& session_registry();
diting::HandleRegistry<diting::LockedValue<Gate>>& gate_registry();

template <typename T>
std::shared_ptr<T> resolve_handle(diting::HandleRegistry<T>& registry, jlong handle) {
    const auto parsed = diting::handle_from_signed<T>(handle);
    if (!parsed.has_value()) {
        return nullptr;
    }
    return registry.get(*parsed);
}

template <typename T>
void free_handle(diting::HandleRegistry<T>& registry, jlong handle) noexcept {
    try {
        const auto parsed = diting::handle_from_signed<T>(handle);
        if (parsed.has_value()) {
            auto removed = registry.remove(*parsed);
            (void)removed;
        }
    } catch (...) {
    }
}

std::optional<std::vector<uint8_t>> read_bytes(JNIEnv* env, jbyteArray array);
std::optional<std::string> read_text(JNIEnv* env, jstring value);
std::string_view as_view(const std::vector<uint8_t>& bytes) noexcept;
jbyteArray answer_bytes(JNIEnv* env, const std::optional<std::vector<uint8_t>>& value);
jbyteArray answer_bytes(JNIEnv* env, std::vector<uint8_t> value);
std::optional<LogMode> mode_from_tag(jint tag) noexcept;

}  // namespace diting::log::jni
