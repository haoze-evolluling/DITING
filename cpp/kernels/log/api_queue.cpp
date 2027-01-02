#include "kernels/log/api.hpp"

#include <algorithm>

#include "kernels/log/payload.hpp"

namespace diting::log::api {
namespace {

constexpr size_t kMaxRowsPerPayload = 65'536;

std::optional<std::vector<std::vector<uint8_t>>> read_rows(Reader& reader) {
    const auto count = reader.u32();
    if (!count) return std::nullopt;
    std::vector<std::vector<uint8_t>> rows;
    rows.reserve(std::min<size_t>(*count, kMaxRowsPerPayload));
    for (uint32_t index = 0; index < *count; ++index) {
        const auto blob = reader.blob();
        if (!blob) return std::nullopt;
        rows.emplace_back(blob->begin(), blob->end());
    }
    return rows;
}

std::vector<uint8_t> submit_answer(const Queue& queue, const std::optional<Submit>& outcome) {
    Writer writer;
    if (!outcome.has_value()) {
        writer.u8(0);
    } else {
        writer.u8(1);
        writer.u32(outcome->overflow);
        writer.u8(outcome->batch_full ? 1 : 0);
        writer.i64(outcome->flush_delay_ms(queue.settings()));
    }
    return std::move(writer).into_vec();
}

}  // namespace

std::optional<std::vector<uint8_t>> queue_submit(Queue& queue, std::string_view payload,
                                                 int64_t now_ms) {
    Reader reader(payload);
    const auto blob = reader.blob();
    if (!blob || !reader.finish()) {
        return std::nullopt;
    }
    std::vector<uint8_t> row(blob->begin(), blob->end());
    return submit_answer(queue, queue.submit(std::move(row), now_ms));
}

std::optional<std::vector<uint8_t>> queue_submit_many(Queue& queue, std::string_view payload,
                                                      int64_t now_ms) {
    Reader reader(payload);
    auto rows = read_rows(reader);
    if (!rows || !reader.finish()) {
        return std::nullopt;
    }
    return submit_answer(queue, queue.submit_many(std::move(*rows), now_ms));
}

std::vector<uint8_t> queue_take(Queue& queue) {
    auto rows = queue.take();
    if (!rows.has_value()) {
        return {0};
    }
    size_t capacity = 1 + 4;
    for (const auto& row : *rows) {
        capacity += 4 + row.size();
    }
    Writer writer(capacity);
    writer.u8(1);
    writer.u32(static_cast<uint32_t>(rows->size()));
    for (const auto& row : *rows) {
        const std::string_view view =
            row.empty() ? std::string_view{}
                        : std::string_view(reinterpret_cast<const char*>(row.data()), row.size());
        writer.blob(view);
    }
    return std::move(writer).into_vec();
}

std::optional<uint32_t> queue_requeue(Queue& queue, std::string_view payload) {
    Reader reader(payload);
    auto rows = read_rows(reader);
    if (!rows || !reader.finish()) {
        return std::nullopt;
    }
    return queue.requeue(std::move(*rows));
}

}  // namespace diting::log::api
