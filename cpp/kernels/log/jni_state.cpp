#include <jni.h>

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>

#include "kernels/log/jni_common.hpp"

using diting::log::jni::answer_bytes;
using diting::log::jni::as_view;
using diting::log::jni::attr_registry;
using diting::log::jni::free_handle;
using diting::log::jni::health_registry;
using diting::log::jni::read_bytes;
using diting::log::jni::read_text;
using diting::log::jni::resolve_handle;
using diting::log::jni::stats_registry;
using diting::log::jni::traffic_registry;

extern "C" {

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_statsNew(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return static_cast<jlong>(stats_registry().emplace());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_statsFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(stats_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_statsRequestReset(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto stats = resolve_handle(stats_registry(), handle);
        if (stats) {
            stats->reset_requests();
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_statsRateReset(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto stats = resolve_handle(stats_registry(), handle);
        if (stats) {
            stats->reset_rate();
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_statsSnapshot(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto stats = resolve_handle(stats_registry(), handle);
        if (!stats) return nullptr;
        return answer_bytes(env, diting::log::api::stats_snapshot(*stats));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_rateTick(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong tx, jlong rx, jlong now_ms) {
    try {
        const auto stats = resolve_handle(stats_registry(), handle);
        if (stats) {
            stats->tick_rate(static_cast<int64_t>(tx), static_cast<int64_t>(rx),
                             static_cast<int64_t>(now_ms));
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_rateSnapshot(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto stats = resolve_handle(stats_registry(), handle);
        if (!stats) return nullptr;
        return answer_bytes(env, diting::log::api::rate_snapshot(*stats,
                                                                 static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_trafficNew(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return static_cast<jlong>(traffic_registry().emplace());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_trafficFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(traffic_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_trafficOnTick(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (!traffic) return nullptr;
        return answer_bytes(env, diting::log::api::traffic_on_tick(*traffic, as_view(*bytes)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_trafficTake(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (!traffic) return nullptr;
        return answer_bytes(env, diting::log::api::traffic_take(*traffic));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_log_LogNative_trafficRequeue(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return JNI_FALSE;
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (!traffic) return JNI_FALSE;
        return diting::log::api::traffic_requeue(*traffic, as_view(*bytes)) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_trafficBackoff(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (!traffic) return 0;
        return static_cast<jlong>(traffic->backoff(static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_trafficResetBackoff(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (traffic) {
            traffic->reset_backoff();
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_log_LogNative_trafficInBackoff(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (!traffic) return JNI_FALSE;
        return traffic->in_backoff(static_cast<int64_t>(now_ms)) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jint JNICALL Java_com_haoze_diting_log_LogNative_trafficClear(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto traffic = resolve_handle(traffic_registry(), handle);
        if (!traffic) return 0;
        return static_cast<jint>(traffic->clear());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_healthNew(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return static_cast<jlong>(health_registry().emplace());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_healthFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(health_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_healthDropped(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto decoded = diting::log::api::decode_health_dropped(as_view(*bytes));
        if (!decoded.has_value()) return nullptr;
        const auto health = resolve_handle(health_registry(), handle);
        if (!health) return nullptr;
        const auto answer = health->on_dropped(decoded->rows, decoded->reason, decoded->table,
                                               static_cast<int64_t>(now_ms));
        return answer_bytes(env, diting::log::api::warn_answer(answer));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_healthOpenFailure(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jstring database_name, jstring cause,
    jlong now_ms) {
    try {
        const auto database = read_text(env, database_name);
        const auto cause_text = read_text(env, cause);
        if (!database.has_value() || !cause_text.has_value()) return nullptr;
        std::optional<std::string_view> cause_view;
        if (!cause_text->empty()) {
            cause_view = *cause_text;
        }
        const std::string message = "unable to open " + *database;
        const auto health = resolve_handle(health_registry(), handle);
        if (!health) return nullptr;
        const auto answer = health->on_open_failure(message, cause_view,
                                                    static_cast<int64_t>(now_ms));
        return answer_bytes(env, diting::log::api::warn_answer(answer));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_healthWarn(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jstring message, jstring cause, jlong now_ms) {
    try {
        const auto message_text = read_text(env, message);
        const auto cause_text = read_text(env, cause);
        if (!message_text.has_value() || !cause_text.has_value()) return nullptr;
        std::optional<std::string_view> cause_view;
        if (!cause_text->empty()) {
            cause_view = *cause_text;
        }
        const auto health = resolve_handle(health_registry(), handle);
        if (!health) return nullptr;
        const auto answer =
            health->warn(*message_text, cause_view, static_cast<int64_t>(now_ms));
        return answer_bytes(env, diting::log::api::warn_answer(answer));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_healthSnapshot(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto health = resolve_handle(health_registry(), handle);
        if (!health) return nullptr;
        return answer_bytes(env, diting::log::api::health_snapshot(health->snapshot()));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_log_LogNative_attrNew(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return static_cast<jlong>(attr_registry().emplace());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_attrFree(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        free_handle(attr_registry(), handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_attrUidLookup(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return nullptr;
        const auto attr = resolve_handle(attr_registry(), handle);
        if (!attr) return nullptr;
        return answer_bytes(env, diting::log::api::attr_uid_lookup(
                                     *attr, as_view(*bytes), static_cast<int64_t>(now_ms)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_log_LogNative_attrUidStore(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jbyteArray packed, jint uid, jlong now_ms) {
    try {
        const auto bytes = read_bytes(env, packed);
        if (!bytes.has_value()) return JNI_FALSE;
        const auto attr = resolve_handle(attr_registry(), handle);
        if (!attr) return JNI_FALSE;
        return diting::log::api::attr_uid_store(*attr, as_view(*bytes), static_cast<int32_t>(uid),
                                                static_cast<int64_t>(now_ms))
                   ? JNI_TRUE
                   : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_log_LogNative_attrPackageLookup(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jint uid) {
    try {
        const auto attr = resolve_handle(attr_registry(), handle);
        if (!attr) return nullptr;
        return answer_bytes(env, diting::log::api::attr_package_lookup(*attr,
                                                                       static_cast<int32_t>(uid)));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_attrPackageStore(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jint uid, jstring name) {
    try {
        const auto name_text = read_text(env, name);
        if (!name_text.has_value()) return;
        const auto attr = resolve_handle(attr_registry(), handle);
        if (attr) {
            attr->store_package(static_cast<int32_t>(uid), *name_text);
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_log_LogNative_attrClear(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto attr = resolve_handle(attr_registry(), handle);
        if (attr) {
            attr->clear();
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

}  // extern "C"
