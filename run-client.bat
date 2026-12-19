@echo off
setlocal
set "PROJECT_DIR=%~dp0"

powershell.exe -NoProfile -ExecutionPolicy Bypass -File "%PROJECT_DIR%dev.ps1" neoforge runClient
set "EXIT_CODE=%ERRORLEVEL%"

if not "%EXIT_CODE%"=="0" (
    echo.
    echo NeoForge 1.21.1 runClient failed with exit code %EXIT_CODE%.
    echo Review the error above, then close this window.
    pause
)

exit /b %EXIT_CODE%
