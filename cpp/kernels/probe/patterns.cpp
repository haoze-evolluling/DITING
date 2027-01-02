#include "kernels/probe/patterns.hpp"

#include <cmath>
#include <cstdint>
#include <cstring>
#include <limits>
#include <string>
#include <vector>

#include "common/unicode.hpp"

namespace diting::probe {

namespace {

struct BigUint {
    std::vector<uint32_t> limbs;

    void trim() {
        while (!limbs.empty() && limbs.back() == 0) {
            limbs.pop_back();
        }
    }

    bool is_zero() const { return limbs.empty(); }

    size_t bit_length() const {
        if (limbs.empty()) {
            return 0;
        }
        uint32_t top = limbs.back();
        size_t bits = 0;
        while (top != 0) {
            ++bits;
            top >>= 1;
        }
        return (limbs.size() - 1) * 32 + bits;
    }

    void mul_small(uint32_t factor) {
        if (factor == 0 || limbs.empty()) {
            if (factor == 0) {
                limbs.clear();
            }
            return;
        }
        uint64_t carry = 0;
        for (auto& limb : limbs) {
            const uint64_t current = static_cast<uint64_t>(limb) * factor + carry;
            limb = static_cast<uint32_t>(current);
            carry = current >> 32;
        }
        while (carry != 0) {
            limbs.push_back(static_cast<uint32_t>(carry));
            carry >>= 32;
        }
    }

