#include "kernels/rule_import/fs_io.hpp"

#include <algorithm>
#include <cerrno>
#include <cstdint>
#include <cstring>
#include <string>
#include <string_view>

#ifdef _WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#ifndef NOMINMAX
#define NOMINMAX
#endif
#include <windows.h>
#else
#include <fcntl.h>
#include <unistd.h>
#endif

#include "kernels/rule_import/serde_json.hpp"

namespace diting::rule_import {
namespace {

#ifdef _WIN32

std::string wide_to_utf8(const std::wstring& wide) {
    if (wide.empty()) {
        return std::string();
    }
    const int length = WideCharToMultiByte(CP_UTF8, 0, wide.data(),
                                           static_cast<int>(wide.size()), nullptr, 0, nullptr,
                                           nullptr);
    if (length <= 0) {
        return std::string();
    }
    std::string result(static_cast<size_t>(length), '\0');
    WideCharToMultiByte(CP_UTF8, 0, wide.data(), static_cast<int>(wide.size()), result.data(),
                        length, nullptr, nullptr);
    return result;
}

std::wstring utf8_to_wide(const std::string& utf8) {
    if (utf8.empty()) {
        return std::wstring();
    }
    int length = MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, utf8.data(),
                                     static_cast<int>(utf8.size()), nullptr, 0);
    if (length <= 0) {
        length = MultiByteToWideChar(CP_UTF8, 0, utf8.data(), static_cast<int>(utf8.size()),
                                     nullptr, 0);
    }
    if (length <= 0) {
        return std::wstring();
    }
    std::wstring result(static_cast<size_t>(length), L'\0');
    MultiByteToWideChar(CP_UTF8, 0, utf8.data(), static_cast<int>(utf8.size()), result.data(),
                        length);
    return result;
}

std::string format_os_error(unsigned long code) {
    wchar_t buffer[512];
    const DWORD flags = FORMAT_MESSAGE_FROM_SYSTEM | FORMAT_MESSAGE_IGNORE_INSERTS;
    const DWORD length =
        FormatMessageW(flags, nullptr, static_cast<DWORD>(code), 0, buffer, 512, nullptr);
    std::string message;
    if (length > 0) {
        std::wstring text(buffer, length);
        while (!text.empty() && (text.back() == L'\r' || text.back() == L'\n')) {
            text.pop_back();
        }
        message = wide_to_utf8(text);
    }
    if (message.empty()) {
        return "os error " + std::to_string(code);
    }
    return message + " (os error " + std::to_string(code) + ")";
}

#else

std::string format_os_error(int code) {
    const char* text = std::strerror(code);
    if (text == nullptr) {
        return "os error " + std::to_string(code);
    }
    return std::string(text) + " (os error " + std::to_string(code) + ")";
}

#endif

}  // namespace

std::optional<std::string> read_file_to_string(const std::string& path, std::string& error) {
    std::string bytes;
#ifdef _WIN32
    if (path.find('\0') != std::string::npos) {
        error = "strings passed to WinAPI cannot contain NULs";
        return std::nullopt;
    }
    const std::wstring wide_path = utf8_to_wide(path);
    HANDLE handle = CreateFileW(wide_path.c_str(), GENERIC_READ,
                                FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, nullptr,
                                OPEN_EXISTING, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (handle == INVALID_HANDLE_VALUE) {
        error = format_os_error(GetLastError());
        return std::nullopt;
    }
    char buffer[65536];
    for (;;) {
        DWORD read = 0;
        if (!ReadFile(handle, buffer, sizeof(buffer), &read, nullptr)) {
            const DWORD code = GetLastError();
            CloseHandle(handle);
            error = format_os_error(code);
            return std::nullopt;
        }
        if (read == 0) {
            break;
        }
        bytes.append(buffer, read);
    }
    CloseHandle(handle);
#else
    const int fd = ::open(path.c_str(), O_RDONLY);
    if (fd < 0) {
        error = format_os_error(errno);
        return std::nullopt;
    }
    char buffer[65536];
    for (;;) {
        const ssize_t read = ::read(fd, buffer, sizeof(buffer));
        if (read < 0) {
            if (errno == EINTR) {
                continue;
            }
            const int code = errno;
            ::close(fd);
            error = format_os_error(code);
            return std::nullopt;
        }
        if (read == 0) {
            break;
        }
        bytes.append(buffer, static_cast<size_t>(read));
    }
    ::close(fd);
#endif
    if (!valid_utf8(bytes)) {
        error = "stream did not contain valid UTF-8";
        return std::nullopt;
    }
    return bytes;
}

bool write_file_bytes(const std::string& path, std::string_view bytes, std::string& error) {
#ifdef _WIN32
    if (path.find('\0') != std::string::npos) {
        error = "strings passed to WinAPI cannot contain NULs";
        return false;
    }
    const std::wstring wide_path = utf8_to_wide(path);
    HANDLE handle = CreateFileW(wide_path.c_str(), GENERIC_WRITE,
                                FILE_SHARE_READ | FILE_SHARE_WRITE | FILE_SHARE_DELETE, nullptr,
                                CREATE_ALWAYS, FILE_ATTRIBUTE_NORMAL, nullptr);
    if (handle == INVALID_HANDLE_VALUE) {
        error = format_os_error(GetLastError());
        return false;
    }
    size_t offset = 0;
    while (offset < bytes.size()) {
        const DWORD chunk = static_cast<DWORD>(
            std::min<size_t>(bytes.size() - offset, 0x7FFFFFFFu));
        DWORD written = 0;
        if (!WriteFile(handle, bytes.data() + offset, chunk, &written, nullptr)) {
            const DWORD code = GetLastError();
            CloseHandle(handle);
            error = format_os_error(code);
            return false;
        }
        if (written == 0) {
            CloseHandle(handle);
            error = format_os_error(ERROR_WRITE_FAULT);
            return false;
        }
        offset += written;
    }
    if (!CloseHandle(handle)) {
        error = format_os_error(GetLastError());
        return false;
    }
    return true;
#else
    const int fd = ::open(path.c_str(), O_WRONLY | O_CREAT | O_TRUNC, 0666);
    if (fd < 0) {
        error = format_os_error(errno);
        return false;
    }
    size_t offset = 0;
    while (offset < bytes.size()) {
        const ssize_t written = ::write(fd, bytes.data() + offset, bytes.size() - offset);
        if (written < 0) {
            if (errno == EINTR) {
                continue;
            }
            const int code = errno;
            ::close(fd);
            error = format_os_error(code);
            return false;
        }
        offset += static_cast<size_t>(written);
    }
    if (::close(fd) != 0) {
        error = format_os_error(errno);
        return false;
    }
    return true;
#endif
}

}  // namespace diting::rule_import
