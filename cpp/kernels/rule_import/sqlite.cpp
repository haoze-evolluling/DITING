#include "kernels/rule_import/sqlite.hpp"

#include <climits>
#include <cstddef>
#include <string>
#include <utility>

namespace diting::rule_import {
namespace {

std::string errmsg_from_handle(sqlite3* db, int code) {
    if (db == nullptr || sqlite3_errcode(db) != code) {
        const char* text = sqlite3_errstr(code);
        if (text != nullptr) {
            return std::string(text);
        }
        return "Error code " + std::to_string(code) + ": unknown error";
    }
    const char* text = sqlite3_errmsg(db);
    return text == nullptr ? std::string() : std::string(text);
}

std::string check_error(int code) {
    const char* text = sqlite3_errstr(code);
    return "Error code " + std::to_string(code) + ": " + (text == nullptr ? "" : text);
}

std::string error_with_offset(sqlite3* db, int code, std::string_view sql) {
    if (db == nullptr) {
        return check_error(code);
    }
    const std::string message = errmsg_from_handle(db, code);
    if ((code & 0xff) == SQLITE_ERROR) {
        const int offset = sqlite3_error_offset(db);
        if (offset >= 0) {
            return message + " in " + std::string(sql) + " at offset " + std::to_string(offset);
        }
    }
    return message;
}

}  // namespace

Connection Connection::open_readwrite(const std::string& path) {
    if (path.find('\0') != std::string::npos) {
        throw SqliteError("nul byte found in provided data");
    }
    sqlite3* db = nullptr;
    const int flags = SQLITE_OPEN_READWRITE | SQLITE_OPEN_EXRESCODE;
    const int rc = sqlite3_open_v2(path.c_str(), &db, flags, nullptr);
    if (rc != SQLITE_OK) {
        std::string message;
        if (db == nullptr) {
            message = path;
        } else {
            message = errmsg_from_handle(db, rc);
            if ((rc & 0xff) == SQLITE_CANTOPEN) {
                message += ": " + path;
            }
            sqlite3_close(db);
        }
        throw SqliteError(message);
    }
    const int busy = sqlite3_busy_timeout(db, 5000);
    if (busy != SQLITE_OK) {
        const std::string message = errmsg_from_handle(db, busy);
        sqlite3_close(db);
        throw SqliteError(message);
    }
    return Connection(db);
}

Connection::~Connection() {
    if (db_ != nullptr) {
        sqlite3_close(db_);
        db_ = nullptr;
    }
}

Connection::Connection(Connection&& other) noexcept : db_(other.db_) { other.db_ = nullptr; }

Connection& Connection::operator=(Connection&& other) noexcept {
    if (this != &other) {
        if (db_ != nullptr) {
            sqlite3_close(db_);
        }
        db_ = other.db_;
        other.db_ = nullptr;
    }
    return *this;
}

void Connection::busy_timeout(int milliseconds) {
    const int rc = sqlite3_busy_timeout(db_, milliseconds);
    if (rc != SQLITE_OK) {
        throw SqliteError(errmsg_from_handle(db_, rc));
    }
}

void Connection::set_no_ckpt_on_close(bool enabled) {
    int value = 0;
    const int rc =
        sqlite3_db_config(db_, SQLITE_DBCONFIG_NO_CKPT_ON_CLOSE, enabled ? 1 : 0, &value);
    if (rc != SQLITE_OK) {
        throw SqliteError(check_error(rc));
    }
}

void Connection::execute_batch(std::string_view sql) {
    size_t offset = 0;
    while (offset < sql.size()) {
        const std::string_view remaining = sql.substr(offset);
        if (remaining.empty()) {
            break;
        }
        sqlite3_stmt* stmt = nullptr;
        const char* tail = nullptr;
        const char* start = remaining.data();
        const size_t raw_length = remaining.size();
        if (raw_length >= static_cast<size_t>(INT_MAX)) {
            throw SqliteError(check_error(SQLITE_TOOBIG));
        }
        const int length = static_cast<int>(raw_length);
        const int rc = sqlite3_prepare_v3(db_, start, length, 0, &stmt, &tail);
        if (rc != SQLITE_OK) {
            throw SqliteError(error_with_offset(db_, rc, remaining));
        }
        size_t consumed = 0;
        if (tail != nullptr) {
            const ptrdiff_t delta = tail - start;
            if (delta > 0 && delta < static_cast<ptrdiff_t>(length)) {
                consumed = static_cast<size_t>(delta);
            }
        }
        if (stmt != nullptr) {
            const int step_rc = sqlite3_step(stmt);
            sqlite3_finalize(stmt);
            if (step_rc != SQLITE_ROW && step_rc != SQLITE_DONE) {
                throw SqliteError(errmsg_from_handle(db_, step_rc));
            }
        }
        if (consumed == 0 || consumed >= remaining.size()) {
            break;
        }
        offset += consumed;
    }
}

bool Connection::is_autocommit() const { return sqlite3_get_autocommit(db_) != 0; }

Statement::Statement(Connection& connection, std::string_view sql) : db_(connection.handle()) {
    const char* start = sql.empty() ? "" : sql.data();
    if (sql.size() >= static_cast<size_t>(INT_MAX)) {
        throw SqliteError(check_error(SQLITE_TOOBIG));
    }
    const int length = static_cast<int>(sql.size());
    sqlite3_stmt* stmt = nullptr;
    const int rc = sqlite3_prepare_v3(db_, start, length, 0, &stmt, nullptr);
    if (rc != SQLITE_OK) {
        throw SqliteError(error_with_offset(db_, rc, sql));
    }
    stmt_ = stmt;
}

Statement::~Statement() {
    if (stmt_ != nullptr) {
        sqlite3_finalize(stmt_);
        stmt_ = nullptr;
    }
}

Statement::Statement(Statement&& other) noexcept : db_(other.db_), stmt_(other.stmt_) {
    other.db_ = nullptr;
    other.stmt_ = nullptr;
}

Statement& Statement::operator=(Statement&& other) noexcept {
    if (this != &other) {
        if (stmt_ != nullptr) {
            sqlite3_finalize(stmt_);
        }
        db_ = other.db_;
        stmt_ = other.stmt_;
        other.db_ = nullptr;
        other.stmt_ = nullptr;
    }
    return *this;
}

void Statement::bind(const std::vector<rule_store::SqlArg>& args) {
    const int expected = sqlite3_bind_parameter_count(stmt_);
    size_t index = 0;
    for (const auto& arg : args) {
        ++index;
        if (index > static_cast<size_t>(expected)) {
            break;
        }
        int rc = SQLITE_OK;
        switch (arg.kind) {
            case rule_store::SqlArg::Kind::Null:
                rc = sqlite3_bind_null(stmt_, static_cast<int>(index));
                break;
            case rule_store::SqlArg::Kind::Int:
                rc = sqlite3_bind_int64(stmt_, static_cast<int>(index), arg.int_value);
                break;
            case rule_store::SqlArg::Kind::Text: {
                if (arg.text_value.size() >= static_cast<size_t>(INT_MAX)) {
                    throw SqliteError(check_error(SQLITE_TOOBIG));
                }
                const char* data = arg.text_value.empty() ? "" : arg.text_value.data();
                rc = sqlite3_bind_text(stmt_, static_cast<int>(index), data,
                                       static_cast<int>(arg.text_value.size()), SQLITE_TRANSIENT);
                break;
            }
        }
        if (rc != SQLITE_OK) {
            throw SqliteError(errmsg_from_handle(db_, rc));
        }
    }
    if (index != static_cast<size_t>(expected)) {
        throw SqliteError("Wrong number of parameters passed to query. Got " +
                          std::to_string(index) + ", needed " + std::to_string(expected));
    }
}

int64_t Statement::execute() {
    const int step_rc = sqlite3_step(stmt_);
    const int reset_rc = sqlite3_reset(stmt_);
    if (step_rc == SQLITE_ROW) {
        throw SqliteError("Execute returned results - did you mean to call query?");
    }
    if (step_rc == SQLITE_DONE) {
        if (reset_rc != SQLITE_OK) {
            throw SqliteError(errmsg_from_handle(db_, reset_rc));
        }
        return static_cast<int64_t>(sqlite3_changes64(db_));
    }
    throw SqliteError(errmsg_from_handle(db_, step_rc));
}

bool Statement::step() {
    const int rc = sqlite3_step(stmt_);
    if (rc == SQLITE_ROW) {
        return true;
    }
    if (rc == SQLITE_DONE) {
        return false;
    }
    throw SqliteError(errmsg_from_handle(db_, rc));
}

int64_t Statement::column_i64(int index) {
    const int type = sqlite3_column_type(stmt_, index);
    if (type == SQLITE_INTEGER) {
        return sqlite3_column_int64(stmt_, index);
    }
    const char* type_name = "Null";
    switch (type) {
        case SQLITE_NULL:
            type_name = "Null";
            break;
        case SQLITE_INTEGER:
            type_name = "Integer";
            break;
        case SQLITE_FLOAT:
            type_name = "Real";
            break;
        case SQLITE_TEXT:
            type_name = "Text";
            break;
        case SQLITE_BLOB:
            type_name = "Blob";
            break;
        default:
            type_name = "Null";
            break;
    }
    const char* name = sqlite3_column_name(stmt_, index);
    throw SqliteError("Invalid column type " + std::string(type_name) +
                      " at index: " + std::to_string(index) + ", name: " +
                      (name == nullptr ? std::string() : std::string(name)));
}

Transaction::Transaction(Connection& connection) : connection_(&connection) {
    try {
        connection_->execute_batch("BEGIN DEFERRED");
    } catch (...) {
        connection_ = nullptr;
        throw;
    }
}

Transaction::~Transaction() {
    if (connection_ == nullptr || committed_) {
        return;
    }
    try {
        if (!connection_->is_autocommit()) {
            connection_->execute_batch("ROLLBACK");
        }
    } catch (...) {
    }
}

void Transaction::commit() {
    connection_->execute_batch("COMMIT");
    committed_ = true;
}

}  // namespace diting::rule_import
