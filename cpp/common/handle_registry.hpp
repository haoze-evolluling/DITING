#pragma once

#include <cstdint>
#include <memory>
#include <mutex>
#include <optional>
#include <unordered_map>
#include <utility>

namespace diting {

template <typename T>
class HandleRegistry {
  public:
    uint64_t insert(T value) {
        std::lock_guard<std::mutex> lock(mutex_);
        const uint64_t handle = allocate_handle_locked();
        objects_.emplace(handle, std::make_shared<T>(std::move(value)));
        return handle;
    }

    template <typename... Args>
    uint64_t emplace(Args&&... args) {
        std::lock_guard<std::mutex> lock(mutex_);
        const uint64_t handle = allocate_handle_locked();
        objects_.emplace(handle, std::make_shared<T>(std::forward<Args>(args)...));
        return handle;
    }

    std::shared_ptr<T> get(uint64_t handle) const {
        std::lock_guard<std::mutex> lock(mutex_);
        const auto it = objects_.find(handle);
        if (it == objects_.end()) {
            return nullptr;
        }
        return it->second;
    }

    std::shared_ptr<T> remove(uint64_t handle) {
        std::lock_guard<std::mutex> lock(mutex_);
        const auto it = objects_.find(handle);
        if (it == objects_.end()) {
            return nullptr;
        }
        auto object = std::move(it->second);
        objects_.erase(it);
        return object;
    }

    void free(uint64_t handle) {
        auto object = remove(handle);
        (void)object;
    }

    size_t size() const {
        std::lock_guard<std::mutex> lock(mutex_);
        return objects_.size();
    }

  private:
    uint64_t allocate_handle_locked() {
        while (true) {
            const uint64_t handle = next_handle_;
            next_handle_ = handle == UINT64_MAX ? 1 : handle + 1;
            if (objects_.find(handle) == objects_.end()) {
                return handle;
            }
        }
    }

    mutable std::mutex mutex_;
    std::unordered_map<uint64_t, std::shared_ptr<T>> objects_;
    uint64_t next_handle_ = 1;
};

template <typename T>
std::optional<uint64_t> handle_from_signed(int64_t raw) noexcept {
    if (raw <= 0) {
        return std::nullopt;
    }
    return static_cast<uint64_t>(raw);
}

template <typename T>
class LockedValue {
  public:
    LockedValue() = default;
    explicit LockedValue(T value) : value_(std::move(value)) {}

    template <typename Fn>
    auto with_lock(Fn&& fn) {
        std::lock_guard<std::mutex> lock(mutex_);
        return fn(value_);
    }

  private:
    std::mutex mutex_;
    T value_{};
};

}  // namespace diting
