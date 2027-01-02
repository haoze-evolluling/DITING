#include "kernels/log/mirror.hpp"

namespace diting::log {

MirrorLayout mirror_layout() noexcept { return MirrorLayout{}; }

MirrorRow project_mirror(MirrorEntry entry) {
    return MirrorRow{std::move(entry), kMirrorEmptyTtlOffsets, {}};
}

}  // namespace diting::log
