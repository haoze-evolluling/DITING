#include <jni.h>

#include <cstdint>
#include <filesystem>
#include <fstream>
#include <iterator>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

#include "common/jni_util.hpp"
#include "kernels/rule_core/dtri.hpp"
#include "kernels/rule_core/jni_payload.hpp"
#include "kernels/rule_core/snapshot.hpp"
#include "kernels/rule_core/snapshot_payload.hpp"

namespace {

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
    if (env == nullptr) {
        return nullptr;
    }
    return diting::jni::new_bytes(env, bytes.data(), bytes.size());
}

jbyteArray answer_string(JNIEnv* env, const std::string& bytes) {
    if (env == nullptr) {
        return nullptr;
    }
    return diting::jni::new_bytes(env, reinterpret_cast<const uint8_t*>(bytes.data()),
                                  bytes.size());
}

std::filesystem::path utf8_path(const std::string& text) {
    return std::filesystem::path(std::u8string(text.begin(), text.end()));
}

std::optional<std::vector<uint8_t>> read_file(const std::string& path) {
    std::ifstream stream(utf8_path(path), std::ios::binary);
    if (!stream.is_open()) {
        return std::nullopt;
    }
    const std::string data((std::istreambuf_iterator<char>(stream)),
                           std::istreambuf_iterator<char>());
    if (stream.bad()) {
        return std::nullopt;
    }
    return std::vector<uint8_t>(data.begin(), data.end());
}

bool write_file(const std::string& path, const uint8_t* data, size_t size) {
    std::ofstream stream(utf8_path(path), std::ios::binary | std::ios::trunc);
    if (!stream.is_open()) {
        return false;
    }
    if (size > 0) {
        stream.write(reinterpret_cast<const char*>(data), static_cast<std::streamsize>(size));
    }
    stream.flush();
    return stream.good();
}

std::string_view view_of(const std::vector<uint8_t>& data) {
    return std::string_view(reinterpret_cast<const char*>(data.data()), data.size());
}

}  // namespace

extern "C" {

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RustRuleIndexCompiler_compile(JNIEnv* env, jobject /*thiz*/,
                                                               jbyteArray packed,
                                                               jboolean dedupe_hierarchy) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto image = dedupe_hierarchy != 0
                               ? diting::rule_core::dtri::compile_packed_deduped(view_of(*payload))
                               : diting::rule_core::dtri::compile_packed(view_of(*payload));
        if (!image.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *image);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_haoze_diting_core_rule_RustRuleIndexCompiler_compileFile(JNIEnv* env, jobject /*thiz*/,
                                                                   jstring packed_path,
                                                                   jstring output_path,
                                                                   jboolean dedupe_hierarchy) {
    try {
        const auto packed = diting::jni::read_string(env, packed_path);
        const auto output = diting::jni::read_string(env, output_path);
        if (!packed.has_value() || !output.has_value()) {
            return JNI_FALSE;
        }
        const auto payload = read_file(*packed);
        if (!payload.has_value()) {
            return JNI_FALSE;
        }
        const auto image = dedupe_hierarchy != 0
                               ? diting::rule_core::dtri::compile_packed_deduped(view_of(*payload))
                               : diting::rule_core::dtri::compile_packed(view_of(*payload));
        if (!image.has_value()) {
            return JNI_FALSE;
        }
        return write_file(*output, image->data(), image->size()) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleSnapshotNative_build(JNIEnv* env, jobject /*thiz*/,
                                                          jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto input = diting::rule_core::snapshot_payload::decode(view_of(*payload));
        if (!input.has_value()) {
            return nullptr;
        }
        return answer_string(env, diting::rule_core::build_snapshot(*input));
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jboolean JNICALL
Java_com_haoze_diting_core_rule_RuleSnapshotNative_buildFile(JNIEnv* env, jobject /*thiz*/,
                                                              jstring packed_path,
                                                              jstring output_path) {
    try {
        const auto packed = diting::jni::read_string(env, packed_path);
        const auto output = diting::jni::read_string(env, output_path);
        if (!packed.has_value() || !output.has_value()) {
            return JNI_FALSE;
        }
        const auto payload = read_file(*packed);
        if (!payload.has_value()) {
            return JNI_FALSE;
        }
        const auto input = diting::rule_core::snapshot_payload::decode(view_of(*payload));
        if (!input.has_value()) {
            return JNI_FALSE;
        }
        return diting::rule_core::write_snapshot_file(*input, *output) ? JNI_TRUE : JNI_FALSE;
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return JNI_FALSE;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_paths(JNIEnv* env, jobject /*thiz*/,
                                                       jint dataset_tag) {
    try {
        if (dataset_tag < 0 || dataset_tag > 255) {
            return nullptr;
        }
        const auto bytes = diting::rule_core::jni_payload::layout_paths(
            static_cast<uint8_t>(dataset_tag));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_dtriValidate(JNIEnv* env, jobject /*thiz*/,
                                                              jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto bytes =
            diting::rule_core::jni_payload::dtri_validate(view_of(*payload));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_snapshotPlan(JNIEnv* env, jobject /*thiz*/,
                                                              jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto bytes =
            diting::rule_core::jni_payload::snapshot_plan_payload(view_of(*payload));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_triePaths(JNIEnv* env, jobject /*thiz*/,
                                                           jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto bytes =
            diting::rule_core::jni_payload::trie_paths_payload(view_of(*payload));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_appAllowlist(JNIEnv* env, jobject /*thiz*/,
                                                              jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto bytes =
            diting::rule_core::jni_payload::app_allowlist_payload(view_of(*payload));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_ruleFingerprint(JNIEnv* env, jobject /*thiz*/,
                                                                 jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto bytes =
            diting::rule_core::jni_payload::rule_fingerprint_payload(view_of(*payload));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

JNIEXPORT jbyteArray JNICALL
Java_com_haoze_diting_core_rule_RuleIndexNative_rewriteRules(JNIEnv* env, jobject /*thiz*/,
                                                              jbyteArray packed) {
    try {
        const auto payload = read_bytes(env, packed);
        if (!payload.has_value()) {
            return nullptr;
        }
        const auto bytes =
            diting::rule_core::jni_payload::rewrite_rules_payload(view_of(*payload));
        if (!bytes.has_value()) {
            return nullptr;
        }
        return answer_bytes(env, *bytes);
    } catch (...) {
        diting::jni::clear_pending_exception(env);
        return nullptr;
    }
}

}  // extern "C"
