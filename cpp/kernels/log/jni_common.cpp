#include "kernels/log/jni_common.hpp"

namespace diting::log::jni {

diting::HandleRegistry<Queue>& queue_registry() {
    static diting::HandleRegistry<Queue> registry;
    return registry;
}

diting::HandleRegistry<Stats>& stats_registry() {
    static diting::HandleRegistry<Stats> registry;
    return registry;
}

diting::HandleRegistry<Traffic>& traffic_registry() {
    static diting::HandleRegistry<Traffic> registry;
    return registry;
}

diting::HandleRegistry<Health>& health_registry() {
    static diting::HandleRegistry<Health> registry;
    return registry;
}

diting::HandleRegistry<Attr>& attr_registry() {
    static diting::HandleRegistry<Attr> registry;
    return registry;
}

diting::HandleRegistry<Session>& session_registry() {
    static diting::HandleRegistry<Session> registry;
    return registry;
}

diting::HandleRegistry<diting::LockedValue<Gate>>& gate_registry() {
    static diting::HandleRegistry<diting::LockedValue<Gate>> registry;
    return registry;
}

std::optional<std::vector<uint8_t>> read_bytes(JNIEnv* env, jbyteArray array) {
    if (env == nullptr || array == nullptr) {
        return std::nullopt;
    }
    const jsize length = env->GetArrayLength(array);
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return std::nullopt;
    }
    if (length < 0) {
        return std::nullopt;
    }
    std::vector<uint8_t> data(static_cast<size_t>(length));
    if (length > 0) {
        env->GetByteArrayRegion(array, 0, length, reinterpret_cast<jbyte*>(data.data()));
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return std::nullopt;
        }
    }
    return data;
}

std::optional<std::string> read_text(JNIEnv* env, jstring value) {
    return diting::jni::read_string(env, value);
}

std::string_view as_view(const std::vector<uint8_t>& bytes) noexcept {
    if (bytes.empty()) {
        return {};
    }
    return std::string_view(reinterpret_cast<const char*>(bytes.data()), bytes.size());
}

jbyteArray answer_bytes(JNIEnv* env, const std::optional<std::vector<uint8_t>>& value) {
    if (!value.has_value()) {
        return nullptr;
    }
    if (env == nullptr) {
        return nullptr;
    }
    return diting::jni::new_bytes(env, value->empty() ? nullptr : value->data(), value->size());
}

jbyteArray answer_bytes(JNIEnv* env, std::vector<uint8_t> value) {
    if (env == nullptr) {
        return nullptr;
    }
    return diting::jni::new_bytes(env, value.empty() ? nullptr : value.data(), value.size());
}

std::optional<LogMode> mode_from_tag(jint tag) noexcept {
    return diting::log::mode_from_tag(static_cast<int32_t>(tag));
}

}  // namespace diting::log::jni
