@echo off
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0bootstrap-gradle.ps1"
if errorlevel 1 (
    echo Setup failed. Read README.txt and check your internet connection and Java installation.
    pause
    exit /b 1
)
echo Setup complete. Open this folder in Android Studio.
pause
