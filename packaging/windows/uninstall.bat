@echo off
rem Launcher for uninstall.ps1 - bypasses the default PowerShell execution policy
rem without changing machine or user policy (process scope only).
setlocal
set "SCRIPT_DIR=%~dp0"
if not exist "%SCRIPT_DIR%uninstall.ps1" (
  echo Uninstall failed: uninstall.ps1 not found next to uninstall.bat.
  pause
  exit /b 1
)
set "KEMAOLIFE_UNINSTALL_PAUSE=1"
cd /d "%TEMP%"
rem Detach from this batch file before running uninstall.ps1 so uninstalling from
rem %LOCALAPPDATA%\Programs\Kemaolife\ can remove the directory cleanly.
(goto) 2>nul & powershell -NoProfile -ExecutionPolicy Bypass -File "%SCRIPT_DIR%uninstall.ps1" %*