    void add_small(uint32_t value) {
        uint64_t carry = value;
        size_t index = 0;
        while (carry != 0) {
            if (index == limbs.size()) {
                limbs.push_back(0);
            }
            const uint64_t current = static_cast<uint64_t>(limbs[index]) + carry;
            limbs[index] = static_cast<uint32_t>(current);
            carry = current >> 32;
            ++index;
        }
    }
};

BigUint big_from_decimal(std::string_view digits) {
    BigUint value;
    for (const char digit : digits) {
        value.mul_small(10);
        value.add_small(static_cast<uint32_t>(digit - '0'));
    }
    value.trim();
    return value;
}

BigUint big_pow10(size_t exponent) {
    BigUint value;
    value.add_small(1);
    for (size_t index = 0; index < exponent; ++index) {
        value.mul_small(10);
    }
    return value;
}

BigUint big_shl(const BigUint& value, size_t bits) {
    if (value.is_zero() || bits == 0) {
        return value;
    }
    const size_t words = bits / 32;
    const unsigned shift = static_cast<unsigned>(bits % 32);
    BigUint result;
    result.limbs.assign(value.limbs.size() + words + (shift != 0 ? 1 : 0), 0);
    if (shift == 0) {
        for (size_t index = 0; index < value.limbs.size(); ++index) {
            result.limbs[index + words] = value.limbs[index];
        }
    } else {
        uint64_t carry = 0;
        for (size_t index = 0; index < value.limbs.size(); ++index) {
            const uint64_t current =
                (static_cast<uint64_t>(value.limbs[index]) << shift) | carry;
            result.limbs[index + words] = static_cast<uint32_t>(current);
            carry = current >> 32;
        }
        if (carry != 0) {
            result.limbs[value.limbs.size() + words] = static_cast<uint32_t>(carry);
        }
    }
    result.trim();
    return result;
}

int big_compare(const BigUint& left, const BigUint& right) {
    if (left.limbs.size() != right.limbs.size()) {
        return left.limbs.size() < right.limbs.size() ? -1 : 1;
    }
    for (size_t index = left.limbs.size(); index-- > 0;) {
        if (left.limbs[index] != right.limbs[index]) {
            return left.limbs[index] < right.limbs[index] ? -1 : 1;
        }
    }
    return 0;
}

void big_sub_assign(BigUint& left, const BigUint& right) {
    int64_t borrow = 0;
    for (size_t index = 0; index < left.limbs.size(); ++index) {
        const int64_t lhs = static_cast<int64_t>(left.limbs[index]);
        const int64_t rhs = static_cast<int64_t>(
            index < right.limbs.size() ? right.limbs[index] : 0);
        int64_t difference = lhs - rhs - borrow;
        if (difference < 0) {
            difference += static_cast<int64_t>(1) << 32;
            borrow = 1;
        } else {
            borrow = 0;
        }
        left.limbs[index] = static_cast<uint32_t>(difference);
    }
    left.trim();
}

uint64_t big_div_rem_small_quotient(BigUint& numerator, const BigUint& denominator) {
    if (big_compare(numerator, denominator) < 0) {
        return 0;
    }
    const size_t shift = numerator.bit_length() - denominator.bit_length();
    uint64_t quotient = 0;
    for (int bit = static_cast<int>(shift); bit >= 0; --bit) {
        const BigUint scaled = big_shl(denominator, static_cast<size_t>(bit));
        if (big_compare(numerator, scaled) >= 0) {
            big_sub_assign(numerator, scaled);
            quotient |= static_cast<uint64_t>(1) << bit;
        }
    }
    return quotient;
}

double double_from_bits(uint64_t bits) {
    double value = 0.0;
    std::memcpy(&value, &bits, sizeof(value));
    return value;
}

}  // namespace

bool is_space_byte(char value) {
    return value == ' ' || value == '\t' || value == '\n' || value == '\x0B' ||
           value == '\x0C' || value == '\r';
}

bool is_space_cp(char32_t cp) {
    return cp == U' ' || cp == U'\t' || cp == U'\n' || cp == 0x0B || cp == 0x0C ||
           cp == U'\r';
}

bool is_line_terminator_cp(char32_t cp) {
    return cp == U'\n' || cp == U'\r' || cp == 0x85 || cp == 0x2028 || cp == 0x2029;
}

bool is_any_cp(char32_t cp) {
    return !is_line_terminator_cp(cp);
}

size_t line_limit(std::string_view text, size_t start) {
    size_t pos = start;
    while (pos < text.size()) {
        const size_t before = pos;
        char32_t cp = 0;
        diting::unicode::decode_next(text, pos, cp);
        if (is_line_terminator_cp(cp)) {
            return before;
        }
    }
    return text.size();
}

std::optional<TimeMatch> find_time_after(std::string_view text, size_t start, size_t limit) {
    if (start >= limit) {
        return std::nullopt;
    }
    for (size_t position = start; position < limit; ++position) {
        if (text.size() - position < 5 || text.compare(position, 5, "time=") != 0) {
            continue;
        }
        const size_t value_start = position + 5;
        size_t value_end = value_start;
        while (value_end < text.size()) {
            const char byte = text[value_end];
            if (!((byte >= '0' && byte <= '9') || byte == '.')) {
                break;
            }
            ++value_end;
        }
        if (value_end == value_start) {
            continue;
        }
        size_t after_spaces = value_end;
        while (after_spaces < text.size() && is_space_byte(text[after_spaces])) {
            ++after_spaces;
        }
        if (text.size() - after_spaces < 2 || text.compare(after_spaces, 2, "ms") != 0) {
            continue;
        }
        return TimeMatch{text.substr(value_start, value_end - value_start), after_spaces + 2};
    }
    return std::nullopt;
}

std::optional<ReplyPrefix> match_reply_prefix_at(std::string_view text, size_t start) {
    if (text.size() - start < 4 || text.compare(start, 4, "from") != 0) {
        return std::nullopt;
    }
    size_t pos = start + 4;
    const size_t spaces_start = pos;
    while (pos < text.size() && is_space_byte(text[pos])) {
        ++pos;
    }
    if (pos == spaces_start) {
        return std::nullopt;
    }
    const size_t run_start = pos;
    while (pos < text.size() && !is_space_byte(text[pos])) {
        ++pos;
    }
    const size_t run_end = pos;
    if (run_end == text.size() || run_end < run_start + 2 || text[run_end - 1] != ':') {
        return std::nullopt;
    }
    const std::string_view address = text.substr(run_start, run_end - run_start - 1);
    if (!is_space_byte(text[run_end])) {
        return std::nullopt;
    }
    pos = run_end;
    while (pos < text.size() && is_space_byte(text[pos])) {
        ++pos;
    }
    if (text.size() - pos >= 8 && text.compare(pos, 8, "icmp_seq") == 0) {
        pos += 8;
    } else if (text.size() - pos >= 3 && text.compare(pos, 3, "seq") == 0) {
        pos += 3;
    } else {
        return std::nullopt;
    }
    if (pos >= text.size() || text[pos] != '=') {
        return std::nullopt;
    }
    pos += 1;
    const size_t digits_start = pos;
    while (pos < text.size() && text[pos] >= '0' && text[pos] <= '9') {
        ++pos;
    }
    if (pos == digits_start) {
        return std::nullopt;
    }
    const std::string_view sequence = text.substr(digits_start, pos - digits_start);
    return ReplyPrefix{address, sequence, pos, line_limit(text, pos)};
}

std::optional<int32_t> parse_i32_text(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    uint64_t value = 0;
    bool overflow = false;
    for (const char byte : text) {
        if (byte < '0' || byte > '9') {
            return std::nullopt;
        }
        if (!overflow) {
            value = value * 10 + static_cast<uint64_t>(byte - '0');
            if (value > static_cast<uint64_t>(std::numeric_limits<int32_t>::max())) {
                overflow = true;
            }
        }
    }
    if (overflow) {
        return std::nullopt;
    }
    return static_cast<int32_t>(value);
}

std::optional<double> parse_f64_text(std::string_view text) {
    if (text.empty()) {
        return std::nullopt;
    }
    size_t dots = 0;
    bool has_digit = false;
    bool seen_dot = false;
    size_t integer_digits = 0;
    for (const char byte : text) {
        if (byte == '.') {
            ++dots;
            seen_dot = true;
        } else if (byte >= '0' && byte <= '9') {
            has_digit = true;
            if (!seen_dot) {
                ++integer_digits;
            }
        } else {
            return std::nullopt;
        }
    }
    if (dots > 1 || !has_digit) {
        return std::nullopt;
    }

    std::string digits;
    digits.reserve(text.size());
    for (const char byte : text) {
        if (byte != '.') {
            digits.push_back(byte);
        }
    }

    size_t first_nonzero = 0;
    while (first_nonzero < digits.size() && digits[first_nonzero] == '0') {
        ++first_nonzero;
    }
    if (first_nonzero == digits.size()) {
        return 0.0;
    }

    const int64_t exponent10 =
        static_cast<int64_t>(integer_digits) - 1 - static_cast<int64_t>(first_nonzero);
    if (exponent10 >= 309) {
        return std::numeric_limits<double>::infinity();
    }
    if (exponent10 <= -325) {
        return 0.0;
    }

    constexpr size_t kMaxSignificantDigits = 800;
    const size_t available = digits.size() - first_nonzero;
    const size_t keep = available < kMaxSignificantDigits ? available : kMaxSignificantDigits;
    std::string significant = digits.substr(first_nonzero, keep);
    if (available > keep) {
        bool nonzero_tail = false;
        for (size_t index = first_nonzero + keep; index < digits.size(); ++index) {
            if (digits[index] != '0') {
                nonzero_tail = true;
                break;
            }
        }
        if (nonzero_tail) {
            significant.push_back('1');
        }
    }

    const int64_t decimal_shift =
        exponent10 - static_cast<int64_t>(significant.size() - 1);
    size_t fraction_digits = 0;
    if (decimal_shift >= 0) {
        significant.append(static_cast<size_t>(decimal_shift), '0');
    } else {
        fraction_digits = static_cast<size_t>(-decimal_shift);
    }

    BigUint numerator_value = big_from_decimal(significant);
    if (numerator_value.is_zero()) {
        return 0.0;
    }
    const BigUint denominator_value = big_pow10(fraction_digits);

    const size_t numerator_bits = numerator_value.bit_length();
    const size_t denominator_bits = denominator_value.bit_length();
    int64_t binary_exponent = 0;
    if (numerator_bits >= denominator_bits) {
        const size_t difference = numerator_bits - denominator_bits;
        const BigUint scaled = big_shl(denominator_value, difference);
        binary_exponent = big_compare(numerator_value, scaled) >= 0
                              ? static_cast<int64_t>(difference)
                              : static_cast<int64_t>(difference) - 1;
    } else {
        const size_t difference = denominator_bits - numerator_bits;
        const BigUint scaled = big_shl(numerator_value, difference);
        binary_exponent = big_compare(scaled, denominator_value) >= 0
                              ? -static_cast<int64_t>(difference)
                              : -static_cast<int64_t>(difference) - 1;
    }

    if (binary_exponent > 1023) {
        return std::numeric_limits<double>::infinity();
    }
    if (binary_exponent < -1075) {
        return 0.0;
    }

    if (binary_exponent >= -1022) {
        const int64_t shift = 52 - binary_exponent;
        BigUint scaled_numerator;
        BigUint scaled_denominator;
        if (shift >= 0) {
            scaled_numerator = big_shl(numerator_value, static_cast<size_t>(shift));
            scaled_denominator = denominator_value;
        } else {
            scaled_numerator = numerator_value;
            scaled_denominator = big_shl(denominator_value, static_cast<size_t>(-shift));
        }
        uint64_t mantissa = big_div_rem_small_quotient(scaled_numerator, scaled_denominator);
        const BigUint twice_remainder = big_shl(scaled_numerator, 1);
        const int comparison = big_compare(twice_remainder, scaled_denominator);
        if (comparison > 0 || (comparison == 0 && (mantissa & 1ULL) != 0)) {
            ++mantissa;
        }
        if (mantissa == (uint64_t(1) << 53)) {
            mantissa >>= 1;
            ++binary_exponent;
        }
        if (binary_exponent > 1023) {
            return std::numeric_limits<double>::infinity();
        }
        const uint64_t exponent_bits = static_cast<uint64_t>(binary_exponent + 1023);
        const uint64_t fraction_bits = mantissa - (uint64_t(1) << 52);
        return double_from_bits((exponent_bits << 52) | fraction_bits);
    }

    BigUint scaled_numerator = big_shl(numerator_value, 1074);
    const BigUint scaled_denominator = denominator_value;
    uint64_t mantissa = big_div_rem_small_quotient(scaled_numerator, scaled_denominator);
    const BigUint twice_remainder = big_shl(scaled_numerator, 1);
    const int comparison = big_compare(twice_remainder, scaled_denominator);
    if (comparison > 0 || (comparison == 0 && (mantissa & 1ULL) != 0)) {
        ++mantissa;
    }
    if (mantissa == (uint64_t(1) << 52)) {
        return double_from_bits(uint64_t(1) << 52);
    }
    return double_from_bits(mantissa);
}

}  // namespace diting::probe
