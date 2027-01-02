#include <jni.h>

#include <cstdint>
#include <optional>
#include <vector>

#include "kernels/log/jni_common.hpp"

using diting::log::jni::answer_bytes;
using diting::log::jni::as_view;
using diting::log::jni::free_handle;
using diting::log::jni::gate_registry;
using diting::log::jni::read_bytes;
using diting::log::jni::resolve_handle;
using diting::log::jni::session_registry;

namespace {

diting::log::Level level_or_default(jint tag) noexcept {
    if (tag < 0 || tag > 255) {
        return diting::log::Level::Info;
    }
    const auto level = diting::log::level_from_tag(static_cast<uint8_t>(tag));
    return level.value_or(diting::log::Level::Info);
}

}  // namespace

extern "C" {

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_storeIndex(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(env, diting::log::api::store_index(as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_storeDocument(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(env, diting::log::api::store_document(as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_capturePlan(
    JNIEnv* env, jobject /*thiz*/, jint pid, jint uid, jint detailed) {
    try {
        return answer_bytes(env, diting::log::api::capture_plan(
                                     static_cast<int32_t>(pid), static_cast<int32_t>(uid),
                                     detailed != 0));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_captureSessionNew(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return static_cast<jlong>(session_registry().emplace());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_captureSessionFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(session_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_captureLine(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto session = resolve_handle(session_registry(), handle);
        if (!session) return nullptr;
        return answer_bytes(env, diting::log::api::capture_line(*session, as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_mirrorLayout(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return answer_bytes(env, diting::log::api::mirror_layout());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_mirrorRows(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(env, diting::log::api::mirror_rows(as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_runtimeEventNew(
    JNIEnv* env, jobject /*thiz*/, jint min_level_tag, jlong dedup_window_ms) {
    try {
        const diting::log::Level level = level_or_default(min_level_tag);
        return static_cast<jlong>(
            gate_registry().emplace(diting::log::Gate(level, static_cast<int64_t>(dedup_window_ms))));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_runtimeEventFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(gate_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_runtimeEventSetLevel(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jint min_level_tag) {
    try {
        const auto gate = resolve_handle(gate_registry(), handle);
        if (!gate) return;
        const diting::log::Level level = level_or_default(min_level_tag);
        gate->with_lock([level](diting::log::Gate& inner) { inner.set_min_level(level); });
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_runtimeEventLine(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto gate = resolve_handle(gate_registry(), handle);
        if (!gate) return nullptr;
        const auto answer = gate->with_lock([&bytes, now_ms](diting::log::Gate& inner) {
            return diting::log::api::runtime_event_line(inner, as_view(*bytes),
                                                        static_cast<int64_t>(now_ms));
        });
        return answer_bytes(env, answer);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
