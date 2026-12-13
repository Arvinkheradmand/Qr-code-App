cmake_minimum_required(VERSION 3.22.1)
project(qr_native LANGUAGES CXX)

set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
include(FetchContent)
set(ZXING_WRITERS OLD CACHE STRING "" FORCE)
set(ZXING_READERS OFF CACHE BOOL "" FORCE)
set(ZXING_EXAMPLES OFF CACHE BOOL "" FORCE)
set(ZXING_BLACKBOX_TESTS OFF CACHE BOOL "" FORCE)
set(ZXING_UNIT_TESTS OFF CACHE BOOL "" FORCE)
set(ZXING_PYTHON_MODULE OFF CACHE BOOL "" FORCE)
set(ZXING_C_API OFF CACHE BOOL "" FORCE)
set(ZXING_DEPENDENCIES LOCAL CACHE STRING "" FORCE)
FetchContent_Declare(zxing
    GIT_REPOSITORY https://github.com/zxing-cpp/zxing-cpp.git
    GIT_TAG v2.3.0
    GIT_SHALLOW TRUE
)
FetchContent_MakeAvailable(zxing)

add_library(qrengine SHARED qrengine.cpp)
target_compile_features(qrengine PRIVATE cxx_std_17)
target_link_libraries(qrengine PRIVATE ZXing)
