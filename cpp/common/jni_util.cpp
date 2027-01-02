#include "common/jni_util.hpp"

#include <vector>

#include "common/unicode.hpp"

namespace diting::jni {

void clear_pending_exception(JNIEnv* env) noexcept {
    if (env != nullptr && env->ExceptionCheck()) {
        env->ExceptionClear();
    }
}

std::optional<std::string> read_string(JNIEnv* env, jstring value) {
    if (env == nullptr || value == nullptr) {
        return std::nullopt;
    }
    const jsize length = env->GetStringLength(value);
    if (length < 0) {
        clear_pending_exception(env);
        return std::nullopt;
    }
    const jchar* chars = env->GetStringChars(value, nullptr);
    if (chars == nullptr) {
        clear_pending_exception(env);
        return std::nullopt;
    }
    std::string out;
    out.reserve(static_cast<size_t>(length) * 3);
    size_t index = 0;
    const size_t count = static_cast<size_t>(length);
    bool has_unpaired_surrogate = false;
    while (index < count) {
        const char32_t cp = chars[index];
        if (cp >= 0xD800 && cp <= 0xDBFF) {
            if (index + 1 < count && chars[index + 1] >= 0xDC00 && chars[index + 1] <= 0xDFFF) {
                index += 2;
                continue;
            }
            has_unpaired_surrogate = true;
            break;
        }
        if (cp >= 0xDC00 && cp <= 0xDFFF) {
            has_unpaired_surrogate = true;
            break;
        }
        ++index;
    }
    index = 0;
    const auto append_replacements = [&out](size_t count_replacement) {
        for (size_t repeat = 0; repeat < count_replacement; ++repeat) {
            unicode::append_utf8(out, 0xFFFD);
        }
    };
    if (has_unpaired_surrogate) {
        // The Rust jni crate falls back to from_utf8_lossy over the modified
        // UTF-8 bytes when a Java string contains an unpaired surrogate.
        while (index < count) {
            const char32_t cp = chars[index++];
            if (cp == 0) {
                append_replacements(2);
            } else if (cp >= 0xD800 && cp <= 0xDBFF && index < count && chars[index] >= 0xDC00 &&
                       chars[index] <= 0xDFFF) {
                append_replacements(6);
                ++index;
            } else if (cp >= 0xD800 && cp <= 0xDFFF) {
                append_replacements(3);
            } else {
                unicode::append_utf8(out, cp);
            }
        }
    } else {
        while (index < count) {
            char32_t cp = chars[index++];
            if (cp >= 0xD800 && cp <= 0xDBFF && index < count) {
                const char32_t low = chars[index];
                if (low >= 0xDC00 && low <= 0xDFFF) {
                    cp = 0x10000 + ((cp - 0xD800) << 10) + (low - 0xDC00);
                    ++index;
                } else {
                    cp = 0xFFFD;
                }
            } else if (cp >= 0xD800 && cp <= 0xDFFF) {
                cp = 0xFFFD;
            }
            unicode::append_utf8(out, cp);
        }
    }
    env->ReleaseStringChars(value, chars);
    clear_pending_exception(env);
    return out;
}

jstring new_string(JNIEnv* env, const std::string& utf8) {
    if (env == nullptr) {
        return nullptr;
    }
    std::vector<jchar> units;
    units.reserve(utf8.size());
    size_t pos = 0;
    while (pos < utf8.size()) {
        char32_t cp = 0;
        unicode::decode_next(utf8, pos, cp);
        if (cp <= 0xFFFF) {
            if (cp >= 0xD800 && cp <= 0xDFFF) {
                cp = 0xFFFD;
            }
            units.push_back(static_cast<jchar>(cp));
        } else {
            cp -= 0x10000;
            units.push_back(static_cast<jchar>(0xD800 + (cp >> 10)));
            units.push_back(static_cast<jchar>(0xDC00 + (cp & 0x3FF)));
        }
    }
    const jchar empty_unit = 0;
    jstring result = env->NewString(units.empty() ? &empty_unit : units.data(),
                                    static_cast<jsize>(units.size()));
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }
    return result;
}

jbyteArray new_bytes(JNIEnv* env, const uint8_t* data, size_t len) {
    if (env == nullptr) {
        return nullptr;
    }
    jbyteArray array = env->NewByteArray(static_cast<jsize>(len));
    if (array == nullptr) {
        clear_pending_exception(env);
        return nullptr;
    }
    if (len > 0) {
        env->SetByteArrayRegion(array, 0, static_cast<jsize>(len),
                                reinterpret_cast<const jbyte*>(data));
    }
    if (env->ExceptionCheck()) {
        env->ExceptionClear();
        return nullptr;
    }
    return array;
}

}  // namespace diting::jni
