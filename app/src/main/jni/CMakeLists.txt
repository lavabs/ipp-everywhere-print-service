cmake_minimum_required(VERSION 3.22)
project(wprint LANGUAGES C CXX)

set(CMAKE_C_STANDARD 11)
set(CMAKE_CXX_STANDARD 17)
set(CMAKE_C_VISIBILITY_PRESET hidden)
set(CMAKE_CXX_VISIBILITY_PRESET hidden)

include(${CMAKE_CURRENT_LIST_DIR}/../../../../native/third_party/Dependencies.cmake)

add_library(wprint SHARED
  lib/lib_wprint.c
  lib/plugin_db.c
  lib/printable_area.c
  lib/printer.c
  lib/wprint_msgq.c
  lib/wprintJNI.c

  ipphelper/ipp_print.c
  ipphelper/ipphelper.c
  ipphelper/ippstatus_capabilities.c
  ipphelper/ippstatus_monitor.c

  plugins/lib_pclm.c
  plugins/lib_pwg.c
  plugins/genPCLm/src/genPCLm.cpp
  plugins/genPCLm/src/genJPEGStrips.cpp
  plugins/pdf_render.c
  plugins/plugin_pcl.c
  plugins/plugin_pdf.c
  plugins/pclm_wrapper_api.cpp
  plugins/wprint_image.c
  plugins/wprint_image_platform.c
  plugins/wprint_mupdf.c
  plugins/wprint_scaler.c)

target_compile_definitions(wprint PRIVATE INCLUDE_PDF=1 _FORTIFY_SOURCE=2)
target_include_directories(wprint PRIVATE
  . include plugins/genPCLm/inc ipphelper)
target_compile_options(wprint PRIVATE
  -Wall -Wextra -Wno-unused-parameter -Wno-sign-compare -Wno-missing-field-initializers
  -Wno-missing-braces -Wno-deprecated-declarations
  -fstack-protector-strong -fno-delete-null-pointer-checks)
target_link_libraries(wprint PRIVATE cups jpeg_static z log)
target_link_options(wprint PRIVATE
  -Wl,-z,relro -Wl,-z,now -Wl,-z,noexecstack -Wl,-z,max-page-size=16384
  -Wl,--exclude-libs,ALL -Wl,--gc-sections)
