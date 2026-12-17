@echo off
setlocal
chcp 65001 >nul
cd /d "%~dp0"
if exist "%~dp0platform-tools\adb.exe" set "PATH=%~dp0platform-tools;%PATH%"
where py >nul 2>nul
if errorlevel 1 (
  python -X utf8 -B atlas_center.py %*
) else (
  py -3 -X utf8 -B atlas_center.py %*
)
if errorlevel 1 pause
