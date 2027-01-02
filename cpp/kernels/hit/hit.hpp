#pragma once

#include <cstddef>
#include <cstdint>
#include <memory>
#include <mutex>
#include <optional>
#include <unordered_map>
#include <vector>

#include "common/json.hpp"

namespace diting::hit {

struct HitEntry {
    int64_t rule_id = 0;
    std::optional<int64_t> list_id;
    uint64_t count = 0;

    bool operator==(const HitEntry& other) const = default;
};

class HitCounters {
public:
    static constexpr size_t kDefaultShards = 64;

    explicit HitCounters(size_t shards = kDefaultShards);

    void increment(int64_t rule_id, std::optional<int64_t> list_id);
    void increment_by(int64_t rule_id, std::optional<int64_t> list_id, uint64_t amount);
    std::vector<HitEntry> snapshot() const;
    uint64_t total() const;
    void reset();

private:
    struct Key {
        int64_t rule_id = 0;
        std::optional<int64_t> list_id;

        bool operator==(const Key& other) const = default;
    };

    struct KeyHash {
        size_t operator()(const Key& key) const noexcept;
    };

    struct Shard {
        mutable std::mutex mutex;
        std::unordered_map<Key, uint64_t, KeyHash> counts;
    };

    size_t shard_index(const Key& key) const noexcept;
    Shard& shard_for(const Key& key);

    std::vector<std::unique_ptr<Shard>> shards_;
    size_t mask_ = 0;
};

std::optional<json::Value> handle_operation(const json::Value& request);

}  // namespace diting::hit
