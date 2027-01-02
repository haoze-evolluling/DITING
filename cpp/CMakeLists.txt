cmake_minimum_required(VERSION 3.28)
project(diting_cpp LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

if(ANDROID)
  set(DITING_BUILD_TESTS OFF CACHE BOOL "" FORCE)
else()
  option(DITING_BUILD_TESTS "Build host unit and differential tests" ON)
endif()

set(DITING_INCLUDE_DIRS
  ${CMAKE_CURRENT_SOURCE_DIR}
  ${CMAKE_CURRENT_SOURCE_DIR}/third_party
  ${CMAKE_CURRENT_SOURCE_DIR}/third_party/sqlite3
)

if(NOT ANDROID)
  find_package(JNI REQUIRED)
  list(APPEND DITING_INCLUDE_DIRS ${JNI_INCLUDE_DIRS})
endif()

if(MINGW)
  add_compile_options(-static-libgcc -static-libstdc++)
endif()

add_library(diting_common STATIC
  common/unicode.cpp
  common/json.cpp
  common/ffi_abi.cpp
  common/jni_util.cpp
  common/ip_address.cpp
)
target_include_directories(diting_common PUBLIC ${DITING_INCLUDE_DIRS})

add_library(diting_sqlite3_obj OBJECT third_party/sqlite3/sqlite3.c)
target_include_directories(diting_sqlite3_obj PRIVATE third_party/sqlite3)
target_compile_definitions(diting_sqlite3_obj PRIVATE
  SQLITE_CORE
  SQLITE_DEFAULT_FOREIGN_KEYS=1
  SQLITE_ENABLE_API_ARMOR
  SQLITE_ENABLE_COLUMN_METADATA
  SQLITE_ENABLE_DBSTAT_VTAB
  SQLITE_ENABLE_FTS3
  SQLITE_ENABLE_FTS3_PARENTHESIS
  SQLITE_ENABLE_FTS5
  SQLITE_ENABLE_JSON1
  SQLITE_ENABLE_LOAD_EXTENSION=1
  SQLITE_ENABLE_MEMORY_MANAGEMENT
  SQLITE_ENABLE_RTREE
  SQLITE_ENABLE_STAT4
  SQLITE_SOUNDEX
  SQLITE_THREADSAFE=1
  SQLITE_USE_URI
  HAVE_USLEEP=1
  HAVE_ISNAN
  _POSIX_THREAD_SAFE_FUNCTIONS
)
if(ANDROID)
  target_compile_definitions(diting_sqlite3_obj PRIVATE SQLITE_TEMP_STORE=3)
endif()
if(NOT WIN32)
  target_compile_definitions(diting_sqlite3_obj PRIVATE HAVE_LOCALTIME_R)
endif()
set_target_properties(diting_sqlite3_obj PROPERTIES POSITION_INDEPENDENT_CODE ON)

function(diting_kernel_object target)
  add_library(${target} OBJECT ${ARGN})
  target_include_directories(${target} PRIVATE ${DITING_INCLUDE_DIRS})
endfunction()

diting_kernel_object(diting_schedule_core_obj
  kernels/schedule/civil.cpp
  kernels/schedule/cron.cpp
  kernels/schedule/schedule.cpp
  kernels/schedule/ffi.cpp
)
add_library(diting_schedule_core STATIC $<TARGET_OBJECTS:diting_schedule_core_obj>)
target_link_libraries(diting_schedule_core PUBLIC diting_common)

diting_kernel_object(diting_subscription_core_obj
  kernels/subscription/url.cpp
  kernels/subscription/model.cpp
  kernels/subscription/fetch.cpp
  kernels/subscription/health.cpp
  kernels/subscription/subscription.cpp
  kernels/subscription/ffi.cpp
)
add_library(diting_subscription_core STATIC $<TARGET_OBJECTS:diting_subscription_core_obj>)
target_link_libraries(diting_subscription_core PUBLIC diting_schedule_core diting_common)

diting_kernel_object(diting_vpn_config_core_obj
  kernels/vpn/cidr.cpp
  kernels/vpn/route.cpp
  kernels/vpn/start.cpp
  kernels/vpn/watchdog.cpp
  kernels/vpn/jni_bridge.cpp
)
add_library(diting_vpn_config_core STATIC $<TARGET_OBJECTS:diting_vpn_config_core_obj>)
target_link_libraries(diting_vpn_config_core PUBLIC diting_common)

diting_kernel_object(diting_notification_core_obj
  kernels/notification/compose.cpp
  kernels/notification/settings.cpp
  kernels/notification/jni_bridge.cpp
)
add_library(diting_notification_core STATIC $<TARGET_OBJECTS:diting_notification_core_obj>)
target_link_libraries(diting_notification_core PUBLIC diting_common)

diting_kernel_object(diting_event_core_obj
  kernels/event/schema.cpp
  kernels/event/jni_bridge.cpp
)
add_library(diting_event_core STATIC $<TARGET_OBJECTS:diting_event_core_obj>)
target_link_libraries(diting_event_core PUBLIC diting_common)

diting_kernel_object(diting_log_core_obj
  kernels/log/payload.cpp
  kernels/log/row.cpp
  kernels/log/retention.cpp
  kernels/log/crash.cpp
  kernels/log/stats.cpp
  kernels/log/health.cpp
  kernels/log/queue.cpp
  kernels/log/attr.cpp
  kernels/log/traffic.cpp
  kernels/log/capture.cpp
  kernels/log/mirror.cpp
  kernels/log/store.cpp
  kernels/log/runtime_event.cpp
  kernels/log/api_rows.cpp
  kernels/log/api_policy.cpp
  kernels/log/api_queue.cpp
  kernels/log/api_runtime.cpp
  kernels/log/api_state.cpp
  kernels/log/jni_common.cpp
  kernels/log/jni_rows.cpp
  kernels/log/jni_queue.cpp
  kernels/log/jni_state.cpp
  kernels/log/jni_runtime.cpp
)
add_library(diting_log_core STATIC $<TARGET_OBJECTS:diting_log_core_obj>)
target_link_libraries(diting_log_core PUBLIC diting_common)

diting_kernel_object(diting_backup_core_obj
  kernels/backup/groups.cpp
  kernels/backup/value.cpp
  kernels/backup/exporter.cpp
  kernels/backup/export_values.cpp
  kernels/backup/importer.cpp
  kernels/backup/import_lists.cpp
  kernels/backup/import_prefs.cpp
  kernels/backup/import_rules.cpp
  kernels/backup/import_settings.cpp
  kernels/backup/ffi.cpp
)
add_library(diting_backup_core STATIC $<TARGET_OBJECTS:diting_backup_core_obj>)
target_link_libraries(diting_backup_core PUBLIC diting_common)

function(diting_small_c_api_kernel target)
  diting_kernel_object(${target}_obj ${ARGN})
  add_library(${target} STATIC $<TARGET_OBJECTS:${target}_obj>)
  target_link_libraries(${target} PUBLIC diting_common)
endfunction()

diting_small_c_api_kernel(diting_services_core
  kernels/services/services.cpp
  kernels/services/ffi.cpp
)
diting_small_c_api_kernel(diting_app_update_core kernels/app_update/app_update.cpp kernels/app_update/ffi.cpp)
diting_small_c_api_kernel(diting_captive_core kernels/captive/captive.cpp kernels/captive/ffi.cpp)
diting_small_c_api_kernel(diting_leak_core kernels/leak/leak.cpp kernels/leak/ffi.cpp)
diting_small_c_api_kernel(diting_hit_core kernels/hit/hit.cpp kernels/hit/ffi.cpp)
diting_small_c_api_kernel(diting_cleanup_core kernels/cleanup/cleanup.cpp kernels/cleanup/ffi.cpp)
diting_small_c_api_kernel(diting_recognition_core kernels/recognition/recognition.cpp kernels/recognition/ffi.cpp)
diting_small_c_api_kernel(diting_rule_version_core kernels/rule_version/rule_version.cpp kernels/rule_version/ffi.cpp)
diting_small_c_api_kernel(diting_netprofile_core kernels/netprofile/netprofile.cpp kernels/netprofile/ffi.cpp)
diting_small_c_api_kernel(diting_ip_quality_core kernels/ip_quality/ip_quality.cpp kernels/ip_quality/ffi.cpp)
diting_small_c_api_kernel(diting_log_query_core
  kernels/log_query/classify.cpp
  kernels/log_query/rows.cpp
  kernels/log_query/derive.cpp
  kernels/log_query/overview.cpp
  kernels/log_query/sql.cpp
  kernels/log_query/ffi.cpp
)
diting_small_c_api_kernel(diting_agent_core
  kernels/agent/paste.cpp
  kernels/agent/secret.cpp
  kernels/agent/traffic.cpp
  kernels/agent/payload.cpp
  kernels/agent/prompt.cpp
  kernels/agent/api.cpp
  kernels/agent/ffi.cpp
)
diting_small_c_api_kernel(diting_dns_config_core
  kernels/dns_config/protocol.cpp
  kernels/dns_config/presets.cpp
  kernels/dns_config/bootstrap.cpp
  kernels/dns_config/providers.cpp
  kernels/dns_config/upstreams.cpp
  kernels/dns_config/document.cpp
  kernels/dns_config/input.cpp
  kernels/dns_config/ffi.cpp
)
diting_small_c_api_kernel(diting_outbound_proxy_core
  kernels/outbound_proxy/ip.cpp
  kernels/outbound_proxy/config.cpp
  kernels/outbound_proxy/ffi.cpp
  kernels/outbound_proxy/jni_bridge.cpp
)
diting_small_c_api_kernel(diting_probe_core
  kernels/probe/payload.cpp
  kernels/probe/patterns.cpp
  kernels/probe/host.cpp
  kernels/probe/dns.cpp
  kernels/probe/ping.cpp
  kernels/probe/trace.cpp
  kernels/probe/api.cpp
  kernels/probe/jni_bridge.cpp
)
diting_small_c_api_kernel(diting_rule_store_core
  kernels/rule_store/probe.cpp
  kernels/rule_store/rows.cpp
  kernels/rule_store/identity.cpp
  kernels/rule_store/batches.cpp
  kernels/rule_store/import.cpp
  kernels/rule_store/ffi.cpp
)
diting_small_c_api_kernel(diting_rule_core
  kernels/rule_core/models.cpp
  kernels/rule_core/keys.cpp
  kernels/rule_core/payload.cpp
  kernels/rule_core/domain.cpp
  kernels/rule_core/ip.cpp
  kernels/rule_core/hierarchy.cpp
  kernels/rule_core/modifiers.cpp
  kernels/rule_core/line.cpp
  kernels/rule_core/hosts.cpp
  kernels/rule_core/document.cpp
  kernels/rule_core/dtri.cpp
  kernels/rule_core/ffi.cpp
  kernels/rule_core/stream.cpp
  kernels/rule_core/search.cpp
  kernels/rule_core/search_ffi.cpp
  kernels/rule_core/snapshot.cpp
  kernels/rule_core/snapshot_payload.cpp
  kernels/rule_core/snapshot_plan.cpp
  kernels/rule_core/jni_payload.cpp
  kernels/rule_core/jni_bridge.cpp
)

diting_kernel_object(diting_rule_import_core_obj
  kernels/rule_import/serde_json.cpp
  kernels/rule_import/sqlite.cpp
  kernels/rule_import/fs_io.cpp
  kernels/rule_import/import.cpp
  kernels/rule_import/ffi.cpp
  kernels/rule_import/jni_bridge.cpp
)
add_library(diting_rule_import_core STATIC
  $<TARGET_OBJECTS:diting_rule_import_core_obj>
  $<TARGET_OBJECTS:diting_sqlite3_obj>
)
target_link_libraries(diting_rule_import_core PUBLIC
  diting_rule_core
  diting_rule_store_core
  diting_common
)

if(NOT ANDROID)
  foreach(kernel schedule_core subscription_core vpn_config_core backup_core
                 services_core
                 app_update_core captive_core leak_core hit_core cleanup_core
                 recognition_core rule_version_core netprofile_core ip_quality_core
                 log_query_core agent_core dns_config_core outbound_proxy_core probe_core
                 rule_store_core rule_core rule_import_core
                 notification_core event_core log_core)
    add_library(diting_${kernel}_shared SHARED
      $<TARGET_OBJECTS:diting_${kernel}_obj>
      $<TARGET_OBJECTS:diting_common>
    )
    if(kernel STREQUAL "subscription_core")
      target_sources(diting_${kernel}_shared PRIVATE $<TARGET_OBJECTS:diting_schedule_core_obj>)
    endif()
    if(kernel STREQUAL "rule_import_core")
      target_sources(diting_${kernel}_shared PRIVATE
        $<TARGET_OBJECTS:diting_rule_core_obj>
        $<TARGET_OBJECTS:diting_rule_store_core_obj>
        $<TARGET_OBJECTS:diting_sqlite3_obj>
      )
    endif()
    set_target_properties(diting_${kernel}_shared PROPERTIES
      OUTPUT_NAME diting_${kernel}
      PREFIX ""
      SUFFIX "${CMAKE_SHARED_LIBRARY_SUFFIX}"
    )
    if(MINGW)
      target_link_options(diting_${kernel}_shared PRIVATE
        -Wl,--export-all-symbols
        -static
      )
    endif()
  endforeach()

  if(DITING_BUILD_TESTS)
    enable_testing()
    add_executable(diting_cpp_tests
      tests/main.cpp
      tests/common_test.cpp
      tests/schedule_test.cpp
      tests/subscription_test.cpp
      tests/vpn_test.cpp
      tests/backup_test.cpp
      tests/backup_import_test.cpp
      tests/app_update_test.cpp
      tests/captive_test.cpp
      tests/leak_test.cpp
      tests/hit_test.cpp
      tests/services_test.cpp
      tests/cleanup_test.cpp
      tests/recognition_test.cpp
      tests/rule_version_test.cpp
      tests/netprofile_test.cpp
      tests/ip_quality_test.cpp
      tests/log_query_test.cpp
      tests/agent_test.cpp
      tests/dns_config_test.cpp
      tests/dns_config_ffi_test.cpp
      tests/outbound_proxy_test.cpp
      tests/probe_test.cpp
      tests/rule_store_test.cpp
      tests/rule_core_test.cpp
      tests/rule_import_test.cpp
      tests/notification_test.cpp
      tests/event_test.cpp
      tests/log_rows_test.cpp
      tests/log_state_test.cpp
      tests/log_runtime_test.cpp
      tests/log_queue_test.cpp
      tests/log_api_test.cpp
    )
    target_include_directories(diting_cpp_tests PRIVATE ${DITING_INCLUDE_DIRS})
    target_compile_definitions(diting_cpp_tests PRIVATE
      DITING_FIXTURE_DIR="${CMAKE_CURRENT_SOURCE_DIR}/tests/fixtures")
    target_link_libraries(diting_cpp_tests PRIVATE
      diting_schedule_core
      diting_subscription_core
      diting_vpn_config_core
      diting_backup_core
      diting_app_update_core
      diting_captive_core
      diting_leak_core
      diting_hit_core
      diting_services_core
      diting_cleanup_core
      diting_recognition_core
      diting_rule_version_core
      diting_netprofile_core
      diting_ip_quality_core
      diting_log_query_core
      diting_agent_core
      diting_dns_config_core
      diting_outbound_proxy_core
      diting_probe_core
      diting_rule_store_core
      diting_rule_core
      diting_rule_import_core
      diting_notification_core
      diting_event_core
      diting_log_core
      diting_common
    )
    if(MINGW)
      target_link_options(diting_cpp_tests PRIVATE -static)
    endif()
    add_test(NAME diting_cpp_tests COMMAND diting_cpp_tests)
  endif()
endif()
