cmake_minimum_required(VERSION 3.22.1)
project(isaidsp LANGUAGES CXX)

add_library(
    isaidsp
    SHARED
    dsp_engine.cpp
    jni_bridge.cpp
)

target_compile_features(isaidsp PRIVATE cxx_std_17)
target_compile_options(isaidsp PRIVATE -O3 -ffast-math -fno-exceptions -fno-rtti)

find_library(log-lib log)

target_link_libraries(
    isaidsp
    ${log-lib}
)
