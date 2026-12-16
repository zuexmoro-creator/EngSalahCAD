cmake_minimum_required(VERSION 3.22.1)
project(engsalahcad_native C CXX)

# --- Vendored LibreDWG (GPL-3-or-later): reads real DWG/DXF files. ---
set(BUILD_TESTING OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
set(LIBREDWG_LIBONLY ON CACHE BOOL "" FORCE)
set(LIBREDWG_DISABLE_JSON ON CACHE BOOL "" FORCE)
set(ENABLE_LTO OFF CACHE BOOL "" FORCE)
set(DISABLE_WERROR ON CACHE BOOL "" FORCE)

add_subdirectory(third_party/libredwg libredwg_build)

# --- JNI bridge exposed to Kotlin ---
add_library(engsalahcad_native SHARED
    jni_bridge.c)

target_include_directories(engsalahcad_native PRIVATE
    third_party/libredwg/include
    third_party/libredwg/src)

target_link_libraries(engsalahcad_native
    redwg
    log)
