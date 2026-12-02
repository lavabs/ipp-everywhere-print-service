# Host (Linux) tests for the patched libcups TLS client, built with the same pinned sources and
# OpenSSL configuration as the Android library. Run native/tests/run-tests.sh.
cmake_minimum_required(VERSION 3.22)
project(wprint_host_tests LANGUAGES C)

set(WPRINT_HOST_BUILD ON)
set(ANDROID_PLATFORM_LEVEL 0)
include(${CMAKE_CURRENT_LIST_DIR}/../third_party/Dependencies.cmake)

add_executable(tls_policy_test tls_policy_test.c)
target_link_libraries(tls_policy_test PRIVATE cups)
target_include_directories(tls_policy_test PRIVATE "${CMAKE_CURRENT_LIST_DIR}/../third_party/cups-config")
