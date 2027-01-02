#pragma once

#include <jni.h>

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>

namespace diting::jni {

std::optional<std::string> read_string(JNIEnv* env, jstring value);
jstring new_string(JNIEnv* env, const std::string& utf8);
jbyteArray new_bytes(JNIEnv* env, const uint8_t* data, size_t len);
void clear_pending_exception(JNIEnv* env) noexcept;

}  // namespace diting::jni
