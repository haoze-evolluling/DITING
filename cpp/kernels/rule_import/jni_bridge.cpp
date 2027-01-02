#include <jni.h>

#include <cstdint>
#include <exception>
#include <string>
#include <string_view>
#include <vector>

#include "common/json.hpp"
#include "common/jni_util.hpp"
#include "kernels/rule_import/import.hpp"

extern "C" {

JNIEXPORT jbyteArray JNICALL Java_com_haoze_diting_rule_RuleImportNative_call(
    JNIEnv* env, jobject /*thiz*/, jbyteArray request) {
    try {
        if (env == nullptr || request == nullptr) {
            return nullptr;
        }
        const jsize length = env->GetArrayLength(request);
        if (env->ExceptionCheck()) {
            env->ExceptionClear();
            return nullptr;
        }
        if (length < 0) {
            return nullptr;
        }
        std::vector<uint8_t> payload(static_cast<size_t>(length));
        if (length > 0) {
            env->GetByteArrayRegion(request, 0, length,
                                    reinterpret_cast<jbyte*>(payload.data()));
            if (env->ExceptionCheck()) {
                env->ExceptionClear();
                return nullptr;
            }
        }
        diting::json::Value answer;
        try {
            answer = diting::rule_import::run_request(std::string_view(
                reinterpret_cast<const char*>(payload.data()), payload.size()));
        } catch (...) {
            answer = diting::json::Value::object();
            answer["ok"] = false;
            answer["error"] = "rule import panicked";
        }
        std::string bytes;
        try {
            bytes = diting::json::dump(answer);
        } catch (...) {
            bytes = "{\"ok\":false,\"error\":\"encode answer failed\"}";
        }
        return diting::jni::new_bytes(
            env, reinterpret_cast<const uint8_t*>(bytes.data()), bytes.size());
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
