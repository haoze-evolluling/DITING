@echo off
setlocal EnableDelayedExpansion
title DITING APK Build Tool

rem ================================================================
rem  DITING Android APK Build Tool
rem  Interactive menu around flutter build apk and the Rust native
rem  libraries built by python rust\build_android.py.
rem ================================================================

cd /d "%~dp0"

rem ---- Project checks ---------------------------------------------
if not exist "pubspec.yaml" goto ERR_NOT_PROJECT
where flutter >nul 2>&1
if errorlevel 1 goto ERR_NO_FLUTTER
where python >nul 2>&1
if errorlevel 1 goto ERR_NO_PYTHON

rem ---- App version ------------------------------------------------
set "APP_VERSION_NAME=unknown"
for /f "tokens=2 delims=: " %%A in ('findstr /b "version:" pubspec.yaml') do set "APP_VERSION_NAME=%%A"
for /f "tokens=1 delims=+" %%B in ("!APP_VERSION_NAME!") do set "APP_VERSION_NAME=%%B"

rem ---- Menu -------------------------------------------------------
:CHOOSE_BUILD_TYPE
cls
echo ================================================================
echo                     DITING APK Build Tool
echo ================================================================
echo.
echo   [1] Debug    / debug key    - Debuggable, debug signature
echo   [2] Debug    / release key  - Debuggable, same signature as release
echo   [3] Release  / arm64        - Release key, phones and tablets   ^<- default
echo   [4] Release  / x86_64       - Release key, emulator testing only
echo   [5] Clean                   - Remove build cache and artifacts
echo   [0] Exit
echo.
echo   Engine ABI: [1][2] dual-ABI (phones + emulator), [3] arm64, [4] x86_64.
echo.
set "BUILD_CHOICE="
set /p "BUILD_CHOICE=Enter choice [1/2/3/4/5/0] (default: 3): "

if "%BUILD_CHOICE%"=="" set "BUILD_CHOICE=3"
if "%BUILD_CHOICE%"=="1" goto SET_DEBUG_DEBUGKEY
if /i "%BUILD_CHOICE%"=="debug" goto SET_DEBUG_DEBUGKEY
if /i "%BUILD_CHOICE%"=="d" goto SET_DEBUG_DEBUGKEY
if "%BUILD_CHOICE%"=="2" goto SET_DEBUG_RELEASEKEY
if /i "%BUILD_CHOICE%"=="dr" goto SET_DEBUG_RELEASEKEY
if /i "%BUILD_CHOICE%"=="debug-release" goto SET_DEBUG_RELEASEKEY
if "%BUILD_CHOICE%"=="3" goto SET_RELEASE_ARM64
if /i "%BUILD_CHOICE%"=="release" goto SET_RELEASE_ARM64
if /i "%BUILD_CHOICE%"=="r" goto SET_RELEASE_ARM64
if /i "%BUILD_CHOICE%"=="arm64" goto SET_RELEASE_ARM64
if "%BUILD_CHOICE%"=="4" goto SET_RELEASE_X64
if /i "%BUILD_CHOICE%"=="x64" goto SET_RELEASE_X64
if /i "%BUILD_CHOICE%"=="x86_64" goto SET_RELEASE_X64
if "%BUILD_CHOICE%"=="5" goto DO_CLEAN
if /i "%BUILD_CHOICE%"=="clean" goto DO_CLEAN
if /i "%BUILD_CHOICE%"=="c" goto DO_CLEAN
if "%BUILD_CHOICE%"=="0" goto EXIT_SCRIPT
if /i "%BUILD_CHOICE%"=="q" goto EXIT_SCRIPT
if /i "%BUILD_CHOICE%"=="exit" goto EXIT_SCRIPT

echo.
echo [WARN] Invalid choice: "%BUILD_CHOICE%", please try again.
ping -n 3 127.0.0.1 >nul
goto CHOOSE_BUILD_TYPE

:DO_CLEAN
echo.
echo ================================================================
echo [INFO] Cleaning: flutter clean + gradlew clean
echo ================================================================
echo.
call flutter clean
call "%~dp0android\gradlew.bat" -p android clean
if errorlevel 1 goto ERR_CLEAN_FAILED
echo.
echo [SUCCESS] Clean finished. Build cache and APK outputs removed.
echo ================================================================
pause
goto CHOOSE_BUILD_TYPE

