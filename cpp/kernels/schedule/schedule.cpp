#include "kernels/schedule/schedule.hpp"

#include <algorithm>
#include <limits>
#include <unordered_map>
#include <utility>
#include <vector>

#include "common/json_payload.hpp"
#include "kernels/schedule/civil.hpp"
#include "kernels/schedule/cron.hpp"

namespace diting::schedule {
namespace {

enum class Cadence { Interval, Daily, EveryOtherDay, Cron, Window, Pause };

Cadence cadence_from(const json::Value* value) {
    const auto text = json::as_str(value);
    if (!text.has_value()) {
        return Cadence::Interval;
    }
    if (*text == "daily") {
        return Cadence::Daily;
    }
    if (*text == "every_other_day") {
        return Cadence::EveryOtherDay;
    }
    if (*text == "cron") {
        return Cadence::Cron;
    }
    if (*text == "window") {
        return Cadence::Window;
    }
    if (*text == "pause") {
        return Cadence::Pause;
    }
    return Cadence::Interval;
}

std::vector<std::pair<int64_t, int64_t>> records(const json::Value& request) {
    std::vector<std::pair<int64_t, int64_t>> entries;
    const json::Value* list = payload::list(request, "records");
    if (list == nullptr) {
        return entries;
    }
    entries.reserve(list->size());
    for (const auto& record : *list) {
        entries.emplace_back(payload::integer_or(record, "id", 0),
                             payload::integer_or(record, "lastAttemptAt", 0));
    }
    return entries;
}

struct SlotPlan {
    Cadence cadence = Cadence::Interval;
    int64_t interval_hours = 24;
    int64_t since_ms = 0;
    int64_t now_ms = 0;
    int64_t now_day = 0;
    int64_t since_before_day = 0;
    std::unordered_map<int64_t, int64_t> slots;
    int64_t anchor_day = 0;

    std::optional<int64_t> slot(int64_t day) const {
        const auto it = slots.find(day);
        if (it == slots.end()) {
            return std::nullopt;
        }
        return it->second;
    }

    bool is_slot_day(int64_t day) const {
        switch (cadence) {
            case Cadence::Daily:
                return true;
            case Cadence::EveryOtherDay:
                return rem_euclid(sat_sub(day, anchor_day), 2) == 0;
            default:
                return false;
        }
    }

    std::optional<int64_t> latest_slot_at(int64_t now) const {
        for (int64_t offset = 0; offset < 3; ++offset) {
            const int64_t day = sat_sub(now_day, offset);
            if (!is_slot_day(day)) {
                continue;
            }
            if (const auto value = slot(day); value.has_value() && *value <= now) {
                return value;
            }
        }
        return std::nullopt;
    }

    std::optional<int64_t> next_slot_after(int64_t from) const {
        const int64_t start = now_ms < since_ms ? since_before_day : now_day;
        for (int64_t offset = 0; offset < 6; ++offset) {
            const int64_t day = sat_add(start, offset);
            if (!is_slot_day(day)) {
                continue;
            }
            const auto value = slot(day);
            if (!value.has_value()) {
                return std::nullopt;
            }
            if (*value > from) {
                return value;
            }
        }
        return std::nullopt;
    }

