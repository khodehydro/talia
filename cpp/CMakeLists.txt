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

    # ---- Rust discovery ----
    # app/build.gradle.kts locates cargo reliably (JVM user.home probing) and
    # passes it here as -DCARGO_EXE=<abs path>, so CMake does not depend on the
    # Gradle daemon's (often broken) environment. A previously failed configure
    # can also leave CARGO_EXE=<var>-NOTFOUND cached, which stops find_program
    # from re-searching — that stale state is cleared below.
    if(DEFINED CACHE{CARGO_EXE} AND NOT "${CARGO_EXE}" STREQUAL "" AND NOT "${CARGO_EXE}" MATCHES "-NOTFOUND$")
        set(CARGO_EXE_GIVEN TRUE)
        if(NOT EXISTS "${CARGO_EXE}")
            message(FATAL_ERROR
                "talia: cargo was set to '${CARGO_EXE}' but this file does not exist.\n"
                "Check the -DCARGO_EXE argument (Gradle property talia.cargo, env TALIA_CARGO,\n"
                "or cargo.path in local.properties) and try again.")
        endif()
    else()
        unset(CARGO_EXE CACHE)
        find_program(CARGO_EXE cargo)
        if(NOT CARGO_EXE)
            if(WIN32)
                find_program(CARGO_EXE cargo
                    PATHS "$ENV{USERPROFILE}/.cargo/bin" "$ENV{CARGO_HOME}/bin"
                    NO_DEFAULT_PATH)
            else()
                find_program(CARGO_EXE cargo
                    PATHS "$ENV{HOME}/.cargo/bin" "$ENV{CARGO_HOME}/bin"
                    NO_DEFAULT_PATH)
            endif()
        endif()
    endif()

    if(NOT CARGO_EXE)
        message(FATAL_ERROR
            "cargo (the Rust build tool) was not found.\n"
            "It is required to build the tinyasr engine from the vendored sources in native/tinyasr.\n\n"
            "Fix (Windows):\n"
            "  1. Install Rust 1.85+ (tinyasr uses edition 2024):\n"
            "       winget install Rustlang.Rustup     (or https://rustup.rs)\n"
            "  2. Install the Android targets (PowerShell):\n"
            "       rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android\n"
            "  3. Restart Android Studio completely, then Rebuild.\n"
            "  4. If it is still not found, point Gradle at cargo directly — add\n"
            "         cargo.path=C:\\Users\\<you>\\.cargo\\bin\\cargo.exe\n"
            "     to local.properties (or run Gradle with\n"
            "         -Ptalia.cargo=\"C:\\Users\\<you>\\.cargo\\bin\\cargo.exe\").")
    endif()
    message(STATUS "talia: cargo = ${CARGO_EXE}")

    # Fail early with a clear message if the Android target is missing
    # (cargo's own "can't find crate for core" is cryptic).
    get_filename_component(CARGO_BIN_DIR "${CARGO_EXE}" DIRECTORY)
    unset(RUSTUP_EXE CACHE)
    find_program(RUSTUP_EXE rustup HINTS "${CARGO_BIN_DIR}" "$ENV{USERPROFILE}/.cargo/bin" "$ENV{CARGO_HOME}/bin")
    if(RUSTUP_EXE)
        execute_process(
            COMMAND "${RUSTUP_EXE}" target list --installed
            OUTPUT_VARIABLE RUSTUP_TARGETS
            OUTPUT_STRIP_TRAILING_WHITESPACE
            RESULT_VARIABLE RUSTUP_RC
            ERROR_QUIET
        )
        if(RUSTUP_RC EQUAL 0 AND NOT "${RUSTUP_TARGETS}" MATCHES "${RUST_TRIPLE}")
            message(FATAL_ERROR
                "Rust target ${RUST_TRIPLE} (${ANDROID_ABI}) is not installed.\n"
                "Run:  rustup target add ${RUST_TRIPLE}\n"
                "or install all Android targets at once:\n"
                "  rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android i686-linux-android\n"
                "then restart Android Studio and Rebuild.")
        endif()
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
            "${CARGO_EXE}" build --release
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