:SET_DEBUG_DEBUGKEY
set "BUILD_TYPE=debug"
set "BUILD_TYPE_NAME=Debug (Debug Key)"
set "BUILD_ARGS=build apk --debug -PsignDebugWithRelease=false"
set "APK_DIR=build\app\outputs\flutter-apk"
set "APK_NAME=app-debug.apk"
set "IS_EMULATOR_BUILD="
set "RUST_ABI=all"
set "DEVICE_SCOPE=Dual-ABI Rust engine: runs on ARM phones/tablets AND the x86_64 emulator"
goto START_BUILD

:SET_DEBUG_RELEASEKEY
set "BUILD_TYPE=debug"
set "BUILD_TYPE_NAME=Debug (Release Key)"
set "BUILD_ARGS=build apk --debug -PsignDebugWithRelease=true"
set "APK_DIR=build\app\outputs\flutter-apk"
set "APK_NAME=app-debug.apk"
set "IS_EMULATOR_BUILD="
set "RUST_ABI=all"
set "DEVICE_SCOPE=Dual-ABI Rust engine: runs on ARM phones/tablets AND the x86_64 emulator"
goto START_BUILD

:SET_RELEASE_ARM64
if not exist "android\key.properties" goto ERR_NO_KEYSTORE
set "BUILD_TYPE=release"
set "BUILD_TYPE_NAME=Release (ARM64, Release Key)"
set "BUILD_ARGS=build apk --release --target-platform android-arm64 -PditingAbi=arm64 --split-debug-info=build\symbols\arm64"
set "APK_DIR=build\app\outputs\flutter-apk"
set "APK_NAME=app-release.apk"
set "IS_EMULATOR_BUILD="
set "RUST_ABI=arm64"
set "DEVICE_SCOPE=arm64-only: will NOT run on the x86_64 emulator"
goto START_BUILD

:SET_RELEASE_X64
if not exist "android\key.properties" goto ERR_NO_KEYSTORE
set "BUILD_TYPE=release"
set "BUILD_TYPE_NAME=Release (x86_64, Release Key, Emulator)"
set "BUILD_ARGS=build apk --release --target-platform android-x64 -PditingAbi=x86_64 --split-debug-info=build\symbols\x86_64"
set "APK_DIR=build\app\outputs\flutter-apk"
set "APK_NAME=app-release.apk"
set "IS_EMULATOR_BUILD=1"
set "RUST_ABI=x86_64"
set "DEVICE_SCOPE=x86_64 emulator only: will NOT run on ARM phones/tablets"
goto START_BUILD

:START_BUILD
echo.
echo ================================================================
echo [INFO] Starting %BUILD_TYPE_NAME% build...
echo [INFO] Running task: flutter %BUILD_ARGS%
echo ================================================================
echo.
if defined IS_EMULATOR_BUILD (
    echo [WARN] This APK targets the x86_64 emulator only. It will NOT run on
    echo        a physical ARM device. Use option [3] for real devices.
    echo.
)

echo [INFO] Building native libraries: python rust\build_android.py --abi %RUST_ABI%
echo.
call python "%~dp0..\..\rust\build_android.py" --abi %RUST_ABI%
if errorlevel 1 goto ERR_RUST_BUILD_FAILED
echo.

call flutter %BUILD_ARGS%
if errorlevel 1 goto ERR_BUILD_FAILED

set "FOUND_APK=%CD%\%APK_DIR%\%APK_NAME%"
if not exist "%FOUND_APK%" goto ERR_NO_APK

echo.
echo ================================================================
echo [SUCCESS] %BUILD_TYPE_NAME% build completed successfully!
echo [INFO] Located APK: %FOUND_APK%
for %%F in ("%FOUND_APK%") do echo [INFO] Size: %%~zF bytes
echo [INFO] Version: %APP_VERSION_NAME%
echo [INFO] Target scope: %DEVICE_SCOPE%
echo [INFO] ABIs in package:
python -c "import zipfile,sys;z=zipfile.ZipFile(sys.argv[1]);L=sorted({n.split('/')[1] for n in z.namelist() if n.startswith('lib/')});N=sorted({n.split('/')[1] for n in z.namelist() if n.startswith('lib/') and n.endswith('libditing_native.so')});print('       Native lib ABIs: '+', '.join(L));print('       Merged native ABI: '+(', '.join(N) if N else 'MISSING'));print('       .so count: '+str(len([n for n in z.namelist() if n.startswith('lib/') and n.endswith('.so')])))" "%FOUND_APK%" 2>nul
set "VERSIONED_APK=%CD%\build\app\outputs\apk\versioned\%BUILD_TYPE%\DITING-%BUILD_TYPE%-v%APP_VERSION_NAME%.apk"
if exist "!VERSIONED_APK!" (
    echo [INFO] Versioned APK: !VERSIONED_APK!
) else (
    echo [WARN] Versioned APK not found: !VERSIONED_APK!
)
echo ================================================================
echo.

