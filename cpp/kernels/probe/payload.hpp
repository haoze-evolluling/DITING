#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::probe {

class Reader {
public:
    explicit Reader(const std::vector<uint8_t>& data);
    Reader(const uint8_t* data, size_t length);

    std::optional<uint8_t> u8();
    std::optional<uint16_t> u16();
    std::optional<uint32_t> u32();
    std::optional<int32_t> i32();
    std::optional<int64_t> i64();
    std::optional<double> f64();
    std::optional<std::string_view> bytes(size_t count);
    std::optional<std::string> string();
    bool finish() const;

private:
    bool take(size_t count, size_t& offset);

    const uint8_t* data_ = nullptr;
    size_t length_ = 0;
    size_t offset_ = 0;
};

class Writer {
public:
    void u8(uint8_t value);
    void u16(uint16_t value);
    void u32(uint32_t value);
    void i32(int32_t value);
    void i64(int64_t value);
    void f64(double value);
    void bytes(const uint8_t* data, size_t length);
    void string(std::string_view value);
    std::vector<uint8_t> take();

private:
    std::vector<uint8_t> data_;
};

}  // namespace diting::probe
