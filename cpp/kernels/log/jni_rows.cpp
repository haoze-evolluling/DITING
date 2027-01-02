#include <jni.h>

#include <cstdint>
#include <optional>
#include <string_view>
#include <vector>

#include "kernels/log/jni_common.hpp"

using diting::log::jni::answer_bytes;
using diting::log::jni::as_view;
using diting::log::jni::mode_from_tag;
using diting::log::jni::queue_registry;
using diting::log::jni::read_bytes;
using diting::log::jni::resolve_handle;
using diting::log::jni::stats_registry;

extern "C" {

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_dnsBatch(
    JNIEnv* env, jobject /*thiz*/, jlong stats, jint mode_tag, jbyteArray packed, jlong now_ms) {
    try {
        const auto mode = mode_from_tag(mode_tag);
        if (!mode.has_value()) return nullptr;
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto stats_handle = resolve_handle(stats_registry(), stats);
        if (!stats_handle) return nullptr;
        return answer_bytes(env, diting::log::api::dns_batch(*stats_handle, *mode, as_view(*bytes),
                                                              static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_dnsBatchSubmit(
    JNIEnv* env, jobject /*thiz*/, jlong stats, jlong queue, jint mode_tag, jbyteArray packed,
    jlong now_ms) {
    try {
        const auto mode = mode_from_tag(mode_tag);
        if (!mode.has_value()) return nullptr;
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto stats_handle = resolve_handle(stats_registry(), stats);
        if (!stats_handle) return nullptr;
        const auto queue_handle = resolve_handle(queue_registry(), queue);
        if (!queue_handle) return nullptr;
        return answer_bytes(env, diting::log::api::dns_batch_submit(
                                     *stats_handle, *queue_handle, *mode, as_view(*bytes),
                                     static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_httpEvent(
    JNIEnv* env, jobject /*thiz*/, jlong stats, jint mode_tag, jbyteArray packed, jlong now_ms) {
    try {
        const auto mode = mode_from_tag(mode_tag);
        if (!mode.has_value()) return nullptr;
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto stats_handle = resolve_handle(stats_registry(), stats);
        if (!stats_handle) return nullptr;
        return answer_bytes(env, diting::log::api::http_event(*stats_handle, *mode, as_view(*bytes),
                                                               static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_httpEvents(
    JNIEnv* env, jobject /*thiz*/, jlong stats, jlong queue, jint mode_tag, jbyteArray packed,
    jlong now_ms) {
    try {
        const auto mode = mode_from_tag(mode_tag);
        if (!mode.has_value()) return nullptr;
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto stats_handle = resolve_handle(stats_registry(), stats);
        if (!stats_handle) return nullptr;
        const auto queue_handle = resolve_handle(queue_registry(), queue);
        if (!queue_handle) return nullptr;
        return answer_bytes(env, diting::log::api::http_event_batch(
                                     *stats_handle, *queue_handle, *mode, as_view(*bytes),
                                     static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_raceRow(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(env, diting::log::api::race(as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_bootstrapRow(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(
            env, diting::log::api::bootstrap(as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_raceRows(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(
            env, diting::log::api::race_batch(as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_bootstrapRows(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(
            env, diting::log::api::bootstrap_batch(as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_raceRowsSubmit(
    JNIEnv* env, jobject /*thiz*/, jlong queue, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto queue_handle = resolve_handle(queue_registry(), queue);
        if (!queue_handle) return nullptr;
        return answer_bytes(env, diting::log::api::race_batch_submit(
                                     *queue_handle, as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_bootstrapRowsSubmit(
    JNIEnv* env, jobject /*thiz*/, jlong queue, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto queue_handle = resolve_handle(queue_registry(), queue);
        if (!queue_handle) return nullptr;
        return answer_bytes(env, diting::log::api::bootstrap_batch_submit(
                                     *queue_handle, as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_retentionPlan(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(env, diting::log::api::retention_plan(as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_crashSelect(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        return answer_bytes(env, diting::log::api::crash_select(as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
