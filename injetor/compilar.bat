@echo off
rem Builds pitufos.dll and injector.exe into the dist folder of the project. Needs MinGW-w64 (C:\mingw64) and Rust; the JDK path is in gradle.properties.
setlocal
cd /d "%~dp0"
if exist C:\mingw64\bin\g++.exe set "PATH=C:\mingw64\bin;%PATH%"
where g++ >nul 2>nul || (echo MinGW-w64 not found: g++ must be in C:\mingw64\bin or in PATH & exit /b 1)
where cargo >nul 2>nul || (echo Rust not found: https://rustup.rs & exit /b 1)
for /f "tokens=1,* delims==" %%a in (gradle.properties) do (
    if "%%a"=="org.gradle.java.home" set "JDK=%%b"
)

echo [1/3] Java and mixins: 26.2, 1.21.11, 1.8.9
call ..\gradlew.bat -p . payload weaverFiles --console=plain -q || exit /b 1
call ..\gradlew.bat -p ..\mc-1.21.11 payload --console=plain -q || exit /b 1
call ..\gradlew.bat -p ..\mc-1.8.9 payload --console=plain -q || exit /b 1
echo [2/3] Rust
cargo rustc --release --lib --crate-type staticlib --manifest-path ..\native\Cargo.toml --target-dir build\rust || exit /b 1
echo [3/3] C++
if not exist dist mkdir dist
rem a game that loaded the old DLL keeps it open: Windows lets it be renamed, not replaced
if exist dist\pitufos.dll move /y dist\pitufos.dll dist\pitufos.dll.old >nul 2>&1
set "FLAGS=-std=c++17 -O2 -Wall -Wextra -static -s"
g++ %FLAGS% -shared -DPAYLOADS=\"build/payload\" -I"%JDK%/include" -I"%JDK%/include/win32" cpp\pitufos.cpp build\rust\release\libpitufos_native.a -o dist\pitufos.dll -lws2_32 -luserenv -lntdll -lbcrypt || exit /b 1
g++ %FLAGS% -municode cpp\injector.cpp -o dist\injector.exe -lwininet || exit /b 1
rem a DLL built here: the injector does not swap it for the release (cpp\injector.cpp, update)
>dist\pitufos.dll.version echo local
echo Done: dist\pitufos.dll
