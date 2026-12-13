cmake_minimum_required(VERSION 3.22.1)
project(qr_native LANGUAGES CXX)

include(FetchContent)
set(BUILD_WRITERS ON CACHE BOOL "" FORCE)
set(BUILD_READERS OFF CACHE BOOL "" FORCE)
set(BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(BUILD_BLACKBOX_TESTS OFF CACHE BOOL "" FORCE)
set(BUILD_UNIT_TESTS OFF CACHE BOOL "" FORCE)
set(BUILD_PYTHON_MODULE OFF CACHE BOOL "" FORCE)
FetchContent_Declare(zxing
    GIT_REPOSITORY https://github.com/zxing-cpp/zxing-cpp.git
    GIT_TAG v2.3.0
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(zxing)

add_library(qrengine SHARED qrengine.cpp)
target_compile_features(qrengine PRIVATE cxx_std_17)
target_link_libraries(qrengine PRIVATE ZXing)
