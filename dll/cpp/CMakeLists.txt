cmake_minimum_required(VERSION 3.20)
project(pitufos CXX)

if(NOT MINGW OR NOT CMAKE_SIZEOF_VOID_P EQUAL 8)
    message(FATAL_ERROR "Use MinGW-w64 x64: the Rust toolchain (x86_64-pc-windows-gnu) links with it")
endif()
if(NOT CMAKE_BUILD_TYPE)
    set(CMAKE_BUILD_TYPE Release)
endif()
set(CMAKE_CXX_STANDARD 17)

get_filename_component(ROOT "${CMAKE_CURRENT_SOURCE_DIR}/.." ABSOLUTE)
function(property name out)
    file(STRINGS "${ROOT}/gradle.properties" line REGEX "^${name}=")
    string(REGEX REPLACE "^[^=]*=" "" value "${line}")
    set(${out} "${value}" PARENT_SCOPE)
endfunction()
property(org.gradle.java.home JDK)
set_property(DIRECTORY APPEND PROPERTY CMAKE_CONFIGURE_DEPENDS "${ROOT}/gradle.properties")

# Java: the mod, the Fabric API replacements and the differences of the game classes. Gradle knows when it is up to date.
set(PAYLOADS "${ROOT}/build/payload")
add_custom_target(payload
    COMMAND "${ROOT}/../gradlew.bat" -p . payload weaverFiles --console=plain -q
    COMMAND "${ROOT}/../gradlew.bat" -p ../mc-1.21.11 payload --console=plain -q
    COMMAND "${ROOT}/../gradlew.bat" -p ../mc-1.8.9 payload --console=plain -q
    WORKING_DIRECTORY "${ROOT}" BYPRODUCTS "${PAYLOADS}/26.2.bin" VERBATIM)

# Rust: the mod's own crate as a static library. Its build folder stays here.
set(RUST "${ROOT}/build/rust")
add_custom_target(rust COMMAND cargo rustc --release --lib --crate-type staticlib --manifest-path "${ROOT}/../native/Cargo.toml" --target-dir "${RUST}"
    BYPRODUCTS "${RUST}/release/libpitufos_native.a" VERBATIM)

add_library(pitufos SHARED pitufos.cpp)
add_dependencies(pitufos payload rust)
set_source_files_properties(pitufos.cpp PROPERTIES OBJECT_DEPENDS "${PAYLOADS}/26.2.bin")
target_compile_definitions(pitufos PRIVATE "PAYLOADS=\"${PAYLOADS}\"")
target_include_directories(pitufos PRIVATE "${JDK}/include" "${JDK}/include/win32")
target_link_libraries(pitufos PRIVATE "${RUST}/release/libpitufos_native.a" ws2_32 userenv ntdll bcrypt)

add_executable(injector injector.cpp)
target_link_options(injector PRIVATE -municode)

foreach(target pitufos injector)
    target_compile_options(${target} PRIVATE -Wall -Wextra)
    target_link_options(${target} PRIVATE -static -s) # no MinGW DLLs next to it
    set_target_properties(${target} PROPERTIES PREFIX "" RUNTIME_OUTPUT_DIRECTORY "${ROOT}/../dist")
endforeach()
