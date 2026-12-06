@echo off
setlocal
title DITING DEB Build


pushd "%~dp0"

if not exist "..\rust\crates\desktop\diting-desktop-service\Cargo.toml" goto ERR_NO_SERVICE
if not exist "toolbox\core\build_manager.py" goto ERR_NO_ENGINE

where python >nul 2>&1
if errorlevel 1 goto ERR_NO_PYTHON

if /i not "%OS%"=="Windows_NT" goto PREFLIGHT_OK
where wsl >nul 2>&1
if errorlevel 1 goto ERR_NO_WSL

:PREFLIGHT_OK
echo ================================================================
echo   DITING DEB Build
echo   args: %*
echo ================================================================
echo.

call python "toolbox\core\build_manager.py" %* -t deb
if errorlevel 1 goto ERR_BUILD

echo.
echo [SUCCESS] DEB package build finished.
echo [INFO] Artifact: %CD%\service\build\bin
echo.
echo [INFO] The package is ready to ship; nothing was installed.
goto FINISH

:FINISH
popd
echo.
pause
exit /b 0

:ERR_NO_SERVICE
echo [ERROR] rust\crates\desktop\diting-desktop-service\Cargo.toml not found.
echo         The package bundles diting-service, so the Rust service crate must exist.
goto FAIL
:ERR_NO_ENGINE
echo [ERROR] toolbox\core\build_manager.py not found.
goto FAIL
:ERR_NO_PYTHON
echo [ERROR] 'python' not found on PATH. Install Python 3.10+ and retry.
goto FAIL
:ERR_NO_WSL
echo [ERROR] WSL was not found, so the .deb cannot be assembled.
echo         Install WSL (wsl --install) or build the deb on Linux directly.
goto FAIL
:ERR_BUILD
echo [ERROR] The DEB package build failed. Check the messages above.
goto FAIL

:FAIL
popd
echo.
echo [INFO] Press any key to exit...
pause >nul
exit /b 1
