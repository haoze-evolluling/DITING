#include <jni.h>

#include <optional>
#include <string>
#include <vector>

#include "common/jni_util.hpp"
#include "kernels/probe/probe.hpp"

namespace {

std::string read_text(JNIEnv* env, jstring value) {
    return diting::jni::read_string(env, value).value_or(std::string{});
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

jbyteArray answer_bytes(JNIEnv* env, const std::vector<uint8_t>& bytes) {
    return diting::jni::new_bytes(env, bytes.data(), bytes.size());
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_com_haoze_diting_net_ProbeNative_sanitizeHost(
    JNIEnv* env, jobject /*thiz*/, jstring input) {
    try {
        const std::string text = read_text(env, input);
        return diting::jni::new_string(env, diting::probe::sanitize_host(text));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_net_ProbeNative_isIpLiteral(
    JNIEnv* env, jobject /*thiz*/, jstring input) {
    try {
        const std::string text = read_text(env, input);
        return diting::probe::is_ip_literal(text) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_net_ProbeNative_traceResponseLine(
    JNIEnv* env, jobject /*thiz*/, jstring line) {
    try {
        const std::string text = read_text(env, line);
        return diting::probe::is_response_line(text) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_net_ProbeNative_dohEndpoint(
    JNIEnv* env, jobject /*thiz*/, jstring url, jstring host) {
    try {
        const std::string url_text = read_text(env, url);
        const std::string host_text = read_text(env, host);
        return diting::jni::new_string(env,
                                       diting::probe::doh_endpoint(url_text, host_text));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_net_ProbeNative_buildDnsQuery(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto query = diting::probe::build_dns_query(*payload);
        if (!query.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *query);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_net_ProbeNative_dnsResponseSucceeded(
    JNIEnv* env, jobject /*thiz*/, jbyteArray response) {
    try {
        const auto wire = read_bytes(env, response);
        if (!wire.has_value()) {
            return JNI_FALSE;
        }
        return diting::probe::response_succeeded(*wire) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_net_ProbeNative_parseDnsServerReply(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto reply = diting::probe::parse_dns_server_reply(*payload);
        if (!reply.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *reply);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_net_ProbeNative_pingSummary(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto summary = diting::probe::ping_summary(*payload);
        if (!summary.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *summary);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_net_ProbeNative_latencyStats(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto stats = diting::probe::latency_stats_payload(*payload);
        if (!stats.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *stats);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_net_ProbeNative_traceHop(
    JNIEnv* env, jobject /*thiz*/, jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto hop = diting::probe::trace_hop(*payload);
        if (!hop.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *hop);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
