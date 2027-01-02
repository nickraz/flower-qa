@echo off
setlocal DisableDelayedExpansion
title Flower QA
pushd "%~dp0" || exit /b 1
if not exist "runtime\bin\java.exe" goto incomplete
if not exist "app\ru\flowerqa\PortableLauncher.class" goto incomplete
if not exist "app\scenarios\*.yml" goto incomplete
set "PLAYWRIGHT_BROWSERS_PATH=%CD%\browsers"
set "PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1"
set "PLAYWRIGHT_NODEJS_PATH="
if not defined HAPP_EXE for %%I in (happ.exe) do set "HAPP_EXE=%%~$PATH:I"
echo Starting Flower QA. Please keep this window open.
echo Close this window to stop the service.
"runtime\bin\java.exe" -Dfile.encoding=UTF-8 -cp "app;lib\*" ru.flowerqa.PortableLauncher
if errorlevel 1 (
  echo Startup failed. Check the messages above and the files in app\scenarios.
  pause
)
popd
exit /b
:incomplete
echo Please extract the entire ZIP archive before running Start.cmd.
pause
popd
exit /b 1
