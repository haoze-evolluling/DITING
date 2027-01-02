#include <jni.h>

#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <vector>

#include "common/handle_registry.hpp"
#include "common/jni_util.hpp"
#include "kernels/vpn/route.hpp"
#include "kernels/vpn/start.hpp"
#include "kernels/vpn/watchdog.hpp"

namespace {

using LockedWatchdog = diting::LockedValue<diting::vpn::Watchdog>;

diting::HandleRegistry<LockedWatchdog>& watchdog_registry() {
    static diting::HandleRegistry<LockedWatchdog> registry;
    return registry;
}

std::vector<std::string> split_lines(const std::string& text) {
    std::vector<std::string> out;
    size_t start = 0;
    while (true) {
        const size_t pos = text.find('\n', start);
        if (pos == std::string::npos) {
            out.push_back(text.substr(start));
            break;
        }
        out.push_back(text.substr(start, pos - start));
        start = pos + 1;
    }
    return out;
}

std::optional<std::vector<std::string>> read_lines(JNIEnv* env, jstring value) {
    const auto text = diting::jni::read_string(env, value);
    if (!text.has_value()) {
        return std::nullopt;
    }
    return split_lines(*text);
}

jstring answer_string(JNIEnv* env, const diting::json::Value& value) {
    return diting::jni::new_string(env, diting::json::dump(value));
}

}  // namespace

extern "C" {

JNIEXPORT jstring JNICALL Java_com_haoze_diting_vpn_VpnPlanNative_routePlan(
    JNIEnv* env,
    jobject /*thiz*/,
    jboolean tunnel_ipv6,
    jstring route_address,
    jstring route_exclude_address,
    jboolean bypass_private,
    jboolean clat,
    jstring excluded,
    jstring self_package,
    jstring proxy_package,
    jboolean dns_only) {
    try {
        const auto route_address_lines = read_lines(env, route_address);
        const auto route_exclude_lines = read_lines(env, route_exclude_address);
        const auto excluded_lines = read_lines(env, excluded);
        const auto self_value = diting::jni::read_string(env, self_package);
        const auto proxy_value = diting::jni::read_string(env, proxy_package);
        if (!route_address_lines.has_value() || !route_exclude_lines.has_value() ||
            !excluded_lines.has_value() || !self_value.has_value() || !proxy_value.has_value()) {
            return nullptr;
        }
        const auto plan = diting::vpn::route_plan(
            tunnel_ipv6 != JNI_FALSE, *route_address_lines, *route_exclude_lines,
            bypass_private != JNI_FALSE, clat != JNI_FALSE, dns_only != JNI_FALSE,
            *excluded_lines, *self_value, *proxy_value);
        return answer_string(env, plan);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jstring JNICALL Java_com_haoze_diting_vpn_VpnPlanNative_startDefaults(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        return answer_string(env, diting::vpn::start_defaults());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_newHandle(
    JNIEnv* env, jobject /*thiz*/) {
    try {
        const uint64_t handle = watchdog_registry().emplace();
        return static_cast<jlong>(handle);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return 0;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_free(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto parsed = diting::handle_from_signed<LockedWatchdog>(handle);
        if (parsed.has_value()) {
            watchdog_registry().remove(*parsed);
        }
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jlong JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_start(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms) {
    try {
        const auto parsed = diting::handle_from_signed<LockedWatchdog>(handle);
        if (!parsed.has_value()) {
            return -1;
        }
        const auto object = watchdog_registry().get(*parsed);
        if (object == nullptr) {
            return -1;
        }
        return static_cast<jlong>(
            object->with_lock([now_ms](diting::vpn::Watchdog& watchdog) {
                return watchdog.start(now_ms);
            }));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return -1;
    }
}

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_evaluate(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jlong now_ms, jboolean occupied) {
    try {
        const auto parsed = diting::handle_from_signed<LockedWatchdog>(handle);
        if (!parsed.has_value()) {
            return nullptr;
        }
        const auto object = watchdog_registry().get(*parsed);
        if (object == nullptr) {
            return nullptr;
        }
        const auto step = object->with_lock([now_ms, occupied](diting::vpn::Watchdog& watchdog) {
            return watchdog.evaluate(now_ms, occupied != JNI_FALSE);
        });
        std::array<uint8_t, 9> bytes{};
        bytes[0] = static_cast<uint8_t>(step.event);
        const uint64_t delay = static_cast<uint64_t>(step.next_delay_ms);
        for (size_t i = 0; i < 8; ++i) {
            bytes[1 + i] = static_cast<uint8_t>((delay >> (56 - 8 * i)) & 0xFF);
        }
        return diting::jni::new_bytes(env, bytes.data(), bytes.size());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT void JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_stop(
    JNIEnv* env, jobject /*thiz*/, jlong handle) {
    try {
        const auto parsed = diting::handle_from_signed<LockedWatchdog>(handle);
        if (!parsed.has_value()) {
            return;
        }
        const auto object = watchdog_registry().get(*parsed);
        if (object == nullptr) {
            return;
        }
        object->with_lock([](diting::vpn::Watchdog& watchdog) { watchdog.stop(); });
    } catch (...) {
        diting::jni::clear_pending_exception(env);
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_shouldFollow(
    JNIEnv* env,
    jobject /*thiz*/,
    jboolean enabled,
    jstring current_mode,
    jstring expected_mode,
    jboolean has_intent) {
    try {
        const auto current = diting::jni::read_string(env, current_mode);
        const auto expected = diting::jni::read_string(env, expected_mode);
        if (!current.has_value() || !expected.has_value()) {
            return JNI_FALSE;
        }
        return diting::vpn::should_follow(enabled != JNI_FALSE, *current, *expected,
                                         has_intent != JNI_FALSE)
                   ? JNI_TRUE
                   : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jboolean JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_reclaimAllowed(
    JNIEnv* env,
    jobject /*thiz*/,
    jboolean enabled,
    jstring current_mode,
    jstring expected_mode) {
    try {
        const auto current = diting::jni::read_string(env, current_mode);
        const auto expected = diting::jni::read_string(env, expected_mode);
        if (!current.has_value() || !expected.has_value()) {
            return JNI_FALSE;
        }
        return diting::vpn::reclaim_allowed(enabled != JNI_FALSE, *current, *expected)
                   ? JNI_TRUE
                   : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jint JNICALL Java_com_haoze_diting_watchdog_VpnWatchdogNative_reconnectDecision(
    JNIEnv* env,
    jobject /*thiz*/,
    jboolean enabled,
    jstring current_mode,
    jstring expected_mode,
    jboolean consent_missing,
    jboolean has_intent) {
    try {
        const auto current = diting::jni::read_string(env, current_mode);
        const auto expected = diting::jni::read_string(env, expected_mode);
        if (!current.has_value() || !expected.has_value()) {
            return -1;
        }
        const auto action = diting::vpn::reconnect_decision(
            enabled != JNI_FALSE, *current, *expected, consent_missing != JNI_FALSE,
            has_intent != JNI_FALSE);
        return static_cast<jint>(action);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return -1;
    }
}

}  // extern "C"
