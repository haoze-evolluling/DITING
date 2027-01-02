#include <jni.h>

#include <optional>
#include <string>
#include <string_view>

#include "common/jni_util.hpp"
#include "kernels/outbound_proxy/outbound_proxy.hpp"

namespace {

std::optional<std::string> read_text(JNIEnv* env, jstring value) {
    return diting::jni::read_string(env, value);
}

jstring answer_string(JNIEnv* env, std::string_view value) {
    return diting::jni::new_string(env, std::string(value));
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_com_haoze_diting_proxy_OutboundProxyNative_normalizeProtocol(
    JNIEnv* env, jobject /*thiz*/, jstring value) {
    try {
        const auto text = read_text(env, value);
        if (!text.has_value()) {
            return nullptr;
        }
        return answer_string(env, diting::outbound_proxy::protocol_or_default(*text));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_proxy_OutboundProxyNative_normalizeScope(
    JNIEnv* env, jobject /*thiz*/, jstring value) {
    try {
        const auto text = read_text(env, value);
        if (!text.has_value()) {
            return nullptr;
        }
        return answer_string(env, diting::outbound_proxy::scope_or_default(*text));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_proxy_OutboundProxyNative_normalizeTargets(
    JNIEnv* env, jobject /*thiz*/, jstring value) {
    try {
        const auto text = read_text(env, value);
        if (!text.has_value()) {
            return nullptr;
        }
        return diting::jni::new_string(env, diting::outbound_proxy::filter_targets(*text));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_proxy_OutboundProxyNative_packages(
    JNIEnv* env, jobject /*thiz*/, jstring proxy_json) {
    try {
        const auto text = read_text(env, proxy_json);
        if (!text.has_value()) {
            return nullptr;
        }
        const auto packages = diting::outbound_proxy::packages_of(*text);
        if (!packages.has_value()) {
            return nullptr;
        }
        return diting::jni::new_string(env, *packages);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_proxy_OutboundProxyNative_applyUids(
    JNIEnv* env, jobject /*thiz*/, jstring proxy_json, jstring uids_csv) {
    try {
        const auto proxy_text = read_text(env, proxy_json);
        const auto uids_text = read_text(env, uids_csv);
        if (!proxy_text.has_value() || !uids_text.has_value()) {
            return nullptr;
        }
        const auto updated =
            diting::outbound_proxy::apply_uids(*proxy_text, *uids_text).value_or(*proxy_text);
        return diting::jni::new_string(env, updated);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
