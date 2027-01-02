#pragma once

#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <vector>

namespace diting::rule_core {

class Reader {
  public:
    explicit Reader(const std::vector<uint8_t>& data);
    explicit Reader(std::string_view data);

    std::optional<uint8_t> u8();
    std::optional<uint32_t> u32();
    std::optional<int32_t> i32();
    std::optional<int64_t> i64();
    std::optional<std::string_view> blob();
    std::optional<std::string> string();
    std::optional<std::optional<std::string>> optional_string();
    bool finish() const;
    bool is_empty() const;

  private:
    std::optional<const uint8_t*> take(size_t count);

    const uint8_t* data_ = nullptr;
    size_t size_ = 0;
    size_t offset_ = 0;
};

class Writer {
  public:
    void u8(uint8_t value);
    void u32(uint32_t value);
    void i32(int32_t value);
    void i64(int64_t value);
    void blob(std::string_view value);
    void string(std::string_view value);
    const std::vector<uint8_t>& bytes() const;
    std::vector<uint8_t> into_vec();

  private:
    std::vector<uint8_t> data_;
};

}  // namespace diting::rule_core
