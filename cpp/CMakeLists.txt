cmake_minimum_required(VERSION 3.22.1)
project(talia LANGUAGES C)

set(CMAKE_C_STANDARD 11)
set(CMAKE_C_STANDARD_REQUIRED ON)

# tinyasr: vendored Rust sources ship with talia at native/tinyasr (preferred),
# or a prebuilt static lib at native/prebuilt/<abi>/libtinyasr.a.
set(TINYASR_ROOT "${CMAKE_CURRENT_SOURCE_DIR}/../native/tinyasr")
set(PREBUILT_LIB "${CMAKE_CURRENT_SOURCE_DIR}/../native/prebuilt/${ANDROID_ABI}/libtinyasr.a")

if(EXISTS "${PREBUILT_LIB}")
    message(STATUS "talia: using prebuilt libtinyasr.a for ${ANDROID_ABI}")
else()
    if(NOT EXISTS "${TINYASR_ROOT}/Cargo.toml")
        message(FATAL_ERROR
            "tinyasr sources were not found at:\n  ${TINYASR_ROOT}\n"
            "talia ships a vendored copy — restore it with:  git checkout native/tinyasr\n"
            "or clone it:  ./scripts/setup-native.sh")
    endif()

    if(ANDROID_ABI STREQUAL "arm64-v8a")
        set(RUST_TRIPLE aarch64-linux-android)
        set(RUST_TARGET_ENV "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER")
    elseif(ANDROID_ABI STREQUAL "armeabi-v7a")
        set(RUST_TRIPLE armv7-linux-androideabi)
        set(RUST_TARGET_ENV "CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER")
    elseif(ANDROID_ABI STREQUAL "x86_64")
        set(RUST_TRIPLE x86_64-linux-android)
        set(RUST_TARGET_ENV "CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER")
    elseif(ANDROID_ABI STREQUAL "x86")
        set(RUST_TRIPLE i686-linux-android)
        set(RUST_TARGET_ENV "CARGO_TARGET_I686_LINUX_ANDROID_LINKER")
    else()
        message(FATAL_ERROR "Unsupported ABI: ${ANDROID_ABI}")
    endif()

    find_program(CARGO_EXE cargo)
    if(NOT CARGO_EXE)
        message(FATAL_ERROR
            "cargo was not found on PATH.\n"
            "Install Rust 1.85+ (tinyasr uses edition 2024):  https://rustup.rs\n"
            "then run:  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android")
    endif()

    # NDK clang wrapper for the target, handed to cargo in case a link step is needed.
    # (tinyasr builds only a staticlib, so normally no linker is invoked.)
    if(WIN32)
        set(HOST_TAG windows-x86_64)
        set(LINKER_EXT ".cmd")
    elseif(APPLE)
        set(HOST_TAG darwin-x86_64)
        set(LINKER_EXT "")
    else()
        set(HOST_TAG linux-x86_64)
        set(LINKER_EXT "")
    endif()
    set(NDK_WRAPPER "${CMAKE_ANDROID_NDK}/toolchains/llvm/prebuilt/${HOST_TAG}/bin/${RUST_TRIPLE}26-clang${LINKER_EXT}")

    set(CARGO_TARGET_DIR "${CMAKE_BINARY_DIR}/cargo")
    set(TINYASR_BUILT "${CARGO_TARGET_DIR}/${RUST_TRIPLE}/release/libtinyasr.a")

    add_custom_command(
        OUTPUT "${TINYASR_BUILT}"
        COMMAND ${CMAKE_COMMAND} -E env
            "CARGO_TARGET_DIR=${CARGO_TARGET_DIR}"
            "${RUST_TARGET_ENV}=${NDK_WRAPPER}"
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