set "BUILD_TOOLS=%LOCALAPPDATA%\Android\Sdk\build-tools"
if exist "%BUILD_TOOLS%" (
    for /f "delims=" %%D in ('dir /b /o:-n "%BUILD_TOOLS%" 2^>nul') do (
        if exist "%BUILD_TOOLS%\%%D\apksigner.bat" (
            echo [INFO] Signer certificate:
            call "%BUILD_TOOLS%\%%D\apksigner.bat" verify --print-certs "%FOUND_APK%" 2>nul | findstr /i /c:"Signer #1 certificate DN"
            goto SIGNED_SHOWN
        )
    )
)
:SIGNED_SHOWN
goto SUCCESS_EXIT

:ERR_NOT_PROJECT
echo.
echo ================================================================
echo [ERROR] Not a valid DITING Flutter project root.
echo Cause:  pubspec.yaml was not found in the current directory.
echo Action: Run this script from android\app\.
echo ================================================================
goto ERROR_EXIT

:ERR_NO_FLUTTER
echo.
echo ================================================================
echo [ERROR] Flutter SDK not found.
echo Cause:  'flutter' was not found in PATH.
echo Action: Add your Flutter SDK bin directory to PATH and retry.
echo ================================================================
goto ERROR_EXIT

:ERR_NO_PYTHON
echo.
echo ================================================================
echo [ERROR] Python not found.
echo Cause:  'python' was not found in PATH.
echo Action: Install Python 3 - the Rust libraries are built with python rust\build_android.py.
echo ================================================================
goto ERROR_EXIT

:ERR_NO_KEYSTORE
echo.
echo ================================================================
echo [ERROR] Release signing is not configured.
echo Cause:  android\key.properties is missing.
echo Action: Create it with storeFile/storePassword/keyAlias/keyPassword
echo         entries, or use option [1] instead.
echo ================================================================
goto ERROR_EXIT

:ERR_RUST_BUILD_FAILED
echo.
echo ================================================================
echo [ERROR] The Rust library build failed.
echo Cause:  python rust\build_android.py --abi %RUST_ABI% returned an error.
echo Action: Check the compiler output above. Common causes:
echo           1. Android NDK missing (set ANDROID_NDK_HOME, or sdk.dir
echo              in android\local.properties)
echo           2. Rust target not installed (rustup target add aarch64-linux-android)
echo           3. cargo build error - scroll up for the compiler output
echo ================================================================
goto ERROR_EXIT

:ERR_CLEAN_FAILED
echo.
echo ================================================================
echo [ERROR] Clean failed.
echo Cause:  'flutter clean' or 'gradlew clean' returned an error.
echo Action: Close Android Studio / Gradle daemons and retry.
echo ================================================================
goto ERROR_EXIT

:ERR_BUILD_FAILED
echo.
echo ================================================================
echo [ERROR] Build failed.
echo Cause:  'flutter build apk' returned a non-zero exit code.
echo Action: Check the build output above. Common checks:
echo           1. Run 'dart analyze lib test' and 'flutter test' first
echo           2. Check signing config: android\key.properties
echo           3. Gradle cache may be broken - try option [5] Clean
echo ================================================================
goto ERROR_EXIT

:ERR_NO_APK
echo.
echo ================================================================
echo [ERROR] Build completed, but no APK file was found.
echo Cause:  No %BUILD_TYPE_NAME% APK was found in the build outputs.
echo Action: Check whether the flutter build output path changed.
echo ================================================================
goto ERROR_EXIT

:SUCCESS_EXIT
echo.
echo ================================================================
echo [INFO] Done. Press any key to exit...
echo ================================================================
pause >nul
exit /b 0

:ERROR_EXIT
echo.
echo ================================================================
echo [INFO] Execution aborted due to errors. Press any key to exit...
echo ================================================================
pause >nul
exit /b 1

:EXIT_SCRIPT
echo.
echo [INFO] Operation cancelled by user. Exiting...
exit /b 0
