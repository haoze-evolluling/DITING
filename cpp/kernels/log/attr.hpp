#pragma once

#include <cstdint>
#include <map>
#include <mutex>
#include <optional>
#include <string>
#include <string_view>
#include <unordered_map>

namespace diting::log {

inline constexpr size_t kFlowCacheCapacity = 1024;
inline constexpr size_t kPackageCacheCapacity = 256;
inline constexpr int64_t kFlowCacheTtlMs = 10'000;
inline constexpr int64_t kFlowNegativeCacheTtlMs = 2'000;
inline constexpr int32_t kInvalidUid = -1;

bool is_known_uid(int32_t uid) noexcept;

struct FlowKey {
    int64_t protocol = 0;
    std::string local_ip;
    int64_t local_port = 0;
    std::string remote_ip;
    int64_t remote_port = 0;
    bool operator==(const FlowKey&) const = default;
};

struct FlowKeyHash {
    size_t operator()(const FlowKey& key) const noexcept {
        size_t seed = std::hash<int64_t>{}(key.protocol);
        auto mix = [&seed](size_t value) {
            seed ^= value + 0x9e3779b97f4a7c15ULL + (seed << 6) + (seed >> 2);
        };
        mix(std::hash<std::string>{}(key.local_ip));
        mix(std::hash<int64_t>{}(key.local_port));
        mix(std::hash<std::string>{}(key.remote_ip));
        mix(std::hash<int64_t>{}(key.remote_port));
        return seed;
    }
};

struct PackageLookup {
    enum class Kind : uint8_t {
        Hit = 1,
        Miss = 0,
        NotKnown = 2,
    };
    Kind kind = Kind::Miss;
    std::string name;
    bool operator==(const PackageLookup&) const = default;
};

class Attr {
  public:
    Attr() = default;
    Attr(const Attr&) = delete;
    Attr& operator=(const Attr&) = delete;

    std::optional<int32_t> lookup_uid(const FlowKey& key, int64_t now_ms);
    void store_uid(FlowKey key, int32_t uid, int64_t now_ms);
    PackageLookup lookup_package(int32_t uid);
    void store_package(int32_t uid, std::string_view name);
    void clear();
    uint32_t flow_len() const;
    uint32_t package_len() const;

  private:
    struct CachedUid {
        int32_t uid = 0;
        int64_t timestamp = 0;
    };

    template <typename K, typename V, typename Hash = std::hash<K>>
    class Lru {
      public:
        explicit Lru(size_t capacity) : capacity_(capacity) {}

        std::optional<V> get(const K& key) {
            auto it = entries_.find(key);
            if (it == entries_.end()) {
                return std::nullopt;
            }
            clock_ = clock_ + 1;
            const uint64_t stamp = clock_;
            const uint64_t previous = it->second.second;
            auto order_it = order_.find(previous);
            K stored_key = key;
            if (order_it != order_.end()) {
                if (order_it->second == key) {
                    stored_key = order_it->second;
                }
                order_.erase(order_it);
            }
            order_.emplace(stamp, std::move(stored_key));
            it->second.second = stamp;
            return it->second.first;
        }

        void put(K key, V value) {
            clock_ = clock_ + 1;
            const uint64_t stamp = clock_;
            auto it = entries_.find(key);
            if (it != entries_.end()) {
                order_.erase(it->second.second);
                it->second = {std::move(value), stamp};
            } else {
                entries_.emplace(key, std::pair<V, uint64_t>{std::move(value), stamp});
            }
            order_.emplace(stamp, std::move(key));
            while (entries_.size() > capacity_) {
                if (order_.empty()) {
                    break;
                }
                auto oldest = order_.begin();
                K evicted = oldest->second;
                order_.erase(oldest);
                entries_.erase(evicted);
            }
        }

        void clear() {
            entries_.clear();
            order_.clear();
        }

        size_t len() const noexcept { return entries_.size(); }

      private:
        size_t capacity_;
        std::unordered_map<K, std::pair<V, uint64_t>, Hash> entries_;
        std::map<uint64_t, K> order_;
        uint64_t clock_ = 0;
    };

    mutable std::mutex flows_mutex_;
    Lru<FlowKey, CachedUid, FlowKeyHash> flows_{kFlowCacheCapacity};
    mutable std::mutex packages_mutex_;
    Lru<int32_t, std::string> packages_{kPackageCacheCapacity};
};

}  // namespace diting::log
