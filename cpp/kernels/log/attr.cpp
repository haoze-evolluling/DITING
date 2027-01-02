#include "kernels/log/attr.hpp"

#include "kernels/log/wrap.hpp"

namespace diting::log {

bool is_known_uid(int32_t uid) noexcept { return uid > 0; }

std::optional<int32_t> Attr::lookup_uid(const FlowKey& key, int64_t now_ms) {
    std::lock_guard<std::mutex> lock(flows_mutex_);
    const auto cached = flows_.get(key);
    if (!cached.has_value()) {
        return std::nullopt;
    }
    const int64_t ttl =
        is_known_uid(cached->uid) ? kFlowCacheTtlMs : kFlowNegativeCacheTtlMs;
    if (wrapping_sub(now_ms, cached->timestamp) < ttl) {
        return cached->uid;
    }
    return std::nullopt;
}

void Attr::store_uid(FlowKey key, int32_t uid, int64_t now_ms) {
    std::lock_guard<std::mutex> lock(flows_mutex_);
    flows_.put(std::move(key), CachedUid{uid, now_ms});
}

PackageLookup Attr::lookup_package(int32_t uid) {
    if (!is_known_uid(uid)) {
        return PackageLookup{PackageLookup::Kind::NotKnown, {}};
    }
    std::lock_guard<std::mutex> lock(packages_mutex_);
    const auto name = packages_.get(uid);
    if (name.has_value()) {
        return PackageLookup{PackageLookup::Kind::Hit, *name};
    }
    return PackageLookup{PackageLookup::Kind::Miss, {}};
}

void Attr::store_package(int32_t uid, std::string_view name) {
    if (name.empty()) {
        return;
    }
    std::lock_guard<std::mutex> lock(packages_mutex_);
    packages_.put(uid, std::string(name));
}

void Attr::clear() {
    {
        std::lock_guard<std::mutex> lock(flows_mutex_);
        flows_.clear();
    }
    {
        std::lock_guard<std::mutex> lock(packages_mutex_);
        packages_.clear();
    }
}

uint32_t Attr::flow_len() const {
    std::lock_guard<std::mutex> lock(flows_mutex_);
    return static_cast<uint32_t>(flows_.len());
}

uint32_t Attr::package_len() const {
    std::lock_guard<std::mutex> lock(packages_mutex_);
    return static_cast<uint32_t>(packages_.len());
}

}  // namespace diting::log
