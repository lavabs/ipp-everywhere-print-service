# Builds the native dependencies of libwprint from pinned, checksum-verified sources:
#   - OpenSSL (static, TLS 1.2+ only)      -> targets OpenSSL::SSL / OpenSSL::Crypto
#   - libcups (IPP/HTTP client core only)  -> target cups
#   - libjpeg-turbo (static)               -> target jpeg
# zlib comes from the NDK sysroot.

include(ExternalProject)
include(FetchContent)
include(ProcessorCount)

include(${CMAKE_CURRENT_LIST_DIR}/versions.cmake)

set(WPRINT_DOWNLOAD_DIR "${CMAKE_CURRENT_LIST_DIR}/../../build/native-downloads"
    CACHE PATH "Shared download cache for pinned native sources")
cmake_path(NORMAL_PATH WPRINT_DOWNLOAD_DIR)
set(FETCHCONTENT_BASE_DIR "${CMAKE_BINARY_DIR}/_deps")
set(FETCHCONTENT_QUIET ON)

if(POLICY CMP0135)
  cmake_policy(SET CMP0135 NEW)
endif()

ProcessorCount(WPRINT_JOBS)
if(WPRINT_JOBS EQUAL 0)
  set(WPRINT_JOBS 4)
endif()

# ---------------------------------------------------------------- OpenSSL
if(ANDROID_ABI STREQUAL "arm64-v8a")
  set(OPENSSL_TARGET android-arm64)
elseif(ANDROID_ABI STREQUAL "x86_64")
  set(OPENSSL_TARGET android-x86_64)
else()
  message(FATAL_ERROR "Unsupported ABI ${ANDROID_ABI}")
endif()

set(OPENSSL_PREFIX "${CMAKE_BINARY_DIR}/openssl-install")
set(OPENSSL_TOOLCHAIN_BIN "${ANDROID_TOOLCHAIN_ROOT}/bin")
file(MAKE_DIRECTORY "${OPENSSL_PREFIX}/include")

ExternalProject_Add(openssl_ext
  URL ${OPENSSL_URL}
  URL_HASH SHA256=${OPENSSL_SHA256}
  DOWNLOAD_DIR "${WPRINT_DOWNLOAD_DIR}"
  DOWNLOAD_EXTRACT_TIMESTAMP TRUE
  SOURCE_DIR "${CMAKE_BINARY_DIR}/openssl-src"
  BINARY_DIR "${CMAKE_BINARY_DIR}/openssl-build"
  CONFIGURE_COMMAND
    ${CMAKE_COMMAND} -E env
      "ANDROID_NDK_ROOT=${CMAKE_ANDROID_NDK}"
      "PATH=${OPENSSL_TOOLCHAIN_BIN}:$ENV{PATH}"
    perl "${CMAKE_BINARY_DIR}/openssl-src/Configure" ${OPENSSL_TARGET}
      -D__ANDROID_API__=${ANDROID_PLATFORM_LEVEL}
      --prefix=${OPENSSL_PREFIX} --openssldir=/nonexistent --libdir=lib
      no-shared no-tests no-apps no-docs no-ui-console no-engine no-dso no-legacy
      no-comp no-ssl3 no-tls1 no-tls1_1 no-dtls no-quic no-srp no-psk no-sctp
      no-cms no-ts no-ct no-afalgeng no-weak-ssl-ciphers
      -fPIC -fstack-protector-strong -fvisibility=hidden
  BUILD_COMMAND
    ${CMAKE_COMMAND} -E env
      "ANDROID_NDK_ROOT=${CMAKE_ANDROID_NDK}"
      "PATH=${OPENSSL_TOOLCHAIN_BIN}:$ENV{PATH}"
    make -j${WPRINT_JOBS} build_libs
  INSTALL_COMMAND
    ${CMAKE_COMMAND} -E env
      "ANDROID_NDK_ROOT=${CMAKE_ANDROID_NDK}"
      "PATH=${OPENSSL_TOOLCHAIN_BIN}:$ENV{PATH}"
    make install_dev
  BUILD_BYPRODUCTS
    "${OPENSSL_PREFIX}/lib/libssl.a"
    "${OPENSSL_PREFIX}/lib/libcrypto.a"
)

add_library(OpenSSL::Crypto STATIC IMPORTED GLOBAL)
set_target_properties(OpenSSL::Crypto PROPERTIES
  IMPORTED_LOCATION "${OPENSSL_PREFIX}/lib/libcrypto.a"
  INTERFACE_INCLUDE_DIRECTORIES "${OPENSSL_PREFIX}/include")
add_dependencies(OpenSSL::Crypto openssl_ext)

