cmake_minimum_required(VERSION 3.22.1)
project(talia LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# tinyasr: either a prebuilt static lib at native/prebuilt/<abi>/libtinyasr.a
# (built by scripts/build-native.sh) or sources at native/tinyasr built with cargo.
set(TINYASR_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../native/tinyasr")
set(PREBUILT_LIB "${CMAKE_CURRENT_SOURCE_DIR}/../native/prebuilt/${ANDROID_ABI}/libtinyasr.a")

set(TINYASR_IMPORT "" CACHE INTERNAL "")
set(CARGO_TARGET_ID "")

if(EXISTS "${PREBUILT_LIB}")
    message(STATUS "talia: using prebuilt libtinyasr.a for ${ANDROID_ABI}")
    set(TINYASR_IMPORT "${PREBUILT_LIB}")
else()
    if(NOT EXISTS "${TINYASR_ROOT}/Cargo.toml")
        message(FATAL_ERROR
            "tinyasr sources were not found at:\n  ${TINYASR_ROOT}\n"
            "Run scripts/setup-native.sh first (clones https://github.com/dkaraush/tinyasr),\n"
            "or place a prebuilt lib at:\n  ${PREBUILT_LIB}")
    endif()

    if(ANDROID_ABI STREQUAL "arm64-v8a")
        set(RUST_TRIPLE aarch64-linux-android)
    elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
        set(RUST_TRIPLE armv7-linux-androideabi)
    elseif(ANDROID_ABI STREQUAL "x86_64")
        set(RUST_TRIPLE x86_64-linux-android)
    elseif(ANDROID_ABI STREQUAL "x86")
        set(RUST_TRIPLE i686-linux-android)
    else()
        message(FATAL_ERROR "Unsupported ABI: ${ANDROID_ABI}")
    endif()

    find_program(CARGO_EXE cargo REQUIRED)
    set(CARGO_TARGET_DIR "${CMAKE_BINARY_DIR}/cargo")
    set(TINYASR_BUILT "${CARGO_TARGET_DIR}/${RUST_TRIPLE}/release/libtinyasr.a")

    add_custom_command(
        OUTPUT "${TINYASR_BUILT}"
        COMMAND ${CMAKE_COMMAND} -E env
            "CARGO_TARGET_DIR=${CARGO_TARGET_DIR}"
            ${CARGO_EXE} build --release
                --manifest-path "${TINYASR_ROOT}/Cargo.toml"
                --features c-api
                --target ${RUST_TRIPLE}
        WORKING_DIRECTORY "${TINYASR_ROOT}"
        COMMENT "cargo: building tinyasr for ${RUST_TRIPLE}"
        VERBATIM
    )
    add_custom_target(tinyasr_cargo DEPENDS "${TINYASR_BUILT}")
    set(TINYASR_IMPORT "${TINYASR_BUILT}")
endif()

add_library(tinyasr STATIC IMPORTED GLOBAL)
set_target_properties(tinyasr PROPERTIES IMPORTED_LOCATION "${TINYASR_IMPORT}")

add_library(talia SHARED tinyasr_jni.c)
target_include_directories(talia PRIVATE "${TINYASR_ROOT}/include")
target_link_libraries(talia
    tinyasr
    log
    dl
    m
    unwind
)
if(NOT EXISTS "${PREBUILT_LIB}")
    add_dependencies(talia tinyasr_cargo)
endif()
