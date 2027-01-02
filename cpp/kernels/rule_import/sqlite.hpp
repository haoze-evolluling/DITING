#pragma once

#include <cstdint>
#include <stdexcept>
#include <string>
#include <string_view>
#include <vector>

#include <sqlite3.h>

#include "kernels/rule_store/import.hpp"

namespace diting::rule_import {

struct SqliteError : std::runtime_error {
    using std::runtime_error::runtime_error;
};

class Connection {
  public:
    static Connection open_readwrite(const std::string& path);

    Connection() = default;
    ~Connection();
    Connection(Connection&& other) noexcept;
    Connection& operator=(Connection&& other) noexcept;
    Connection(const Connection&) = delete;
    Connection& operator=(const Connection&) = delete;

    sqlite3* handle() const { return db_; }
    void busy_timeout(int milliseconds);
    void set_no_ckpt_on_close(bool enabled);
    void execute_batch(std::string_view sql);
    bool is_autocommit() const;

  private:
    explicit Connection(sqlite3* db) : db_(db) {}
    sqlite3* db_ = nullptr;
};

class Statement {
  public:
    Statement(Connection& connection, std::string_view sql);
    ~Statement();
    Statement(Statement&& other) noexcept;
    Statement& operator=(Statement&& other) noexcept;
    Statement(const Statement&) = delete;
    Statement& operator=(const Statement&) = delete;

    void bind(const std::vector<rule_store::SqlArg>& args);
    int64_t execute();
    bool step();
    int64_t column_i64(int index);

  private:
    sqlite3* db_ = nullptr;
    sqlite3_stmt* stmt_ = nullptr;
};

class Transaction {
  public:
    explicit Transaction(Connection& connection);
    ~Transaction();
    Transaction(const Transaction&) = delete;
    Transaction& operator=(const Transaction&) = delete;

    Connection& connection() { return *connection_; }
    void commit();

  private:
    Connection* connection_ = nullptr;
    bool committed_ = false;
};

}  // namespace diting::rule_import
