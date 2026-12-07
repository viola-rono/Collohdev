cmake_minimum_required(VERSION 3.22)
project(devhub_core VERSION 1.0.0 LANGUAGES CXX C)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_C_STANDARD 11)

option(DEVHUB_BUILD_SHARED "Build shared library" ON)
option(DEVHUB_BUILD_JNI "Build Android JNI bridge" OFF)
option(DEVHUB_BUILD_TESTS "Build C++ unit tests" ON)

set(DEVHUB_CORE_SOURCES
    src/devhub_crypto.cpp
    src/devhub_countries.cpp
    src/devhub_auth_engine.cpp
    src/devhub_profile.cpp
    src/devhub_settings.cpp
    src/devhub_community.cpp
    src/devhub_post.cpp
    src/devhub_c_abi.cpp
)

if(DEVHUB_BUILD_JNI)
    list(APPEND DEVHUB_CORE_SOURCES src/devhub_jni_bridge.cpp)
endif()

if(DEVHUB_BUILD_SHARED)
    add_library(devhub_core SHARED ${DEVHUB_CORE_SOURCES})
else()
    add_library(devhub_core STATIC ${DEVHUB_CORE_SOURCES})
endif()

target_include_directories(devhub_core
    PUBLIC
        $<BUILD_INTERFACE:${CMAKE_CURRENT_SOURCE_DIR}/include>
        $<INSTALL_INTERFACE:include>
)

target_compile_options(devhub_core PRIVATE
    -Wall
    -Wextra
    -Werror=return-type
    -fvisibility=hidden
    -fstack-protector-strong
)

if(ANDROID)
    find_library(log-lib log)
    if(log-lib)
        target_link_libraries(devhub_core PRIVATE ${log-lib})
    endif()
endif()
