#include "kernels/rule_core/models.hpp"

#include <utility>

namespace diting::rule_core {

CategorizedLine CategorizedLine::invalid() {
    CategorizedLine line;
    line.invalid_count = 1;
    return line;
}

CategorizedLine CategorizedLine::invalid_n(uint32_t count) {
    CategorizedLine line;
    line.invalid_count = count;
    return line;
}

CategorizedLine CategorizedLine::unsupported() {
    CategorizedLine line;
    line.unsupported_count = 1;
    return line;
}

CategorizedLine CategorizedLine::ignored() {
    CategorizedLine line;
    line.ignored_count = 1;
    return line;
}

CategorizedLine CategorizedLine::badfiltered(std::string key) {
    CategorizedLine line;
    line.badfilter_keys.insert(std::move(key));
    return line;
}

bool CategorizedLine::is_empty() const {
    return block_rules.empty() && allow_rules.empty() && rewrite_rules.empty() &&
           url_block_rules.empty() && url_allow_rules.empty() && cosmetic_rules.empty() &&
           scriptlet_rules.empty() && removeparam_rules.empty() && ip_rules.empty();
}

size_t CategorizedRules::size() const {
    return block_rules.size() + allow_rules.size() + rewrite_rules.size() +
           url_block_rules.size() + url_allow_rules.size() + cosmetic_rules.size() +
           scriptlet_rules.size() + removeparam_rules.size() + ip_rules.size();
}

bool CategorizedRules::is_empty() const {
    return size() == 0;
}

}  // namespace diting::rule_core
