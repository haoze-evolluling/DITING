#include "kernels/hit/hit.hpp"

#include <algorithm>
#include <cstdint>
#include <memory>
#include <mutex>
#include <optional>
#include <unordered_map>
#include <utility>
#include <vector>

namespace diting::hit {
namespace {

uint64_t mix64(uint64_t value) noexcept {
    value += 0x9e3779b97f4a7c15ULL;
    value = (value ^ (value >> 30)) * 0xbf58476d1ce4e5b9ULL;
    value = (value ^ (value >> 27)) * 0x94d049bb133111ebULL;
    return value ^ (value >> 31);
}

HitCounters& global_counters() {
    static HitCounters counters;
    return counters;
}

json::Value entry_json(const HitEntry& entry) {
    json::Value item = json::Value::object();
    item["ruleId"] = entry.rule_id;
    item["listId"] =
        entry.list_id.has_value() ? json::Value(*entry.list_id) : json::Value(nullptr);
    item["count"] = entry.count;
    return item;
}

}  // namespace

size_t HitCounters::KeyHash::operator()(const Key& key) const noexcept {
    const uint64_t rule_part = mix64(static_cast<uint64_t>(key.rule_id));
    const uint64_t list_part =
        key.list_id.has_value()
            ? mix64(static_cast<uint64_t>(*key.list_id) ^ 0xa0761d6478bd642fULL)
            : 0xe7037ed1a0b428dbULL;
    return static_cast<size_t>(rule_part ^ list_part);
}

HitCounters::HitCounters(size_t shards) {
    size_t count = std::max<size_t>(1, shards);
    size_t power = 1;
    while (power < count && power <= static_cast<size_t>(-1) / 2) {
        power <<= 1;
    }
    mask_ = power - 1;
    shards_.reserve(power);
    for (size_t i = 0; i < power; ++i) {
        shards_.push_back(std::make_unique<Shard>());
    }
}

size_t HitCounters::shard_index(const Key& key) const noexcept {
    return KeyHash{}(key) & mask_;
}

HitCounters::Shard& HitCounters::shard_for(const Key& key) {
    return *shards_[shard_index(key)];
}

void HitCounters::increment(int64_t rule_id, std::optional<int64_t> list_id) {
    increment_by(rule_id, list_id, 1);
}

void HitCounters::increment_by(int64_t rule_id, std::optional<int64_t> list_id,
                               uint64_t amount) {
    if (amount == 0) {
        return;
    }
    const Key key{rule_id, list_id};
    Shard& shard = shard_for(key);
    std::lock_guard<std::mutex> lock(shard.mutex);
    auto [it, inserted] = shard.counts.try_emplace(key, 0);
    (void)inserted;
    it->second += amount;
}

std::vector<HitEntry> HitCounters::snapshot() const {
    std::vector<HitEntry> rows;
    for (const auto& shard_ptr : shards_) {
        const Shard& shard = *shard_ptr;
        std::lock_guard<std::mutex> lock(shard.mutex);
        for (const auto& [key, count] : shard.counts) {
            if (count > 0) {
                rows.push_back(HitEntry{key.rule_id, key.list_id, count});
            }
        }
    }
    std::sort(rows.begin(), rows.end(), [](const HitEntry& left, const HitEntry& right) {
        if (left.rule_id != right.rule_id) {
            return left.rule_id < right.rule_id;
        }
        if (!left.list_id.has_value() && !right.list_id.has_value()) {
            return false;
        }
        if (!left.list_id.has_value()) {
            return true;
        }
        if (!right.list_id.has_value()) {
            return false;
        }
        return *left.list_id < *right.list_id;
    });
    return rows;
}

uint64_t HitCounters::total() const {
    uint64_t sum = 0;
    for (const auto& shard_ptr : shards_) {
        const Shard& shard = *shard_ptr;
        std::lock_guard<std::mutex> lock(shard.mutex);
        for (const auto& [key, count] : shard.counts) {
            (void)key;
            sum += count;
        }
    }
    return sum;
}

void HitCounters::reset() {
    for (const auto& shard_ptr : shards_) {
        Shard& shard = *shard_ptr;
        std::lock_guard<std::mutex> lock(shard.mutex);
        shard.counts.clear();
    }
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    const auto rule_id = json::as_i64(json::member(request, "ruleId"));
    const auto list_id = json::as_i64(json::member(request, "listId"));
    if (*op == "hit.increment") {
        if (!rule_id.has_value()) {
            return std::nullopt;
        }
        const auto count = json::as_u64(json::member(request, "count"));
        const uint64_t amount =
            (count.has_value() && *count > 0) ? *count : static_cast<uint64_t>(1);
        global_counters().increment_by(*rule_id, list_id, amount);
        json::Value answer = json::Value::object();
        answer["ok"] = true;
        return answer;
    }
    if (*op == "hit.snapshot") {
        json::Value items = json::Value::array();
        for (const auto& entry : global_counters().snapshot()) {
            items.push_back(entry_json(entry));
        }
        json::Value answer = json::Value::object();
        answer["items"] = std::move(items);
        return answer;
    }
    if (*op == "hit.total") {
        json::Value answer = json::Value::object();
        answer["total"] = global_counters().total();
        return answer;
    }
    if (*op == "hit.reset") {
        global_counters().reset();
        json::Value answer = json::Value::object();
        answer["ok"] = true;
        return answer;
    }
    return std::nullopt;
}

}  // namespace diting::hit