add_library(OpenSSL::SSL STATIC IMPORTED GLOBAL)
set_target_properties(OpenSSL::SSL PROPERTIES
  IMPORTED_LOCATION "${OPENSSL_PREFIX}/lib/libssl.a"
  INTERFACE_INCLUDE_DIRECTORIES "${OPENSSL_PREFIX}/include"
  INTERFACE_LINK_LIBRARIES OpenSSL::Crypto)
add_dependencies(OpenSSL::SSL openssl_ext)

# ----------------------------------------------------------------- libcups
find_package(Git REQUIRED)
file(GLOB CUPS_PATCHES "${CMAKE_CURRENT_LIST_DIR}/patches/cups-*.patch")
list(SORT CUPS_PATCHES)
set(CUPS_PATCH_COMMAND "")
foreach(patch IN LISTS CUPS_PATCHES)
  list(APPEND CUPS_PATCH_COMMAND COMMAND ${GIT_EXECUTABLE} apply --verbose -p1 "${patch}")
endforeach()
FetchContent_Declare(cups_src
  URL ${CUPS_URL}
  URL_HASH SHA256=${CUPS_SHA256}
  DOWNLOAD_DIR "${WPRINT_DOWNLOAD_DIR}"
  DOWNLOAD_EXTRACT_TIMESTAMP TRUE
  PATCH_COMMAND ${CUPS_PATCH_COMMAND})
FetchContent_MakeAvailable(cups_src)

set(CUPS_CORE_SOURCES
  array.c auth.c clock.c debug.c
  dir.c encode.c file.c getputfile.c globals.c hash.c http.c http-addr.c http-addrlist.c
  http-support.c ipp.c ipp-file.c ipp-vars.c ipp-support.c langprintf.c language.c md5.c
  md5passwd.c notify.c options.c pwg-media.c raster-error.c raster-stream.c raster-stubs.c
  request.c snprintf.c string.c tempfile.c thread.c tls.c transcode.c usersys.c util.c)
list(TRANSFORM CUPS_CORE_SOURCES PREPEND "${cups_src_SOURCE_DIR}/cups/")

add_library(cups STATIC ${CUPS_CORE_SOURCES})
target_include_directories(cups PUBLIC
  "${CMAKE_CURRENT_LIST_DIR}/cups-config" "${cups_src_SOURCE_DIR}/cups" "${cups_src_SOURCE_DIR}")
target_compile_definitions(cups PRIVATE _GNU_SOURCE _CUPS_SOURCE)
target_compile_options(cups PRIVATE -include "${CMAKE_CURRENT_LIST_DIR}/cups-config/android-compat.h")
target_compile_options(cups PRIVATE -w -fvisibility=hidden)
target_link_libraries(cups PUBLIC OpenSSL::SSL OpenSSL::Crypto z log)
set_target_properties(cups PROPERTIES POSITION_INDEPENDENT_CODE ON C_STANDARD 11)

# ----------------------------------------------------------- libjpeg-turbo
set(JPEG_PREFIX "${CMAKE_BINARY_DIR}/jpeg-install")
file(MAKE_DIRECTORY "${JPEG_PREFIX}/include")

ExternalProject_Add(jpeg_ext
  URL ${LIBJPEG_TURBO_URL}
  URL_HASH SHA256=${LIBJPEG_TURBO_SHA256}
  DOWNLOAD_DIR "${WPRINT_DOWNLOAD_DIR}"
  DOWNLOAD_EXTRACT_TIMESTAMP TRUE
  SOURCE_DIR "${CMAKE_BINARY_DIR}/jpeg-src"
  BINARY_DIR "${CMAKE_BINARY_DIR}/jpeg-build"
  CMAKE_ARGS
    -DCMAKE_TOOLCHAIN_FILE=${CMAKE_TOOLCHAIN_FILE}
    -DANDROID_ABI=${ANDROID_ABI}
    -DANDROID_PLATFORM=${ANDROID_PLATFORM}
    -DCMAKE_BUILD_TYPE=Release
    -DCMAKE_INSTALL_PREFIX=${JPEG_PREFIX}
    -DCMAKE_INSTALL_LIBDIR=lib
    -DCMAKE_POSITION_INDEPENDENT_CODE=ON
    -DCMAKE_C_FLAGS=-fstack-protector-strong
    -DENABLE_SHARED=OFF
    -DENABLE_STATIC=ON
    -DWITH_TURBOJPEG=OFF
    -DWITH_JAVA=OFF
    -DWITH_TOOLS=OFF
    -DWITH_TESTS=OFF
  BUILD_BYPRODUCTS "${JPEG_PREFIX}/lib/libjpeg.a"
)

add_library(jpeg_static STATIC IMPORTED GLOBAL)
set_target_properties(jpeg_static PROPERTIES
  IMPORTED_LOCATION "${JPEG_PREFIX}/lib/libjpeg.a"
  INTERFACE_INCLUDE_DIRECTORIES "${JPEG_PREFIX}/include")
add_dependencies(jpeg_static jpeg_ext)