    bool is_due(int64_t last_attempt_at) const {
        if (last_attempt_at <= 0) {
            return true;
        }
        if (cadence == Cadence::Interval) {
            const int64_t interval_ms = sat_mul(interval_hours, kHourMs);
            return sat_sub(now_ms, last_attempt_at) >= interval_ms;
        }
        const auto latest = latest_slot_at(now_ms);
        return latest.has_value() && *latest >= since_ms && last_attempt_at < *latest;
    }
};

std::optional<SlotPlan> build_slot_plan(const json::Value& request, Cadence cadence) {
    SlotPlan plan;
    plan.cadence = cadence;
    plan.since_ms = payload::integer_or(request, "sinceMs", 0);
    plan.now_ms = payload::integer_or(request, "nowMs", 0);
    const auto now_day = payload::integer(request, "nowDay");
    if (!now_day.has_value()) {
        return std::nullopt;
    }
    plan.now_day = *now_day;
    const int64_t since_day = payload::integer(request, "sinceDay").value_or(0);
    plan.since_before_day = payload::integer(request, "sinceBeforeDay").value_or(since_day);
    if (const json::Value* slot_list = payload::list(request, "slots"); slot_list != nullptr) {
        for (const auto& entry : *slot_list) {
            const auto day = payload::integer(entry, "day");
            const auto ms = payload::integer(entry, "ms");
            if (!day.has_value() || !ms.has_value()) {
                return std::nullopt;
            }
            plan.slots[*day] = *ms;
        }
    }
    if (plan.since_ms <= 0) {
        plan.anchor_day = 0;
    } else {
        const auto since_slot = plan.slot(since_day);
        const int64_t since_slot_ms = since_slot.has_value()
                                          ? *since_slot
                                          : std::numeric_limits<int64_t>::min();
        if (since_slot_ms >= plan.since_ms) {
            plan.anchor_day = since_day;
        } else {
            plan.anchor_day = sat_add(since_day, 1);
        }
    }
    plan.interval_hours = payload::integer_or(request, "intervalHours", 24);
    return plan;
}

json::Value make_answer(std::vector<int64_t> due, std::optional<int64_t> next_due,
                        bool window_active) {
    json::Value answer = json::Value::object();
    json::Value due_array = json::Value::array();
    for (const int64_t id : due) {
        due_array.push_back(id);
    }
    answer["due"] = std::move(due_array);
    if (next_due.has_value()) {
        answer["nextDueAt"] = *next_due;
    } else {
        answer["nextDueAt"] = nullptr;
    }
    answer["windowActive"] = window_active;
    return answer;
}

std::optional<json::Value> eval_slots(const json::Value& request, Cadence cadence,
                                      int64_t now_ms) {
    const auto plan = build_slot_plan(request, cadence);
    if (!plan.has_value()) {
        return std::nullopt;
    }
    const auto entries = records(request);
    std::vector<int64_t> due;
    for (const auto& [id, last] : entries) {
        if (plan->is_due(last)) {
            due.push_back(id);
        }
    }
    std::optional<int64_t> next_due;
    if (entries.empty()) {
        next_due = std::nullopt;
    } else if (!due.empty()) {
        next_due = now_ms;
    } else {
        int64_t next = 0;
        if (cadence == Cadence::Interval) {
            const int64_t interval_ms = sat_mul(plan->interval_hours, kHourMs);
            int64_t earliest = sat_add(now_ms, interval_ms);
            for (const auto& entry : entries) {
                const int64_t due_at = sat_add(entry.second, interval_ms);
                if (due_at < earliest) {
                    earliest = due_at;
                }
            }
            next = earliest;
        } else {
            const auto slot = plan->next_slot_after(now_ms);
            if (!slot.has_value()) {
                return std::nullopt;
            }
            next = *slot;
        }
        next_due = next;
    }
    return make_answer(std::move(due), next_due, false);
}

std::optional<json::Value> eval_cron(const json::Value& request, int64_t now_ms) {
    const auto cron_text = payload::text(request, "cron");
    if (!cron_text.has_value()) {
        return std::nullopt;
    }
    const auto cron = Cron::parse(*cron_text);
    if (!cron.has_value()) {
        return std::nullopt;
    }
    const auto entries = records(request);
    const auto latest = cron->latest_at_or_before(now_ms);
    std::vector<int64_t> due;
    for (const auto& [id, last] : entries) {
        if (last <= 0 || (latest.has_value() && *latest > last)) {
            due.push_back(id);
        }
    }
    std::optional<int64_t> next_due;
    if (entries.empty()) {
        next_due = std::nullopt;
    } else if (!due.empty()) {
        next_due = now_ms;
    } else {
        const auto next = cron->next_after(now_ms);
        if (!next.has_value()) {
            return std::nullopt;
        }
        next_due = *next;
    }
    return make_answer(std::move(due), next_due, false);
}

bool in_window(int64_t minute_of_day, int64_t start, int64_t end) {
    if (start < end) {
        return minute_of_day >= start && minute_of_day < end;
    }
    if (start > end) {
        return minute_of_day >= start || minute_of_day < end;
    }
    return false;
}

std::optional<json::Value> eval_window(const json::Value& request, int64_t now_ms) {
    const auto start = payload::integer(request, "windowStartMinutes");
    const auto end = payload::integer(request, "windowEndMinutes");
    if (!start.has_value() || !end.has_value()) {
        return std::nullopt;
    }
    const Civil civil_now = split(now_ms);
    const bool active = in_window(civil_now.minute_of_day, *start, *end);
    const int64_t start_today = epoch_ms(civil_now.days, *start);
    const bool overnight_and_before_end = *start > *end && civil_now.minute_of_day < *end;
    int64_t window_start = 0;
    if (overnight_and_before_end) {
        window_start = sat_sub(start_today, kDayMs);
    } else if (*start <= civil_now.minute_of_day) {
        window_start = start_today;
    } else {
        window_start = sat_sub(start_today, kDayMs);
    }
    const auto entries = records(request);
    std::vector<int64_t> due;
    for (const auto& [id, last] : entries) {
        const bool is_due = last <= 0 ? active : (active && last < window_start);
        if (is_due) {
            due.push_back(id);
        }
    }
    std::optional<int64_t> next_due;
    if (entries.empty()) {
        next_due = std::nullopt;
    } else if (!due.empty()) {
        next_due = now_ms;
    } else {
        const int64_t next_open = start_today > now_ms ? start_today : sat_add(start_today, kDayMs);
        next_due = next_open;
    }
    return make_answer(std::move(due), next_due, active);
}

std::optional<json::Value> eval_pause(const json::Value& request, int64_t now_ms) {
    const auto until = payload::integer(request, "pauseUntilMs");
    if (!until.has_value()) {
        return std::nullopt;
    }
    const bool paused = now_ms < *until;
    const auto entries = records(request);
    std::vector<int64_t> due;
    for (const auto& [id, last] : entries) {
        const bool is_due = paused ? false : (last < *until || last <= 0);
        if (is_due) {
            due.push_back(id);
        }
    }
    std::optional<int64_t> next_due;
    if (entries.empty()) {
        next_due = std::nullopt;
    } else if (!due.empty()) {
        next_due = now_ms;
    } else if (paused) {
        next_due = *until;
    } else {
        next_due = std::nullopt;
    }
    return make_answer(std::move(due), next_due, false);
}

}  // namespace

std::optional<json::Value> evaluate(const json::Value& request) {
    const Cadence cadence = cadence_from(json::member(request, "schedule"));
    const int64_t now_ms = payload::integer_or(request, "nowMs", 0);
    switch (cadence) {
        case Cadence::Cron:
            return eval_cron(request, now_ms);
        case Cadence::Window:
            return eval_window(request, now_ms);
        case Cadence::Pause:
            return eval_pause(request, now_ms);
        default:
            return eval_slots(request, cadence, now_ms);
    }
}

std::optional<json::Value> handle_operation(const json::Value& request) {
    const auto op = json::as_str(json::member(request, "op"));
    if (!op.has_value()) {
        return std::nullopt;
    }
    if (*op == "schedule.evaluate") {
        return evaluate(request);
    }
    if (*op == "schedule.rules") {
        const int64_t now_ms = json::as_i64(json::member(request, "nowMs")).value_or(0);
        return evaluate_rules(now_ms, request);
    }
    return std::nullopt;
}

json::Value evaluate_rules(int64_t now_ms, const json::Value& document) {
    const int64_t now_day = split(now_ms).days;
    json::Value due = json::Value::array();
    std::optional<int64_t> next;
    bool window_active = false;
    if (const json::Value* rules = payload::list(document, "rules"); rules != nullptr) {
        for (const auto& rule : *rules) {
            const json::Value* id_field = json::member(rule, "id");
            const json::Value id = id_field != nullptr ? *id_field : json::Value(nullptr);
            json::Value request = json::Value::object();
            if (rule.is_object()) {
                request = rule;
            } else if (!rule.is_null()) {
                continue;
            }
            const json::Value* kind = json::member(rule, "kind");
            request["schedule"] = kind != nullptr ? *kind : json::Value("interval");
            request["nowMs"] = now_ms;
            request["nowDay"] = now_day;
            const json::Value* last = json::member(rule, "lastAttemptAt");
            json::Value record = json::Value::object();
            record["id"] = id;
            record["lastAttemptAt"] = last != nullptr ? *last : json::Value(0);
            json::Value records_value = json::Value::array();
            records_value.push_back(std::move(record));
            request["records"] = std::move(records_value);
            const auto answer = evaluate(request);
            if (!answer.has_value()) {
                continue;
            }
            const json::Value* due_field = json::member(*answer, "due");
            if (due_field != nullptr && due_field->is_array() && !due_field->empty()) {
                due.push_back(id);
            }
            if (const auto moment = json::as_i64(json::member(*answer, "nextDueAt"));
                moment.has_value()) {
                next = next.has_value() ? std::min(*next, *moment) : *moment;
            }
            if (json::as_bool(json::member(*answer, "windowActive")).value_or(false)) {
                window_active = true;
            }
        }
    }
    json::Value result = json::Value::object();
    result["due"] = std::move(due);
    if (next.has_value()) {
        result["nextDueAt"] = *next;
    } else {
        result["nextDueAt"] = nullptr;
    }
    result["windowActive"] = window_active;
    return result;
}

}  // namespace diting::schedule
