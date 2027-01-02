#include <jni.h>

#include <cstdint>
#include <optional>
#include <vector>

#include "kernels/log/jni_common.hpp"

using diting::log::jni::answer_bytes;
using diting::log::jni::as_view;
using diting::log::jni::free_handle;
using diting::log::jni::queue_registry;
using diting::log::jni::read_bytes;
using diting::log::jni::resolve_handle;

extern "C" {

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_queueNew(
    JNIEnv* env, jobject /*thiz*/, jint settings_tag) {
    try {
        if (settings_tag < 0 || settings_tag > 255) {
            return 0;
        }
        const auto settings = diting::log::api::queue_settings(static_cast<uint8_t>(settings_tag));
        if (!settings.has_value()) {
            return 0;
        }
        return static_cast<jlong>(queue_registry().emplace(*settings));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_queueFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(queue_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_queueSubmit(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return nullptr;
        return answer_bytes(env, diting::log::api::queue_submit(
                                     *queue, as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_queueSubmitMany(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return nullptr;
        return answer_bytes(env, diting::log::api::queue_submit_many(
                                     *queue, as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_queueTake(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return nullptr;
        return answer_bytes(env, diting::log::api::queue_take(*queue));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jint JNICALL Java_com_haoze_diting_log_LogNative_queueRequeue(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return -1;
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return -1;
        const auto overflow = diting::log::api::queue_requeue(*queue, as_view(*bytes));
        if (!overflow.has_value()) return -1;
        return static_cast<jint>(*overflow);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return -1;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_queueBackoff(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return 0;
        return static_cast<jlong>(queue->backoff(static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_queueResetBackoff(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (queue) {
            queue->reset_backoff();
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_queueRetryWait(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return 0;
        return static_cast<jlong>(queue->retry_wait_ms(static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_log_LogNative_queueInBackoff(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return JNI_FALSE;
        return queue->in_backoff(static_cast<int64_t>(now_ms)) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_log_LogNative_queueMissingLatched(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return JNI_FALSE;
        return queue->missing_latched(static_cast<int64_t>(now_ms)) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_queueLatchMissing(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (queue) {
            queue->latch_missing(static_cast<int64_t>(now_ms));
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_queueMarkClosed(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (queue) {
            queue->mark_closed();
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_log_LogNative_queueIsClosed(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return JNI_FALSE;
        return queue->is_closed() ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jint JNICALL Java_com_haoze_diting_log_LogNative_queueClose(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return 0;
        return static_cast<jint>(queue->close());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT jint JNICALL Java_com_haoze_diting_log_LogNative_queuePendingLen(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto queue = resolve_handle(queue_registry(), handle);
        if (!queue) return 0;
        return static_cast<jint>(queue->pending_len());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

}  // extern "C"
