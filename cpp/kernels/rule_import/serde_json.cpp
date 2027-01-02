#include "kernels/rule_import/serde_json.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <limits>
#include <string>
#include <utility>

namespace diting::rule_import {
namespace {

struct ParseFailure {
    std::string message;
};

size_t utf8_valid_up_to(std::string_view bytes) {
    const auto byte_at = [&](size_t index) {
        return static_cast<unsigned char>(bytes[index]);
    };
    const size_t size = bytes.size();
    size_t index = 0;
    while (index < size) {
        const unsigned char lead = byte_at(index);
        if (lead < 0x80) {
            ++index;
            continue;
        }
        size_t length = 0;
        if (lead >= 0xC2 && lead <= 0xDF) {
            length = 2;
            if (index + 1 >= size) {
                return index;
            }
            if ((byte_at(index + 1) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead == 0xE0) {
            length = 3;
            if (index + 2 >= size) {
                return index;
            }
            if (byte_at(index + 1) < 0xA0 || byte_at(index + 1) > 0xBF ||
                (byte_at(index + 2) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead >= 0xE1 && lead <= 0xEC) {
            length = 3;
            if (index + 2 >= size) {
                return index;
            }
            if ((byte_at(index + 1) & 0xC0) != 0x80 || (byte_at(index + 2) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead == 0xED) {
            length = 3;
            if (index + 2 >= size) {
                return index;
            }
            if (byte_at(index + 1) < 0x80 || byte_at(index + 1) > 0x9F ||
                (byte_at(index + 2) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead >= 0xEE && lead <= 0xEF) {
            length = 3;
            if (index + 2 >= size) {
                return index;
            }
            if ((byte_at(index + 1) & 0xC0) != 0x80 || (byte_at(index + 2) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead == 0xF0) {
            length = 4;
            if (index + 3 >= size) {
                return index;
            }
            if (byte_at(index + 1) < 0x90 || byte_at(index + 1) > 0xBF ||
                (byte_at(index + 2) & 0xC0) != 0x80 || (byte_at(index + 3) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead >= 0xF1 && lead <= 0xF3) {
            length = 4;
            if (index + 3 >= size) {
                return index;
            }
            if ((byte_at(index + 1) & 0xC0) != 0x80 || (byte_at(index + 2) & 0xC0) != 0x80 ||
                (byte_at(index + 3) & 0xC0) != 0x80) {
                return index;
            }
        } else if (lead == 0xF4) {
            length = 4;
            if (index + 3 >= size) {
                return index;
            }
            if (byte_at(index + 1) < 0x80 || byte_at(index + 1) > 0x8F ||
                (byte_at(index + 2) & 0xC0) != 0x80 || (byte_at(index + 3) & 0xC0) != 0x80) {
                return index;
            }
        } else {
            return index;
        }
        index += length;
    }
    return size;
}

void push_utf8(std::string& out, uint32_t codepoint) {
    if (codepoint < 0x80) {
        out.push_back(static_cast<char>(codepoint));
    } else if (codepoint < 0x800) {
        out.push_back(static_cast<char>(0xC0 | (codepoint >> 6)));
        out.push_back(static_cast<char>(0x80 | (codepoint & 0x3F)));
    } else if (codepoint < 0x10000) {
        out.push_back(static_cast<char>(0xE0 | (codepoint >> 12)));
        out.push_back(static_cast<char>(0x80 | ((codepoint >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (codepoint & 0x3F)));
    } else {
        out.push_back(static_cast<char>(0xF0 | (codepoint >> 18)));
        out.push_back(static_cast<char>(0x80 | ((codepoint >> 12) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | ((codepoint >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (codepoint & 0x3F)));
    }
}

struct ParserNumber {
    enum class Kind { U64, I64, F64 };
    Kind kind = Kind::U64;
    uint64_t unsigned_value = 0;
    int64_t signed_value = 0;
    double float_value = 0.0;
};

class Parser {
  public:
    explicit Parser(std::string_view input) : input_(input) {}

    json::Value parse() {
        const auto peeked = parse_whitespace();
        if (!peeked.has_value()) {
            fail_peek("EOF while parsing a value");
        }
        json::Value value = parse_value();
        const auto trailing = parse_whitespace();
        if (trailing.has_value()) {
            fail_peek("trailing characters");
        }
        return value;
    }

  private:
    static constexpr const char* kEofValue = "EOF while parsing a value";
    static constexpr const char* kEofObject = "EOF while parsing an object";
    static constexpr const char* kEofList = "EOF while parsing a list";
    static constexpr const char* kEofString = "EOF while parsing a string";
    static constexpr const char* kExpectedValue = "expected value";
    static constexpr const char* kExpectedIdent = "expected ident";
    static constexpr const char* kInvalidNumber = "invalid number";
    static constexpr const char* kNumberOutOfRange = "number out of range";
    static constexpr const char* kInvalidEscape = "invalid escape";
    static constexpr const char* kInvalidUnicode = "invalid unicode code point";
    static constexpr const char* kControlCharacter =
        "control character (\\u0000-\\u001F) found while parsing a string";
    static constexpr const char* kExpectedColon = "expected `:`";
    static constexpr const char* kExpectedListCommaOrEnd = "expected `,` or `]`";
    static constexpr const char* kExpectedObjectCommaOrEnd = "expected `,` or `}`";
    static constexpr const char* kKeyMustBeAString = "key must be a string";
    static constexpr const char* kTrailingComma = "trailing comma";
    static constexpr const char* kLoneSurrogate = "lone leading surrogate in hex escape";
    static constexpr const char* kUnexpectedEndHex = "unexpected end of hex escape";
    static constexpr const char* kRecursionLimit = "recursion limit exceeded";

    std::pair<size_t, size_t> position_of_index(size_t index) const {
        size_t line = 1;
        size_t line_start = 0;
        const size_t limit = std::min(index, input_.size());
        for (size_t i = 0; i < limit; ++i) {
            if (input_[i] == '\n') {
                ++line;
                line_start = i + 1;
            }
        }
        return {line, limit - line_start};
    }

    [[noreturn]] void fail_at(size_t index, const char* code) const {
        const auto [line, column] = position_of_index(index);
        throw ParseFailure{std::string(code) + " at line " + std::to_string(line) +
                           " column " + std::to_string(column)};
    }

    [[noreturn]] void fail_here(const char* code) const { fail_at(index_, code); }

    [[noreturn]] void fail_peek(const char* code) const {
        fail_at(std::min(input_.size(), index_ + 1), code);
    }

    [[noreturn]] void fail_at_position(const char* code, size_t line, size_t column) const {
        throw ParseFailure{std::string(code) + " at line " + std::to_string(line) +
                           " column " + std::to_string(column)};
    }

    std::optional<unsigned char> peek() const {
        if (index_ >= input_.size()) {
            return std::nullopt;
        }
        return static_cast<unsigned char>(input_[index_]);
    }

    unsigned char peek_or_null() const {
        const auto value = peek();
        return value.has_value() ? *value : 0;
    }

    std::optional<unsigned char> next_char() {
        if (index_ >= input_.size()) {
            return std::nullopt;
        }
        return static_cast<unsigned char>(input_[index_++]);
    }

    unsigned char next_or_eof() {
        if (index_ >= input_.size()) {
            fail_here(kEofString);
        }
        return static_cast<unsigned char>(input_[index_++]);
    }

    unsigned char peek_or_eof() const {
        if (index_ >= input_.size()) {
            fail_here(kEofString);
        }
        return static_cast<unsigned char>(input_[index_]);
    }

    void eat_char() { ++index_; }

    std::optional<unsigned char> parse_whitespace() {
        for (;;) {
            const auto next = peek();
            if (next.has_value() &&
                (*next == ' ' || *next == '\n' || *next == '\t' || *next == '\r')) {
                eat_char();
                continue;
            }
            return next;
        }
    }

    void parse_ident(std::string_view ident) {
        for (const char expected : ident) {
            const auto next = next_char();
            if (!next.has_value()) {
                fail_here(kEofValue);
            }
            if (*next != static_cast<unsigned char>(expected)) {
                fail_here(kExpectedIdent);
            }
        }
    }

    void validate_string(std::string_view bytes) const {
        const size_t valid_up_to = utf8_valid_up_to(bytes);
        if (valid_up_to == bytes.size()) {
            return;
        }
        const auto [line, column] = position_of_index(index_);
        const size_t delta = bytes.size() - valid_up_to;
        const size_t adjusted = column > delta ? column - delta : 0;
        fail_at_position(kInvalidUnicode, line, adjusted);
    }

    uint16_t decode_hex_escape() {
        unsigned char digits[4];
        for (auto& digit : digits) {
            digit = next_or_eof();
        }
        const auto value_of = [](unsigned char ch) -> int {
            if (ch >= '0' && ch <= '9') {
                return ch - '0';
            }
            if (ch >= 'A' && ch <= 'F') {
                return ch - 'A' + 10;
            }
            if (ch >= 'a' && ch <= 'f') {
                return ch - 'a' + 10;
            }
            return -1;
        };
        int value = 0;
        for (const unsigned char digit : digits) {
            const int part = value_of(digit);
            if (part < 0) {
                fail_here(kInvalidEscape);
            }
            value = (value << 4) | part;
        }
        return static_cast<uint16_t>(value);
    }

    void parse_unicode_escape(std::string& scratch) {
        uint16_t n = decode_hex_escape();
        if (n >= 0xDC00 && n <= 0xDFFF) {
            fail_here(kLoneSurrogate);
        }
        for (;;) {
            if (n < 0xD800 || n > 0xDBFF) {
                push_utf8(scratch, n);
                return;
            }
            const uint16_t leading = n;
            if (peek_or_eof() == '\\') {
                eat_char();
            } else {
                eat_char();
                fail_here(kUnexpectedEndHex);
            }
            if (peek_or_eof() == 'u') {
                eat_char();
            } else {
                eat_char();
                fail_here(kUnexpectedEndHex);
            }
            const uint16_t trailing = decode_hex_escape();
            if (trailing < 0xDC00 || trailing > 0xDFFF) {
                fail_here(kLoneSurrogate);
            }
            const uint32_t codepoint =
                ((((static_cast<uint32_t>(leading) - 0xD800u) << 10) |
                  (static_cast<uint32_t>(trailing) - 0xDC00u)) +
                 0x10000u);
            push_utf8(scratch, codepoint);
            return;
        }
    }

    void parse_escape(std::string& scratch) {
        const unsigned char ch = next_or_eof();
        switch (ch) {
            case '"':
                scratch.push_back('"');
                break;
            case '\\':
                scratch.push_back('\\');
                break;
            case '/':
                scratch.push_back('/');
                break;
            case 'b':
                scratch.push_back('\x08');
                break;
            case 'f':
                scratch.push_back('\x0c');
                break;
            case 'n':
                scratch.push_back('\n');
                break;
            case 'r':
                scratch.push_back('\r');
                break;
            case 't':
                scratch.push_back('\t');
                break;
            case 'u':
                parse_unicode_escape(scratch);
                break;
            default:
                fail_here(kInvalidEscape);
        }
    }

    std::string parse_string() {
        std::string scratch;
        size_t start = index_;
        bool has_escape = false;
        for (;;) {
            while (index_ < input_.size()) {
                const unsigned char ch = static_cast<unsigned char>(input_[index_]);
                if (ch == '"' || ch == '\\' || ch < 0x20) {
                    break;
                }
                ++index_;
            }
            if (index_ == input_.size()) {
                fail_here(kEofString);
            }
            const unsigned char ch = static_cast<unsigned char>(input_[index_]);
            if (ch == '"') {
                if (!has_escape) {
                    const std::string_view raw = input_.substr(start, index_ - start);
                    ++index_;
                    validate_string(raw);
                    return std::string(raw);
                }
                scratch.append(input_.substr(start, index_ - start));
                ++index_;
                validate_string(scratch);
                return scratch;
            }
            if (ch == '\\') {
                scratch.append(input_.substr(start, index_ - start));
                has_escape = true;
                ++index_;
                parse_escape(scratch);
                start = index_;
                continue;
            }
            ++index_;
            fail_here(kControlCharacter);
        }
    }

    json::Value parse_value() {
        const auto peeked = parse_whitespace();
        if (!peeked.has_value()) {
            fail_peek(kEofValue);
        }
        const unsigned char ch = *peeked;
        if (ch == 'n') {
            eat_char();
            parse_ident("ull");
            return json::Value(nullptr);
        }
        if (ch == 't') {
            eat_char();
            parse_ident("rue");
            return json::Value(true);
        }
        if (ch == 'f') {
            eat_char();
            parse_ident("alse");
            return json::Value(false);
        }
        if (ch == '-') {
            eat_char();
            return number_to_json(parse_any_number(false));
        }
        if (ch >= '0' && ch <= '9') {
            return number_to_json(parse_any_number(true));
        }
        if (ch == '"') {
            eat_char();
            return json::Value(parse_string());
        }
        if (ch == '[') {
            if (depth_ + 1 >= 128) {
                fail_peek(kRecursionLimit);
            }
            eat_char();
            ++depth_;
            json::Value result = parse_array();
            --depth_;
            return result;
        }
        if (ch == '{') {
            if (depth_ + 1 >= 128) {
                fail_peek(kRecursionLimit);
            }
            eat_char();
            ++depth_;
            json::Value result = parse_object();
            --depth_;
            return result;
        }
        fail_peek(kExpectedValue);
    }

    json::Value parse_array() {
        json::Value result = json::Value::array();
        bool first = true;
        for (;;) {
            const auto peeked = parse_whitespace();
            if (!peeked.has_value()) {
                fail_peek(kEofList);
            }
            if (*peeked == ']') {
                eat_char();
                return result;
            }
            if (first) {
                first = false;
            } else if (*peeked == ',') {
                eat_char();
                const auto next = parse_whitespace();
                if (!next.has_value()) {
                    fail_peek(kEofValue);
                }
                if (*next == ']') {
                    fail_peek(kTrailingComma);
                }
            } else {
                fail_peek(kExpectedListCommaOrEnd);
            }
            result.push_back(parse_value());
        }
    }

    json::Value parse_object() {
        json::Value result = json::Value::object();
        bool first = true;
        for (;;) {
            const auto peeked = parse_whitespace();
            if (!peeked.has_value()) {
                fail_peek(kEofObject);
            }
            if (*peeked == '}') {
                eat_char();
                return result;
            }
            if (first) {
                first = false;
                if (*peeked != '"') {
                    fail_peek(kKeyMustBeAString);
                }
            } else if (*peeked == ',') {
                eat_char();
                const auto next = parse_whitespace();
                if (!next.has_value()) {
                    fail_peek(kEofValue);
                }
                if (*next == '}') {
                    fail_peek(kTrailingComma);
                }
                if (*next != '"') {
                    fail_peek(kKeyMustBeAString);
                }
            } else {
                fail_peek(kExpectedObjectCommaOrEnd);
            }
            eat_char();
            std::string key = parse_string();
            parse_object_colon();
            json::Value value = parse_value();
            result[key] = std::move(value);
        }
    }

    void parse_object_colon() {
        const auto peeked = parse_whitespace();
        if (!peeked.has_value()) {
            fail_peek(kEofObject);
        }
        if (*peeked != ':') {
            fail_peek(kExpectedColon);
        }
        eat_char();
    }

    static bool overflows_mul_add(uint64_t value, uint64_t digit) {
        return value > (std::numeric_limits<uint64_t>::max() - digit) / 10;
    }

    static json::Value number_to_json(const ParserNumber& number) {
        switch (number.kind) {
            case ParserNumber::Kind::U64:
                return json::Value(number.unsigned_value);
            case ParserNumber::Kind::I64:
                return json::Value(number.signed_value);
            case ParserNumber::Kind::F64:
                return json::Value(number.float_value);
        }
        return json::Value(nullptr);
    }

    ParserNumber parse_any_number(bool positive) { return parse_integer(positive); }

    ParserNumber parse_integer(bool positive) {
        const auto next = next_char();
        if (!next.has_value()) {
            fail_here(kEofValue);
        }
        const unsigned char first = *next;
        if (first == '0') {
            const unsigned char after = peek_or_null();
            if (after >= '0' && after <= '9') {
                fail_peek(kInvalidNumber);
            }
            return parse_number(positive, 0);
        }
        if (first >= '1' && first <= '9') {
            uint64_t significand = static_cast<uint64_t>(first - '0');
            for (;;) {
                const unsigned char digit = peek_or_null();
                if (digit >= '0' && digit <= '9') {
                    const uint64_t value = static_cast<uint64_t>(digit - '0');
                    if (overflows_mul_add(significand, value)) {
                        ParserNumber result;
                        result.kind = ParserNumber::Kind::F64;
                        result.float_value = parse_long_integer(positive, significand);
                        return result;
                    }
                    eat_char();
                    significand = significand * 10 + value;
                } else {
                    return parse_number(positive, significand);
                }
            }
        }
        fail_here(kInvalidNumber);
    }

    ParserNumber parse_number(bool positive, uint64_t significand) {
        ParserNumber result;
        const unsigned char next = peek_or_null();
        if (next == '.') {
            result.kind = ParserNumber::Kind::F64;
            result.float_value = parse_decimal(positive, significand, 0);
            return result;
        }
        if (next == 'e' || next == 'E') {
            result.kind = ParserNumber::Kind::F64;
            result.float_value = parse_exponent(positive, significand, 0);
            return result;
        }
        if (positive) {
            result.kind = ParserNumber::Kind::U64;
            result.unsigned_value = significand;
            return result;
        }
        const uint64_t negative_bits = 0 - significand;
        int64_t negative = 0;
        std::memcpy(&negative, &negative_bits, sizeof(negative));
        if (negative >= 0) {
            result.kind = ParserNumber::Kind::F64;
            result.float_value = -static_cast<double>(significand);
            return result;
        }
        result.kind = ParserNumber::Kind::I64;
        result.signed_value = negative;
        return result;
    }

    double f64_from_parts(bool positive, uint64_t significand, int32_t exponent) {
        double value = static_cast<double>(significand);
        for (;;) {
            if (exponent >= -308 && exponent <= 308) {
                const double power = std::pow(10.0, static_cast<double>(exponent));
                if (exponent >= 0) {
                    value *= power;
                    if (std::isinf(value)) {
                        fail_here(kNumberOutOfRange);
                    }
                } else {
                    value /= power;
                }
                break;
            }
            if (value == 0.0) {
                break;
            }
            if (exponent >= 0) {
                fail_here(kNumberOutOfRange);
            }
            value /= 1e308;
            exponent += 308;
        }
        return positive ? value : -value;
    }

    double parse_decimal(bool positive, uint64_t significand, int32_t exponent_before_decimal) {
        eat_char();
        int32_t exponent_after_decimal = 0;
        for (;;) {
            const unsigned char ch = peek_or_null();
            if (ch < '0' || ch > '9') {
                break;
            }
            const uint64_t digit = static_cast<uint64_t>(ch - '0');
            if (overflows_mul_add(significand, digit)) {
                const int32_t exponent = exponent_before_decimal + exponent_after_decimal;
                return parse_decimal_overflow(positive, significand, exponent);
            }
            eat_char();
            significand = significand * 10 + digit;
            --exponent_after_decimal;
        }
        if (exponent_after_decimal == 0) {
            if (peek().has_value()) {
                fail_peek(kInvalidNumber);
            }
            fail_peek(kEofValue);
        }
        const int32_t exponent = exponent_before_decimal + exponent_after_decimal;
        const unsigned char next = peek_or_null();
        if (next == 'e' || next == 'E') {
            return parse_exponent(positive, significand, exponent);
        }
        return f64_from_parts(positive, significand, exponent);
    }

    double parse_decimal_overflow(bool positive, uint64_t significand, int32_t exponent) {
        for (;;) {
            const unsigned char ch = peek_or_null();
            if (ch < '0' || ch > '9') {
                break;
            }
            eat_char();
        }
        const unsigned char next = peek_or_null();
        if (next == 'e' || next == 'E') {
            return parse_exponent(positive, significand, exponent);
        }
        return f64_from_parts(positive, significand, exponent);
    }

    double parse_exponent(bool positive, uint64_t significand, int32_t starting_exponent) {
        eat_char();
        bool positive_exponent = true;
        const unsigned char sign = peek_or_null();
        if (sign == '+') {
            eat_char();
        } else if (sign == '-') {
            eat_char();
            positive_exponent = false;
        }
        const auto next = next_char();
        if (!next.has_value()) {
            fail_here(kEofValue);
        }
        if (*next < '0' || *next > '9') {
            fail_here(kInvalidNumber);
        }
        int32_t exponent = static_cast<int32_t>(*next - '0');
        for (;;) {
            const unsigned char ch = peek_or_null();
            if (ch < '0' || ch > '9') {
                break;
            }
            eat_char();
            const int32_t digit = static_cast<int32_t>(ch - '0');
            if (exponent > (std::numeric_limits<int32_t>::max() - digit) / 10) {
                return parse_exponent_overflow(positive, significand == 0, positive_exponent);
            }
            exponent = exponent * 10 + digit;
        }
        int32_t final_exponent = 0;
        if (positive_exponent) {
            if (starting_exponent > std::numeric_limits<int32_t>::max() - exponent) {
                final_exponent = std::numeric_limits<int32_t>::max();
            } else {
                final_exponent = starting_exponent + exponent;
            }
        } else {
            if (starting_exponent < std::numeric_limits<int32_t>::min() + exponent) {
                final_exponent = std::numeric_limits<int32_t>::min();
            } else {
                final_exponent = starting_exponent - exponent;
            }
        }
        return f64_from_parts(positive, significand, final_exponent);
    }

    double parse_exponent_overflow(bool positive, bool zero_significand, bool positive_exponent) {
        if (!zero_significand && positive_exponent) {
            fail_here(kNumberOutOfRange);
        }
        for (;;) {
            const unsigned char ch = peek_or_null();
            if (ch < '0' || ch > '9') {
                break;
            }
            eat_char();
        }
        return positive ? 0.0 : -0.0;
    }

    double parse_long_integer(bool positive, uint64_t significand) {
        int32_t exponent = 0;
        for (;;) {
            const unsigned char next = peek_or_null();
            if (next >= '0' && next <= '9') {
                eat_char();
                ++exponent;
            } else if (next == '.') {
                return parse_decimal(positive, significand, exponent);
            } else if (next == 'e' || next == 'E') {
                return parse_exponent(positive, significand, exponent);
            } else {
                return f64_from_parts(positive, significand, exponent);
            }
        }
    }

    std::string_view input_;
    size_t index_ = 0;
    size_t depth_ = 0;
};

}  // namespace

std::optional<json::Value> parse_serde_json(std::string_view input, std::string& error) {
    try {
        Parser parser(input);
        json::Value value = parser.parse();
        error.clear();
        return value;
    } catch (const ParseFailure& failure) {
        error = failure.message;
        return std::nullopt;
    } catch (...) {
        error = "invalid JSON";
        return std::nullopt;
    }
}


bool valid_utf8(std::string_view text) { return utf8_valid_up_to(text) == text.size(); }

}  // namespace diting::rule_import
