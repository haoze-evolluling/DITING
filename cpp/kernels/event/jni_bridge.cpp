#include <jni.h>

#include <chrono>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "common/jni_util.hpp"
#include "kernels/event/event.hpp"

namespace {

int64_t now_ms() {
    const auto elapsed = std::chrono::system_clock::now().time_since_epoch();
    const auto millis =
        std::chrono::duration_cast<std::chrono::milliseconds>(elapsed).count();
    if (millis < 0) {
        return 0;
    }
    return static_cast<int64_t>(millis);
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_com_haoze_diting_automation_EventNative_buildStateChanged(
    JNIEnv* env, jobject /*thiz*/, jstring work_mode, jboolean running, jboolean reclaiming,
    jboolean persisted, jlong started_at, jlong paused_until, jstring error) {
    try {
        const auto work_mode_text = diting::jni::read_string(env, work_mode);
        if (!work_mode_text.has_value()) {
            return nullptr;
        }
        const auto error_text = diting::jni::read_string(env, error);
        std::optional<std::string_view> error_view;
        if (error_text.has_value() && !error_text->empty()) {
            error_view = std::string_view(*error_text);
        }
        const auto document = diting::event::state_changed(
            *work_mode_text, running != JNI_FALSE, reclaiming != JNI_FALSE,
            persisted != JNI_FALSE, static_cast<int64_t>(started_at),
            static_cast<int64_t>(paused_until), error_view, now_ms());
        return diting::jni::new_string(env, diting::json::dump(document));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_automation_EventNative_schemaVersion(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return diting::jni::new_string(env, std::string(diting::event::kSchemaVersion));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
