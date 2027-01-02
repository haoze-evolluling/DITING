#pragma once

#include <cstdint>
#include <optional>
#include <string_view>
#include <vector>

#include "kernels/schedule/civil.hpp"

namespace diting::schedule {

class Cron {
  public:
    static std::optional<Cron> parse(std::string_view expression);

    bool matches(const Civil& civil) const noexcept;
    std::optional<int64_t> next_after(int64_t from_ms) const noexcept;
    std::optional<int64_t> latest_at_or_before(int64_t now_ms) const noexcept;

  private:
    std::vector<bool> minutes_;
    std::vector<bool> hours_;
    std::vector<bool> days_of_month_;
    std::vector<bool> months_;
    std::vector<bool> days_of_week_;
};

}  // namespace diting::schedule
