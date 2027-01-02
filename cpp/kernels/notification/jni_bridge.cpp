#include <jni.h>

#include <cstdint>
#include <string>
#include <vector>

#include "common/jni_util.hpp"
#include "kernels/notification/notification.hpp"

namespace {

std::string join_items(const std::vector<std::string>& items) {
    std::string out;
    for (size_t index = 0; index < items.size(); ++index) {
        if (index > 0) {
            out.push_back('\n');
        }
        out.append(items[index]);
    }
    return out;
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_com_haoze_diting_platform_NotificationNative_statsItems(
    JNIEnv* env, jobject /*thiz*/, jstring raw, jboolean has_raw, jboolean legacy_speed) {
    try {
        const auto raw_text = diting::jni::read_string(env, raw);
        if (!raw_text.has_value()) {
            return nullptr;
        }
        const auto items = diting::notification::stats_items(
            *raw_text, has_raw != JNI_FALSE, legacy_speed != JNI_FALSE);
        return diting::jni::new_string(env, join_items(items));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_platform_NotificationNative_runningText(
    JNIEnv* env, jobject /*thiz*/, jstring custom, jstring mode_default, jstring fallback) {
    try {
        const auto custom_text = diting::jni::read_string(env, custom);
        const auto mode_text = diting::jni::read_string(env, mode_default);
        const auto fallback_text = diting::jni::read_string(env, fallback);
        if (!custom_text.has_value() || !mode_text.has_value() || !fallback_text.has_value()) {
            return nullptr;
        }
        return diting::jni::new_string(
            env, diting::notification::running_text(*custom_text, *mode_text, *fallback_text));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_platform_NotificationNative_compose(
    JNIEnv* env, jobject /*thiz*/, jstring items, jstring labels_json, jlong total, jlong passed,
    jlong filtered, jlong failed, jlong cached, jlong rewritten, jboolean with_speed, jlong tx_bps,
    jlong rx_bps) {
    try {
        const auto items_text = diting::jni::read_string(env, items);
        const auto labels_text = diting::jni::read_string(env, labels_json);
        if (!items_text.has_value() || !labels_text.has_value()) {
            return nullptr;
        }
        const diting::notification::Stats stats{
            static_cast<int64_t>(total),     static_cast<int64_t>(passed),
            static_cast<int64_t>(filtered),  static_cast<int64_t>(failed),
            static_cast<int64_t>(cached),    static_cast<int64_t>(rewritten),
        };
        const auto line = diting::notification::compose(
            *items_text, *labels_text, stats, with_speed != JNI_FALSE,
            static_cast<int64_t>(tx_bps), static_cast<int64_t>(rx_bps));
        if (!line.has_value()) {
            return nullptr;
        }
        return diting::jni::new_string(env, *line);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
