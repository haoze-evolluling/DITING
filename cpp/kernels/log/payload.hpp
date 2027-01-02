#pragma once

#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::log {

class Reader {
  public:
    explicit Reader(std::string_view data) noexcept : data_(data) {}

    std::optional<uint8_t> u8() noexcept;
    std::optional<uint16_t> u16() noexcept;
    std::optional<uint32_t> u32() noexcept;
    std::optional<int32_t> i32() noexcept;
    std::optional<int64_t> i64() noexcept;
    std::optional<double> f64() noexcept;
    std::optional<std::string_view> bytes(size_t count) noexcept;
    std::optional<std::string_view> blob() noexcept;
    std::optional<std::string> string();
    std::optional<std::string_view> text() noexcept;
    std::string_view rest() noexcept;
    bool finish() const noexcept { return offset_ == data_.size(); }

  private:
    std::optional<std::string_view> take(size_t count) noexcept;

    std::string_view data_;
    size_t offset_ = 0;
};

class Writer {
  public:
    Writer() = default;
    explicit Writer(size_t capacity) { data_.reserve(capacity); }

    void u8(uint8_t value);
    void u16(uint16_t value);
    void u32(uint32_t value);
    void i32(int32_t value);
    void i64(int64_t value);
    void f64(double value);
    void bytes(std::string_view value);
    void blob(std::string_view value);
    void string(std::string_view value);

    template <typename Fn>
    void write_blob(Fn&& encode) {
        const size_t prefix = data_.size();
        u32(0);
        const size_t start = data_.size();
        encode(*this);
        const uint32_t length = static_cast<uint32_t>(data_.size() - start);
        data_[prefix] = static_cast<uint8_t>(length >> 24);
        data_[prefix + 1] = static_cast<uint8_t>(length >> 16);
        data_[prefix + 2] = static_cast<uint8_t>(length >> 8);
        data_[prefix + 3] = static_cast<uint8_t>(length);
    }

    std::vector<uint8_t> into_vec() && { return std::move(data_); }
    std::vector<uint8_t> take() { return std::move(data_); }
    size_t size() const noexcept { return data_.size(); }

  private:
    std::vector<uint8_t> data_;
};

}  // namespace diting::log
