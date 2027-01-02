#include "kernels/log/capture.hpp"

#include "common/unicode.hpp"
#include "kernels/log/store.hpp"
#include "kernels/log/wrap.hpp"

namespace diting::log {
namespace {

std::vector<std::string> argv(std::initializer_list<std::string_view> parts) {
    std::vector<std::string> out;
    out.reserve(parts.size());
    for (const std::string_view part : parts) {
        out.emplace_back(part);
    }
    return out;
}

int64_t utf16_units(std::string_view line) noexcept {
    bool ascii = true;
    for (const char ch : line) {
        if (static_cast<uint8_t>(ch) >= 0x80) {
            ascii = false;
            break;
        }
    }
    if (ascii) {
        return static_cast<int64_t>(line.size());
    }
    int64_t units = 0;
    size_t pos = 0;
    while (pos < line.size()) {
        char32_t cp = 0;
        if (!unicode::decode_next(line, pos, cp)) {
            break;
        }
        units += cp <= 0xFFFF ? 1 : 2;
    }
    return units;
}

}  // namespace

std::vector<Attempt> capture_attempts(int32_t pid, int32_t uid, bool detailed) {
    if (detailed) {
        return {argv({"logcat", "-v", "time", "-b", "all"})};
    }
    std::vector<Attempt> out;
    if (uid > 0) {
        out.push_back(argv({"logcat", "-v", "time", "--uid", std::to_string(uid)}));
    } else if (pid > 0) {
        out.push_back(argv({"logcat", "-v", "time", "--pid", std::to_string(pid)}));
    }
    out.push_back(argv({"logcat", "-v", "time"}));
    return out;
}

LineCost Session::on_line(std::string_view line) {
    const int64_t cost = utf16_units(line) + 1;
    std::lock_guard<std::mutex> lock(mutex_);
    written_ = saturating_add(written_, cost);
    return LineCost{written_, written_ >= kMaxFileBytes};
}

int64_t Session::written() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return written_;
}

}  // namespace diting::log
