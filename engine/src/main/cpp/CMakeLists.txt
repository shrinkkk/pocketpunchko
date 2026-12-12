cmake_minimum_required(VERSION 3.22.1)
project(pocketpunch_engine LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_package(oboe REQUIRED CONFIG)

# Portable engine: plain C++ with no Android dependencies.
add_library(pocketpunch_core STATIC
    core/Engine.cpp
    dsp/StateVariableFilter.cpp
    dsp/Voice.cpp
    dsp/VoicePool.cpp
    sequencer/Sequencer.cpp
)
target_include_directories(pocketpunch_core PUBLIC ${CMAKE_CURRENT_SOURCE_DIR})
target_compile_options(pocketpunch_core PRIVATE -Wall -Wextra -fno-exceptions)

# Android shell: audio streams and the JNI bridge.
add_library(pocketpunch_engine SHARED
    platform/OboeOutput.cpp
    bridge/JniBridge.cpp
)
target_compile_options(pocketpunch_engine PRIVATE -Wall -Wextra)
target_link_libraries(pocketpunch_engine PRIVATE pocketpunch_core oboe::oboe log)
